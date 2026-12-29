package net.throwndiscs.staff;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.throwndiscs.item.KingStaffItem;

/** Дополнительные способности посоха с командным блоком или творческой травой. */
public final class StaffExtras {
    public static final int STORM = 0;
    public static final int SHIELD = 1;

    private StaffExtras() {
    }

    public static void use(ServerPlayer p, int ability) {
        ItemStack staff = p.getMainHandItem();
        if (p.isSpectator() || !(staff.getItem() instanceof KingStaffItem)
                || !KingStaffItem.isCommandBlock(KingStaffItem.getBlock(staff))
                || (ability != STORM && ability != SHIELD)) return;
        String key = "KingStaffReady" + ability;
        long now = p.level().getGameTime();
        long left = p.getPersistentData().getLong(key) - now;
        if (left > 0 && left <= 200) return;
        p.getPersistentData().putLong(key, now + (ability == STORM ? 60 : 200));
        if (ability == STORM) storm(p);
        else shield(p);
    }

    /** Молнии во всех врагов в радиусе 32 блоков (не больше 12), без пожаров. */
    private static void storm(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(32.0),
                        e -> e instanceof Enemy && e.isAlive())
                .stream().limit(12).forEach(e -> {
                    LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
                    if (bolt != null) {
                        bolt.moveTo(e.position());
                        bolt.setVisualOnly(true);
                        level.addFreshEntity(bolt);
                    }
                    e.hurt(p.damageSources().indirectMagic(p, p), 30.0F);
                });
    }

    /** Отбрасывает врагов и снаряды, лечит и даёт защиту. */
    private static void shield(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(8.0),
                e -> e != p && e.isAlive() && !e.isSpectator() && !e.isAlliedTo(p))) {
            Vec3 away = e.position().subtract(p.position()).multiply(1, 0, 1).normalize();
            e.push(away.x * 1.8, 0.6, away.z * 1.8);
            e.hurtMarked = true;
        }
        level.getEntitiesOfClass(Projectile.class, p.getBoundingBox().inflate(8.0), e -> e.getOwner() != p)
                .forEach(Projectile::discard);
        p.heal(10.0F);
        p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 300, 3));
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 160, 1));
        for (int i = 0; i < 80; i++) {
            double a = i * Math.PI * 2 / 80;
            level.sendParticles(ParticleTypes.END_ROD, p.getX() + Math.cos(a) * 3, p.getY() + 1,
                    p.getZ() + Math.sin(a) * 3, 1, 0, 0.6, 0, 0.02);
        }
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BEACON_POWER_SELECT,
                SoundSource.PLAYERS, 2.0F, 0.6F);
    }
}
