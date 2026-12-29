package net.throwndiscs.item;

import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.throwndiscs.client.KingStaffScreen;
import net.throwndiscs.staff.StaffAbilities;
import net.throwndiscs.staff.StaffPower;
import net.throwndiscs.staff.StaffPower.Eff;
import net.throwndiscs.staff.StaffPower.Power;

/**
 * Посох Короля. В голову посоха вставляется любой блок, от блока зависят сила и способности (см. StaffPower).
 *
 * Shift+ПКМ с блоком в ДРУГОЙ руке: вставить блок (прежний вернётся в инвентарь).
 * Shift+ПКМ с пустой другой рукой: вынуть блок; если внутри командный блок, откроется строка ввода команды
 *   (в окне есть кнопка "Вынуть блок").
 * ПКМ: способность блока. Посох с командным блоком даёт полёт как в творческом режиме (пока он в руке)
 *   и по ПКМ выполняет введённые команды (несколько - через ";") с правами командного блока, оператором быть не нужно.
 * Вставленный блок и команда хранятся в самом предмете.
 */
public class KingStaffItem extends Item {
    private static final String TAG_BLOCK = "Block";
    private static final String TAG_COMMAND = "Command";
    private static final int MAX_COMMAND = 256;

    public KingStaffItem() {
        super(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()
                .attributes(SwordItem.createAttributes(Tiers.IRON, 5, -3.0F)));
    }

    // ------------------------------------------------------------------ данные в предмете

    public static Block getBlock(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return Blocks.AIR;
        String id = data.copyTag().getString(TAG_BLOCK);
        if (id.isEmpty()) return Blocks.AIR;
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key == null ? Blocks.AIR : BuiltInRegistries.BLOCK.get(key);
    }

