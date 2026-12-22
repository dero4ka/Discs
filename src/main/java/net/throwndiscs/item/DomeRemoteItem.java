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
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.throwndiscs.dome.DomeEvents;

/** Пульт купола: ПКМ включает синий купол на 20 секунд, перезарядка 1 минута. */
public class DomeRemoteItem extends Item {
    public DomeRemoteItem() {
        super(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant());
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
        tooltip.add(Component.translatable("tooltip.throwndiscs.dome_remote.use").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.throwndiscs.dome_remote.reflect").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.throwndiscs.dome_remote.buffs").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.throwndiscs.dome_remote.cooldown").withStyle(ChatFormatting.DARK_GRAY));
    }
}
