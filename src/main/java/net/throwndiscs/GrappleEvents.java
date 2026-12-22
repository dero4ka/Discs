package net.throwndiscs;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.throwndiscs.entity.DiscEntity;

/**
 * Зачарование "Крюк": бросили диск, затем Shift+ПКМ пустой рукой - игрок притягивается к диску,
 * и 10 секунд после этого не получает урон от падения.
 */
@EventBusSubscriber(modid = ThrownDiscs.MODID)
public class GrappleEvents {
    public static final int NO_FALL_TICKS = 200; // 10 секунд
    private static final String KEY = "throwndiscs_nofall_until";

    public static void grantNoFall(Player player) {
        player.getPersistentData().putLong(KEY, player.level().getGameTime() + NO_FALL_TICKS);
    }

    /** Вызывается по пакету от клиента. Притягивает к ближайшему своему диску с Крюком. */
    public static void activate(ServerPlayer player) {
        DiscEntity nearest = null;
        double best = Double.MAX_VALUE;
        for (DiscEntity d : player.serverLevel().getEntitiesOfClass(DiscEntity.class,
                player.getBoundingBox().inflate(128.0), e -> e.getOwner() == player && e.isAlive())) {
            if (!d.canGrapple()) continue;
            double dist = d.distanceToSqr(player);
            if (dist < best) {
                best = dist;
                nearest = d;
            }
        }
        if (nearest == null) return;
        nearest.startGrapple();
        grantNoFall(player);
    }

    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (player.level().getGameTime() < player.getPersistentData().getLong(KEY)) {
            event.setCanceled(true);
        }
    }
}