    public static void setBlock(ItemStack stack, Block block) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            if (block == Blocks.AIR) {
                tag.remove(TAG_BLOCK);
            } else {
                tag.putString(TAG_BLOCK, BuiltInRegistries.BLOCK.getKey(block).toString());
            }
        });
    }

    public static String getCommand(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? "" : data.copyTag().getString(TAG_COMMAND);
    }

    public static void setCommand(ItemStack stack, String command) {
        String text = command.length() > MAX_COMMAND ? command.substring(0, MAX_COMMAND) : command;
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putString(TAG_COMMAND, text));
    }

    public static boolean isCommandBlock(Block block) {
        return block != Blocks.AIR && StaffPower.of(block).ability() == StaffPower.Ability.COMMAND;
    }

    /** Посох в основной или второй руке (основная в приоритете), иначе пустой стак. */
    public static ItemStack heldStaff(Player player) {
        if (player.getMainHandItem().getItem() instanceof KingStaffItem) return player.getMainHandItem();
        if (player.getOffhandItem().getItem() instanceof KingStaffItem) return player.getOffhandItem();
        return ItemStack.EMPTY;
    }

    // ------------------------------------------------------------------ использование

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack staff = player.getItemInHand(hand);
        Block block = getBlock(staff);
        ServerPlayer sp = !level.isClientSide && player instanceof ServerPlayer s ? s : null;

        if (player.isShiftKeyDown()) {
            if (hand != InteractionHand.MAIN_HAND) return InteractionResultHolder.pass(staff);
            ItemStack other = player.getOffhandItem();
            if (!other.isEmpty()) { // вставить блок из второй руки
                if (sp != null) insert(sp, staff, other);
            } else if (block == Blocks.AIR) {
                if (sp != null) sp.displayClientMessage(Component.translatable("message.throwndiscs.staff.empty"), true);
            } else if (isCommandBlock(block)) { // командный блок: окно ввода команды
                if (level.isClientSide) KingStaffScreen.open(getCommand(staff));
            } else if (sp != null) {
                eject(sp, staff);
            }
            return InteractionResultHolder.sidedSuccess(staff, level.isClientSide());
        }

        if (player.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.fail(staff);
        if (block == Blocks.AIR) {
            if (sp != null) sp.displayClientMessage(Component.translatable("message.throwndiscs.staff.empty"), true);
            return InteractionResultHolder.sidedSuccess(staff, level.isClientSide());
        }
        if (sp != null) {
            int cooldown = StaffAbilities.use(sp, staff, block, StaffPower.of(block));
            if (cooldown > 0) player.getCooldowns().addCooldown(this, cooldown);
        }
        return InteractionResultHolder.sidedSuccess(staff, level.isClientSide());
    }

    private static void insert(ServerPlayer player, ItemStack staff, ItemStack other) {
        // принимаем только "чистые" блоки без данных, чтобы ничего не потерять (например, полный шалкер)
        if (!(other.getItem() instanceof BlockItem blockItem) || !other.getComponentsPatch().isEmpty()) {
            player.displayClientMessage(Component.translatable("message.throwndiscs.staff.bad_block"), true);
            return;
        }
        Block block = blockItem.getBlock();
        Block old = getBlock(staff);
        if (old != Blocks.AIR) give(player, new ItemStack(old));
        setBlock(staff, block);
        if (!player.getAbilities().instabuild) other.shrink(1);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.PLAYERS, 1.0F, 1.2F);
        player.displayClientMessage(Component.translatable("message.throwndiscs.staff.inserted", block.getName()), true);
    }

    private static void eject(ServerPlayer player, ItemStack staff) {
        Block block = getBlock(staff);
        if (block == Blocks.AIR) return;
        give(player, new ItemStack(block));
        setBlock(staff, Blocks.AIR);
        player.displayClientMessage(Component.translatable("message.throwndiscs.staff.ejected", block.getName()), true);
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    /** Из окна ввода команды (StaffCommandPayload): action 0 - сохранить команду, action 1 - вынуть блок. */
    public static void handleScreen(ServerPlayer player, int action, String text) {
        ItemStack staff = player.getMainHandItem();
        if (!(staff.getItem() instanceof KingStaffItem)) staff = player.getOffhandItem();
        if (!(staff.getItem() instanceof KingStaffItem)) return;
        if (action == 0 && isCommandBlock(getBlock(staff))) {
            setCommand(staff, text);
            player.displayClientMessage(Component.translatable("message.throwndiscs.staff.command_saved"), true);
        } else if (action == 1) {
            eject(player, staff);
        }
    }

    // ------------------------------------------------------------------ подсказка

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        Block block = getBlock(stack);
        if (block == Blocks.AIR) {
            tooltip.add(Component.translatable("tooltip.throwndiscs.staff.empty").withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.translatable("tooltip.throwndiscs.staff.how_insert").withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        Power power = StaffPower.of(block);
        tooltip.add(Component.translatable("tooltip.throwndiscs.staff.block", block.getName()).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("staff.throwndiscs.ability." + power.ability().name().toLowerCase(Locale.ROOT))
                .withStyle(ChatFormatting.AQUA));
        if (power.flight()) {
            tooltip.add(Component.translatable("tooltip.throwndiscs.staff.flight").withStyle(ChatFormatting.AQUA));
            String cmd = getCommand(stack);
            tooltip.add(cmd.isBlank()
                    ? Component.translatable("tooltip.throwndiscs.staff.no_command").withStyle(ChatFormatting.GRAY)
                    : Component.translatable("tooltip.throwndiscs.staff.command", cmd).withStyle(ChatFormatting.GRAY));
        }
        if (isCommandBlock(block)) {
            tooltip.add(Component.translatable("tooltip.throwndiscs.staff.storm").withStyle(ChatFormatting.LIGHT_PURPLE));
            tooltip.add(Component.translatable("tooltip.throwndiscs.staff.shield").withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        int rift = net.throwndiscs.staff.StaffCataclysm.radius(block);
        if (rift > 0) {
            tooltip.add(Component.translatable("tooltip.throwndiscs.staff.cataclysm", rift * 2)
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        for (Eff e : power.passive()) {
            tooltip.add(Component.literal("• ").append(e.effect().value().getDisplayName())
                    .append(" " + (e.amplifier() + 1)).withStyle(ChatFormatting.GREEN));
        }
        tooltip.add(Component.translatable("tooltip.throwndiscs.staff.how_remove").withStyle(ChatFormatting.DARK_GRAY));
    }
}
