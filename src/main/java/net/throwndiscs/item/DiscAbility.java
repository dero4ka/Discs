package net.throwndiscs.item;

import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.throwndiscs.entity.DiscEntity;

/** Способность диска. Новый диск = новая реализация + запись в DiscAbilities. */
public interface DiscAbility {
    /** Урон при попадании в сущность. */
    float damage();

    default void onHitEntity(DiscEntity disc, EntityHitResult hit) {}

    default void onHitBlock(DiscEntity disc, BlockHitResult hit) {}
}
