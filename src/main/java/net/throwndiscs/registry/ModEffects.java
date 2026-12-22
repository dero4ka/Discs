package net.throwndiscs.registry;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.throwndiscs.ThrownDiscs;
import net.throwndiscs.dome.DomeEffect;

public class ModEffects {
    public static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(BuiltInRegistries.MOB_EFFECT, ThrownDiscs.MODID);

    /** Купол: пока висит на игроке, вокруг него синяя сфера, отражающая атаки. */
    public static final DeferredHolder<MobEffect, DomeEffect> DOME = EFFECTS.register("dome", DomeEffect::new);
}
