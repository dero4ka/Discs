package net.throwndiscs;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.throwndiscs.item.BattleAxeItem;

/** Секира: резкое приземление при зажатой ПКМ - удар молний по площади, урона от падения нет. */
@EventBusSubscriber(modid = ThrownDiscs.MODID)
public class BattleAxeEvents {
    @SubscribeEvent(priority = EventPriority.HIGH, receiveCanceled = true)
    public static void onFall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!player.isUsingItem()) return;
        ItemStack use = player.getUseItem();
        if (!(use.getItem() instanceof BattleAxeItem)) return;
        if (event.getDistance() < BattleAxeItem.SLAM_MIN_FALL) return;
        BattleAxeItem.slam(player, use, event.getDistance());
        event.setCanceled(true); // как у булавы: удар гасит падение
    }
}
