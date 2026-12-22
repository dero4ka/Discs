package net.throwndiscs.item;

import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.throwndiscs.entity.DiscEntity;
import net.throwndiscs.registry.ModEnchantments;

public class DiscItem extends Item {
    private final DiscTier tier;

    public DiscItem(DiscTier tier) {
        super(properties(tier));
        this.tier = tier;
    }

    private static Item.Properties properties(DiscTier tier) {
        // Божественный диск без прочности: hurtAndBreak ничего не делает, диск не ломается (стак - 1)
        Item.Properties p = tier == DiscTier.DIVINE
                ? new Item.Properties().stacksTo(1)
                : new Item.Properties().durability(tier.durability());
        if (tier == DiscTier.NETHERITE) p = p.fireResistant();
        if (tier == DiscTier.WARDEN) p = p.fireResistant().rarity(Rarity.RARE);
        if (tier == DiscTier.DIVINE) p = p.fireResistant().rarity(Rarity.EPIC);
        return p;
    }

    public DiscTier getTier() {
        return tier;
    }

    @Override
    public int getEnchantmentValue() {
        return tier.enchantability();
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack repair) {
        return repair.is(tier.repairItem());
    }

    private static String fmt(float v) {
        return v == Math.floor(v) ? String.valueOf((int) v) : String.format(Locale.ROOT, "%.1f", v);
    }

    /** Характеристики диска (с учётом Парения и Рикошета на этом диске). */
    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        int soaring = 0;
        int ricochet = 0;
        Level level = context.level();
        if (level != null) {
            soaring = ModEnchantments.level(level, stack, ModEnchantments.SOARING);
            ricochet = ModEnchantments.level(level, stack, ModEnchantments.RICOCHET);
        }
        int flight = DiscTier.BASE_FLIGHT_TICKS + (int) Math.round(DiscTier.BASE_FLIGHT_TICKS * 0.25 * soaring);
        long range = Math.round(tier.speed() * flight);
        long perBounce = Math.round(tier.speed() * DiscEntity.BOUNCE_EXTRA_TICKS);
        tooltip.add(Component.translatable("tooltip.throwndiscs.disc.damage", fmt(tier.damage()), range, perBounce)
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.throwndiscs.disc.bounces", tier.bounces() + ricochet, tier.pierce())
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.throwndiscs.disc.use").withStyle(ChatFormatting.GRAY));
        if (tier == DiscTier.WARDEN) {
            tooltip.add(Component.translatable("tooltip.throwndiscs.disc.warden").withStyle(ChatFormatting.DARK_AQUA));
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        if (!level.isClientSide) {
            // Прочность тратится на сам бросок (в творческом режиме - нет)
            ItemStack thrown = stack.copyWithCount(1);
            thrown.hurtAndBreak(1, player,
                    hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);

            if (!thrown.isEmpty()) {
                int slot = hand == InteractionHand.MAIN_HAND ? player.getInventory().selected : 40;
                Vec3 look = player.getLookAngle();
                DiscEntity disc = new DiscEntity(level, player, thrown, slot);
                disc.setPos(player.getEyePosition().add(look.scale(0.4)).subtract(0, 0.2, 0));
                disc.setDeltaMovement(look.scale(tier.speed()));
                level.addFreshEntity(disc);
            }
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.8F, 1.3F);
        }

        player.awardStat(Stats.ITEM_USED.get(this));
        stack.consume(1, player); // в творческом режиме диск остаётся в руке
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
}
