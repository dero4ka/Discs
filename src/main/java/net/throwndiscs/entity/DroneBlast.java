package net.throwndiscs.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.throwndiscs.network.DroneBlastPayload;

/**
 * Взрыв дрона. Блоки НЕ ломаются: ванильный взрыв (Level.explode) не используется вообще, всё считаем сами:
 * урон и отбрасывание живым существам (с учётом стен: за преградой урон меньше, как у обычного взрыва),
 * огненный шар, ударная волна, столб дыма, искры, громовой раскат и тряска камеры у игроков рядом.
 * Числа урона и радиусов - константы в DroneEntity.
 */
public final class DroneBlast {
    private DroneBlast() {
    }

    public static void detonate(ServerLevel level, DroneEntity drone, Entity owner, Vec3 c) {
        DroneType type = drone.getDroneType();
        float scale = (float) (type.radius / 7.0); // у дронов с большим радиусом и эффект крупнее
        damage(level, drone, owner, c, type);
        effects(level, c, scale);
        PacketDistributor.sendToPlayersNear(level, null, c.x, c.y, c.z, 80.0, new DroneBlastPayload(
                (float) c.x, (float) c.y, (float) c.z, scale));
    }

    private static void damage(ServerLevel level, Entity drone, Entity owner, Vec3 c, DroneType type) {
        double r = type.radius;
        DamageSource source = level.damageSources().explosion(drone, owner);
        AABB area = new AABB(c.x - r, c.y - r, c.z - r, c.x + r, c.y + r, c.z + r);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, area)) {
            if (!e.isAlive() || e.isSpectator()) continue;
            Vec3 mid = e.getBoundingBox().getCenter();
            double dist = c.distanceTo(mid);
            if (dist > r) continue;
            float exposure = Explosion.getSeenPercent(c, e); // 0..1: сколько тела не закрыто блоками
            if (exposure <= 0.0F) continue;
            // полный урон вблизи, дальше плавно слабее (до четверти на краю)
            double full = type.fullRadius;
            double falloff = dist <= full ? 1.0 : 1.0 - 0.75 * (dist - full) / Math.max(0.01, r - full);
            float amount = (float) (type.damage * falloff * exposure);
            e.hurt(source, amount);
            // отбрасывание от центра
            Vec3 dir = mid.subtract(c);
            dir = dir.lengthSqr() < 1.0E-4 ? new Vec3(0.0, 1.0, 0.0) : dir.normalize();
            double push = (1.0 - dist / r) * exposure * 1.6;
            e.setDeltaMovement(e.getDeltaMovement().add(dir.x * push, dir.y * push * 0.6 + 0.15 * push, dir.z * push));
            e.hurtMarked = true;
        }
    }

    private static int n(int base, float scale) {
        return Math.max(1, Math.round(base * scale));
    }

    private static void effects(ServerLevel level, Vec3 c, float scale) {
        double x = c.x, y = c.y, z = c.z;
        java.util.Random rnd = new java.util.Random();

        // вспышка и огненный шар
        level.sendParticles(ParticleTypes.FLASH, x, y, z, 1, 0.0, 0.0, 0.0, 0.0);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, x, y, z, 1, 0.0, 0.0, 0.0, 0.0);
        level.sendParticles(ParticleTypes.EXPLOSION, x, y + 0.3, z, n(14, scale), 1.6, 0.8, 1.6, 0.0);
        level.sendParticles(ParticleTypes.FLAME, x, y + 0.3, z, n(110, scale), 0.4, 0.4, 0.4, 0.28);
        level.sendParticles(ParticleTypes.SMALL_FLAME, x, y + 0.3, z, n(60, scale), 0.3, 0.3, 0.3, 0.35);
        level.sendParticles(ParticleTypes.LAVA, x, y + 0.3, z, n(24, scale), 0.6, 0.3, 0.6, 0.0);
        level.sendParticles(ParticleTypes.FIREWORK, x, y + 0.3, z, n(50, scale), 0.2, 0.2, 0.2, 0.45);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, x, y + 0.5, z, n(70, scale), 1.0, 0.6, 1.0, 0.06);

        // ударная волна: два кольца, расходящиеся по земле
        for (int i = 0; i < 56; i++) {
            double a = i * (Math.PI * 2.0 / 56.0);
            level.sendParticles(ParticleTypes.CLOUD, x, y + 0.15, z, 0, Math.cos(a), 0.03, Math.sin(a), 0.55 * scale);
        }
        for (int i = 0; i < 32; i++) {
            double a = i * (Math.PI * 2.0 / 32.0) + 0.1;
            level.sendParticles(ParticleTypes.POOF, x, y + 0.3, z, 0, Math.cos(a), 0.05, Math.sin(a), 0.85 * scale);
        }

        // столб дыма вверх
        for (int i = 0; i < 18; i++) {
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,
                    x + rnd.nextGaussian() * 0.35, y + 0.3 + i * 0.12, z + rnd.nextGaussian() * 0.35,
                    0, rnd.nextGaussian() * 0.01, 1.0, rnd.nextGaussian() * 0.01, 0.1 + rnd.nextDouble() * 0.08);
        }

        // звук: глубокий раскат и хлопок
        level.playSound(null, x, y, z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.BLOCKS, 6.0F, 0.7F);
        level.playSound(null, x, y, z, SoundEvents.DRAGON_FIREBALL_EXPLODE, SoundSource.BLOCKS, 4.0F, 0.6F);
        level.playSound(null, x, y, z, SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.BLOCKS, 4.0F, 0.5F);
    }
}
