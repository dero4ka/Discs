package net.throwndiscs.item;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.throwndiscs.sun.SunAbilities;

/**
 * Улучшенное Благословение Солнца. ПКМ - вспышка, Shift+ПКМ - падение солнца.
 * ЛКМ и Shift+ЛКМ ловятся на клиенте (ClientEvents) и приходят пакетом SunCastPayload.
 */
public class SunBlessingItem extends Item {
    public SunBlessingItem() {
        super(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp) {
            SunAbilities.cast(sp, sp.isShiftKeyDown() ? SunAbilities.STARFALL : SunAbilities.FLARE);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        String key = "tooltip.throwndiscs.sun_blessing.";
        tooltip.add(Component.translatable(key + "beam").withStyle(ChatFormatting.YELLOW));
        tooltip.add(Component.translatable(key + "flare").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable(key + "star").withStyle(ChatFormatting.RED));
        tooltip.add(Component.translatable(key + "crown").withStyle(ChatFormatting.AQUA));
    }
}
