package net.throwndiscs;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Кольцо эха Резонатора Бездны (только диск вардена, см. DiscEntity.hurtTarget): после попадания диска по игроку или мобу на нём появляется
 * визуальное кольцо частиц, которое через задержку наносит ещё 5 HP (2.5 сердца).
 */
@EventBusSubscriber(modid = ThrownDiscs.MODID)
public class EchoRingEvents {
    public static final float ECHO_DAMAGE = 5.0F;
    public static final int ECHO_DELAY_TICKS = 12; // ~0.6 сек

    private static final Map<UUID, EchoEntry> ACTIVE_RINGS = new HashMap<>();

    private static final class EchoEntry {
        final UUID ownerId;
        int ticksLeft;

        EchoEntry(UUID ownerId, int ticksLeft) {
            this.ownerId = ownerId;
            this.ticksLeft = ticksLeft;
        }
    }

    public static void applyEchoRing(ServerLevel level, LivingEntity target, Entity owner) {
        UUID ownerId = owner != null ? owner.getUUID() : null;
        ACTIVE_RINGS.put(target.getUUID(), new EchoEntry(ownerId, ECHO_DELAY_TICKS));
        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.9F, 1.35F);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (ACTIVE_RINGS.isEmpty()) return;

        Iterator<Map.Entry<UUID, EchoEntry>> it = ACTIVE_RINGS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, EchoEntry> entry = it.next();
            UUID targetId = entry.getKey();
            EchoEntry ring = entry.getValue();

            LivingEntity target = findEntity(event, targetId);
            if (target == null || !target.isAlive() || !(target.level() instanceof ServerLevel level)) {
                it.remove();
                continue;
            }

            spawnRingParticles(level, target);

            if (--ring.ticksLeft <= 0) {
                Entity owner = ring.ownerId != null ? level.getEntity(ring.ownerId) : null;
                DamageSource source = owner != null
                        ? level.damageSources().indirectMagic(target, owner)
                        : level.damageSources().magic();
                target.invulnerableTime = 0; // эхо должно проходить сквозь неуязвимость после удара диска
                target.hurt(source, ECHO_DAMAGE);
                level.sendParticles(ParticleTypes.SONIC_BOOM,
                        target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                        1, 0.0, 0.0, 0.0, 0.0);
                level.playSound(null, target.getX(), target.getY(), target.getZ(),
                        SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.45F, 1.55F);
                it.remove();
            }
        }
    }

    private static LivingEntity findEntity(ServerTickEvent.Post event, UUID uuid) {
        for (ServerLevel level : event.getServer().getAllLevels()) {
            if (level.getEntity(uuid) instanceof LivingEntity e) return e;
        }
        return null;
    }

    private static void spawnRingParticles(ServerLevel level, LivingEntity target) {
        double radius = 1.15;
        int points = 16;
        double y = target.getY() + target.getBbHeight() * 0.55;
        for (int i = 0; i < points; i++) {
            double angle = (2.0 * Math.PI * i) / points;
            double x = target.getX() + Math.cos(angle) * radius;
            double z = target.getZ() + Math.sin(angle) * radius;
            level.sendParticles(ParticleTypes.END_ROD, x, y, z, 1, 0.0, 0.0, 0.0, 0.0);
        }
    }
}
