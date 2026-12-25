package net.throwndiscs.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.throwndiscs.ThrownDiscs;
import net.throwndiscs.entity.DiscEntity;
import net.throwndiscs.entity.DroneEntity;
import net.throwndiscs.entity.DroneType;
import net.throwndiscs.entity.PhantomCloneEntity;

public class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, ThrownDiscs.MODID);

    public static final DeferredHolder<EntityType<?>, EntityType<DiscEntity>> DISC = ENTITIES.register("disc",
            () -> EntityType.Builder.<DiscEntity>of(DiscEntity::new, MobCategory.MISC)
                    .sized(0.5f, 0.5f)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .fireImmune()
                    .build("disc"));

    /** Фантомный двойник (Shift+ЛКМ с клинками), в мир не сохраняется. */
    public static final DeferredHolder<EntityType<?>, EntityType<PhantomCloneEntity>> PHANTOM_CLONE =
            ENTITIES.register("phantom_clone",
                    () -> EntityType.Builder.<PhantomCloneEntity>of(PhantomCloneEntity::new, MobCategory.MISC)
                            .sized(0.6f, 1.8f)
                            .eyeHeight(1.62f)
                            .clientTrackingRange(10)
                            .noSave()
                            .build("phantom_clone"));

    /** Дроны (по одному виду сущности на каждый DroneType): управляются с пульта (DroneRemoteItem), клиент - client/DroneFpv. */
    public static final DeferredHolder<EntityType<?>, EntityType<DroneEntity>> DRONE = drone(DroneType.HORNET);
    public static final DeferredHolder<EntityType<?>, EntityType<DroneEntity>> DRONE_HAWK = drone(DroneType.HAWK);
    public static final DeferredHolder<EntityType<?>, EntityType<DroneEntity>> DRONE_SCORPION = drone(DroneType.SCORPION);
    public static final DeferredHolder<EntityType<?>, EntityType<DroneEntity>> DRONE_LANCE = drone(DroneType.LANCE);

    private static DeferredHolder<EntityType<?>, EntityType<DroneEntity>> drone(DroneType type) {
        return ENTITIES.register(type.entityPath,
                () -> EntityType.Builder.<DroneEntity>of((t, level) -> new DroneEntity(t, level, type), MobCategory.MISC)
                        .sized(type.width, type.height)
                        .clientTrackingRange(10)
                        .updateInterval(1)
                        .fireImmune()
                        .build(type.entityPath));
    }

    public static DeferredHolder<EntityType<?>, EntityType<DroneEntity>> of(DroneType type) {
        return switch (type) {
            case HORNET -> DRONE;
            case HAWK -> DRONE_HAWK;
            case SCORPION -> DRONE_SCORPION;
            case LANCE -> DRONE_LANCE;
        };
    }
}
