package net.throwndiscs.entity;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.throwndiscs.ThrownDiscs;

@EventBusSubscriber(modid = ThrownDiscs.MODID)
public class DroneEvents {
    /** Реестр дронов статический: при остановке мира очищаем, чтобы он не переехал в следующий мир. */
    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        DroneEntity.clearRegistry();
    }
}
