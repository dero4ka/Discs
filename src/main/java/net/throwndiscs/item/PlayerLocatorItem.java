package net.throwndiscs.item;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.throwndiscs.client.LocatorScreen;

/** Локатор игроков: ПКМ открывает экран радара (client/LocatorScreen). Позиции присылает сервер (locator/LocatorServer). */
public class PlayerLocatorItem extends Item {
    public PlayerLocatorItem() {
        super(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            LocatorScreen.open();
        } else {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.8F, 1.9F);
        }
        player.awardStat(Stats.ITEM_USED.get(this));
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.throwndiscs.player_locator.use").withStyle(ChatFormatting.GREEN));
        tooltip.add(Component.translatable("tooltip.throwndiscs.player_locator.info").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.throwndiscs.player_locator.stealth").withStyle(ChatFormatting.DARK_GRAY));
    }
}
