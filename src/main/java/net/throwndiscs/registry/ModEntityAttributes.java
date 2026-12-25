package net.throwndiscs.registry;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.throwndiscs.ThrownDiscs;
import net.throwndiscs.entity.PhantomCloneEntity;

/** Характеристики живых сущностей мода (без них игра не сможет создать сущность). */
@EventBusSubscriber(modid = ThrownDiscs.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class ModEntityAttributes {
    private ModEntityAttributes() {}

    @SubscribeEvent
    public static void create(EntityAttributeCreationEvent event) {
        event.put(ModEntities.PHANTOM_CLONE.get(), PhantomCloneEntity.attributes().build());
    }
}
