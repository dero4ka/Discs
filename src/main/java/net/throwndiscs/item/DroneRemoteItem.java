package net.throwndiscs.item;

import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.throwndiscs.client.DroneMenuScreen;
import net.throwndiscs.entity.DroneEntity;
import net.throwndiscs.entity.DroneType;
import net.throwndiscs.registry.ModEntities;

/**
 * Пульт дронов (перезарядки нет).
 * Shift+ПКМ: меню выбора дрона (DroneMenuScreen). Выбор хранится в самом пульте.
 * 1-е нажатие ПКМ: перед игроком появляется выбранный дрон.
 * 2-е нажатие: включается управление дроном (камера дрона, экран FPV).
 */
public class DroneRemoteItem extends Item {
    private static final String TAG_TYPE = "DroneType";

    public DroneRemoteItem() {
        super(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    // ------------------------------------------------------------------ выбранный дрон (хранится в предмете)

    public static DroneType selected(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return DroneType.HORNET;
        return DroneType.byId(data.copyTag().getString(TAG_TYPE));
    }

    public static void select(ItemStack stack, DroneType type) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putString(TAG_TYPE, type.id));
    }

    // ------------------------------------------------------------------ использование

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) { // меню выбора открывается на клиенте
            if (level.isClientSide) {
                DroneMenuScreen.open();
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            handle(level, sp, stack);
        }
        player.awardStat(Stats.ITEM_USED.get(this));
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    private void handle(Level level, ServerPlayer player, ItemStack stack) {
        DroneType type = selected(stack);
        DroneEntity old = DroneEntity.registered(player.getUUID());
        DroneEntity drone = old != null && old.isAlive() && old.level() == level ? old : null;

        if (drone != null && drone.getDroneType() != type && !drone.isControlled()) {
            drone.discard(); // выбран другой дрон: старый убираем, выпускаем новый
            drone = null;
            old = null;
        }
        if (drone == null) { // 1-е нажатие: выпустить
            if (old != null) old.discard();
            spawn(level, player, type);
            player.displayClientMessage(Component.translatable("message.throwndiscs.drone.spawned",
                    Component.translatable(type.nameKey())), true);
            return;
        }
        // 2-е нажатие: сесть за управление
        if (drone.distanceTo(player) > DroneEntity.MAX_RANGE * 0.9) {
            player.displayClientMessage(Component.translatable("message.throwndiscs.drone.too_far"), true);
            return;
        }
        drone.startControl(player);
    }

    private static void spawn(Level level, ServerPlayer player, DroneType type) {
        EntityType<DroneEntity> entityType = ModEntities.of(type).get();
        DroneEntity drone = entityType.create(level);
        if (drone == null) return;
        double yawRad = player.getYRot() * (Math.PI / 180.0);
        Vec3 ahead = new Vec3(-Math.sin(yawRad), 0.0, Math.cos(yawRad));
        Vec3 pos = player.position().add(ahead.scale(1.2 + type.width)).add(0.0, 0.1, 0.0);
        drone.setPos(pos.x, pos.y, pos.z);
        if (!level.noCollision(drone)) {                 // перед игроком стена - ставим над ним
            Vec3 up = player.position().add(0.0, player.getBbHeight() + 0.2, 0.0);
            drone.setPos(up.x, up.y, up.z);
        }
        drone.setYRot(player.getYRot());
        drone.setXRot(0.0F);
        drone.setOwner(player);
        level.addFreshEntity(drone);
        level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0F, 1.6F);
    }

    // ------------------------------------------------------------------ команды из меню (DroneMenuPayload)

    /** action 0: выбрать дрон с номером typeIndex; action 1: убрать выпущенный дрон. */
    public static void handleMenu(ServerPlayer player, int action, int typeIndex) {
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof DroneRemoteItem)) stack = player.getOffhandItem();
        if (!(stack.getItem() instanceof DroneRemoteItem)) return; // пульта нет в руках
        if (action == 0) {
            DroneType type = DroneType.byIndex(typeIndex);
            select(stack, type);
            player.displayClientMessage(Component.translatable("message.throwndiscs.drone.selected",
                    Component.translatable(type.nameKey())), true);
        } else if (action == 1) {
            UUID id = player.getUUID();
            DroneEntity drone = DroneEntity.registered(id);
            if (drone != null && drone.isAlive()) {
                drone.discard();
                player.displayClientMessage(Component.translatable("message.throwndiscs.drone.dismissed"), true);
            }
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.throwndiscs.drone_remote.selected",
                Component.translatable(selected(stack).nameKey())).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.throwndiscs.drone_remote.deploy").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.throwndiscs.drone_remote.pilot").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.throwndiscs.drone_remote.menu").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.throwndiscs.drone_remote.controls").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.throwndiscs.drone_remote.boom").withStyle(ChatFormatting.GRAY));
    }
}
