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
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.level.Level;
import net.throwndiscs.dome.DomeEvents;

/**
 * Клинок Купола: меч уровня незерита, ПКМ включает тот же купол, что и Пульт Купола
 * (сфера, отражение урона и снарядов, Скорость II и Сила II на 20 с, перезарядка 1 мин).
 * Вся логика купола живёт в {@link DomeEvents#activate}, здесь только запуск.
 */
public class DomeBladeItem extends SwordItem {
    public DomeBladeItem() {
        super(Tiers.NETHERITE, new Item.Properties()
                .rarity(Rarity.EPIC)
                .fireResistant()
                // урон = 3 (база меча) + 4 (незерит) + 1 (игрок) = 8, скорость 1.6 как у обычного меча
                .attributes(SwordItem.createAttributes(Tiers.NETHERITE, 3, -2.4f)));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            DomeEvents.activate(serverPlayer);
        }
        player.getCooldowns().addCooldown(this, DomeEvents.COOLDOWN_TICKS);
        player.awardStat(Stats.ITEM_USED.get(this));
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        // Тексты те же, что у Пульта Купола: способность идентична.
        tooltip.add(Component.translatable("tooltip.throwndiscs.dome_remote.use").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.throwndiscs.dome_remote.reflect").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.throwndiscs.dome_remote.buffs").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.throwndiscs.dome_remote.cooldown").withStyle(ChatFormatting.DARK_GRAY));
    }
}
