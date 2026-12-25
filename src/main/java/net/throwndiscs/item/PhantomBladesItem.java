package net.throwndiscs.item;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.throwndiscs.phantom.PhantomEvents;

/**
 * Фантомные клинки: парное оружие. Урон 20, скорость 2.4.
 * ПКМ - рывок сквозь врагов, Shift+ПКМ - невидимость вкл/выкл. Остальная логика в phantom/PhantomEvents,
 * отрисовка двух клинков и анимации - в client/PhantomBladesClient.
 */
public class PhantomBladesItem extends SwordItem {
    public PhantomBladesItem() {
        super(Tiers.NETHERITE, new Item.Properties()
                .rarity(Rarity.EPIC)
                .fireResistant()
                // урон = 1 (игрок) + 4 (незерит) + 15 = 20, скорость 4 - 1.6 = 2.4
                .attributes(SwordItem.createAttributes(Tiers.NETHERITE, 15, -1.6f)));
    }

    // Откат у рывка свой (не ItemCooldowns), иначе он блокировал бы и включение невидимости.
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer serverPlayer) {
            if (serverPlayer.isShiftKeyDown()) {
                PhantomEvents.toggleVeil(serverPlayer);
            } else {
                PhantomEvents.dash(serverPlayer);
            }
            player.awardStat(Stats.ITEM_USED.get(this));
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.throwndiscs.phantom_blades.veil").withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.translatable("tooltip.throwndiscs.phantom_blades.dash").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.throwndiscs.phantom_blades.clones").withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.translatable("tooltip.throwndiscs.phantom_blades.cross").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.throwndiscs.phantom_blades.shadow").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.throwndiscs.phantom_blades.passive").withStyle(ChatFormatting.DARK_GRAY));
    }
}
