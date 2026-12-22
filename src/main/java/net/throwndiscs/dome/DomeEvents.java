package net.throwndiscs.dome;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.throwndiscs.ThrownDiscs;
import net.throwndiscs.entity.DiscEntity;
import net.throwndiscs.network.DomeHitPayload;
import net.throwndiscs.network.DomeSyncPayload;
import net.throwndiscs.registry.ModEffects;

/**
 * Пульт купола: синяя сфера радиусом RADIUS вокруг игрока на DURATION_TICKS (20 с).
 * Пока она активна:
 * - любой урон от сущностей, снарядов, взрывов и магии отменяется, а виновнику возвращается тот же урон;
 * - снаряды отражаются от поверхности сферы зеркально и меняют владельца на носителя;
 * - носитель получает Скорость II и Силу II (выдаются вместе с куполом в {@link #activate}).
 * Окружающая среда (падение, огонь, утопление) на купол не действует: он отражает именно атаки.
 * Всё красивое (частицы, звуки) делается здесь на сервере, сама сфера рисуется клиентом.
 */
@EventBusSubscriber(modid = ThrownDiscs.MODID)
public class DomeEvents {
    public static final double RADIUS = 3.2;
    public static final int DURATION_TICKS = 20 * 20;      // 20 секунд
    public static final int COOLDOWN_TICKS = 60 * 20;      // 1 минута
    public static final int BUFF_AMPLIFIER = 1;            // уровень II

    private static final int WAVE_TICKS = 14;
    private static final int RIPPLE_TICKS = 10;

    /** true, пока купол сам возвращает урон: защита от бесконечного "пинг-понга" между двумя куполами. */
    private static boolean reflecting = false;

    private static final List<Wave> WAVES = new ArrayList<>();
    private static final List<Ripple> RIPPLES = new ArrayList<>();

    private static final class Wave {
        final ServerLevel level;
        final UUID id;
        int age;
        Wave(ServerLevel level, UUID id) { this.level = level; this.id = id; }
    }

    private static final class Ripple {
        final ServerLevel level;
        final UUID id;
        final Vec3 dir;
        int age;
        Ripple(ServerLevel level, UUID id, Vec3 dir) { this.level = level; this.id = id; this.dir = dir; }
    }

    // ------------------------------------------------------------------ вспомогательное

    public static boolean isDomed(LivingEntity e) {
        return e.hasEffect(ModEffects.DOME);
    }

    private static Vec3 center(Entity e) {
        return e.position().add(0.0, e.getBbHeight() * 0.5, 0.0);
    }

    private static Vec3 randomUnit(ServerLevel level) {
        for (int i = 0; i < 8; i++) {
            Vec3 v = new Vec3(level.random.nextGaussian(), level.random.nextGaussian(), level.random.nextGaussian());
            if (v.lengthSqr() > 1.0E-4) return v.normalize();
        }
        return new Vec3(0.0, 1.0, 0.0);
    }

    private static void sound(ServerLevel level, Vec3 at, SoundEvent s, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, s, SoundSource.PLAYERS, volume, pitch);
    }

    private static void spark(ServerLevel level, ParticleOptions type, Vec3 at) {
        level.sendParticles(type, at.x, at.y, at.z, 1, 0.0, 0.0, 0.0, 0.0);
    }

    /** Частица, которая летит в заданном направлении (count = 0: вектор - это скорость). */
    private static void shoot(ServerLevel level, ParticleOptions type, Vec3 at, Vec3 dir, double speed) {
        level.sendParticles(type, at.x, at.y, at.z, 0, dir.x, dir.y, dir.z, speed);
    }

    // ------------------------------------------------------------------ активация

    /** Включает купол: сам эффект, Скорость II, Сила II и красивое появление. */
    public static void activate(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        player.addEffect(new MobEffectInstance(ModEffects.DOME, DURATION_TICKS, 0, false, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, DURATION_TICKS, BUFF_AMPLIFIER, false, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, DURATION_TICKS, BUFF_AMPLIFIER, false, true, true));

        sync(player, DURATION_TICKS);

        Vec3 c = center(player);
        sound(level, c, SoundEvents.BEACON_ACTIVATE, 1.1F, 1.45F);
        sound(level, c, SoundEvents.CONDUIT_ACTIVATE, 0.9F, 1.25F);
        sound(level, c, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.3F, 0.7F);
        WAVES.add(new Wave(level, player.getUUID()));
    }

    // ------------------------------------------------------------------ тик сервера: волны и круги

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        for (Iterator<Wave> it = WAVES.iterator(); it.hasNext(); ) {
            if (tickWave(it.next())) it.remove();
        }
        for (Iterator<Ripple> it = RIPPLES.iterator(); it.hasNext(); ) {
            if (tickRipple(it.next())) it.remove();
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        WAVES.clear();
        RIPPLES.clear();
    }

    /** Появление: кольцо частиц поднимается по сфере от ног к макушке, по земле расходится ударная волна. */
    private static boolean tickWave(Wave w) {
        Entity e = w.level.getEntity(w.id);
        if (!(e instanceof LivingEntity le) || !le.isAlive()) return true;
        Vec3 c = center(le);

        double t = w.age / (double) WAVE_TICKS;
        double y = -RADIUS + 2.0 * RADIUS * t;
        double r = Math.sqrt(Math.max(0.0, RADIUS * RADIUS - y * y));
        int n = 10 + (int) (r * 9.0);
        for (int k = 0; k < n; k++) {
            double a = Math.PI * 2.0 * k / n + w.age * 0.35;
            Vec3 p = new Vec3(c.x + Math.cos(a) * r, c.y + y, c.z + Math.sin(a) * r);
            spark(w.level, (k % 2 == 0) ? ParticleTypes.END_ROD : ParticleTypes.ELECTRIC_SPARK, p);
        }

        // ударная волна по земле
        double gr = 0.6 + w.age * 0.3;
        for (int k = 0; k < 22; k++) {
            double a = Math.PI * 2.0 * k / 22 + w.age * 0.2;
            Vec3 out = new Vec3(Math.cos(a), 0.0, Math.sin(a));
            shoot(w.level, ParticleTypes.ELECTRIC_SPARK,
                    new Vec3(le.getX() + out.x * gr, le.getY() + 0.1, le.getZ() + out.z * gr), out, 0.04);
        }

        w.age++;
        if (w.age > WAVE_TICKS) {
            for (int i = 0; i < 70; i++) {            // финальная вспышка: купол "защёлкивается"
                Vec3 v = randomUnit(w.level);
                shoot(w.level, (i % 3 == 0) ? ParticleTypes.END_ROD : ParticleTypes.ELECTRIC_SPARK,
                        c.add(v.scale(RADIUS)), v, 0.28);
            }
            sound(w.level, c, SoundEvents.AMETHYST_CLUSTER_BREAK, 1.2F, 1.8F);
            return true;
        }
        return false;
    }

    /** Попадание: от точки удара по сфере расходится кольцо частиц. */
    private static boolean tickRipple(Ripple rp) {
        Entity e = rp.level.getEntity(rp.id);
        if (e == null || !e.isAlive()) return true;
        Vec3 c = center(e);

        Vec3 up = Math.abs(rp.dir.y) < 0.9 ? new Vec3(0.0, 1.0, 0.0) : new Vec3(1.0, 0.0, 0.0);
        Vec3 u = rp.dir.cross(up).normalize();
        Vec3 v = rp.dir.cross(u);

        double theta = 0.15 + rp.age * 0.3;               // угловой радиус кольца на сфере
        double sin = Math.sin(theta), cos = Math.cos(theta);
        int n = Math.max(8, (int) (30.0 * sin));
        for (int k = 0; k < n; k++) {
            double a = Math.PI * 2.0 * k / n;
            Vec3 ring = u.scale(Math.cos(a)).add(v.scale(Math.sin(a))).scale(sin).add(rp.dir.scale(cos));
            spark(rp.level, (k % 2 == 0) ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.END_ROD, c.add(ring.scale(RADIUS)));
        }
        return ++rp.age >= RIPPLE_TICKS;
    }

    // ------------------------------------------------------------------ тик игрока: фон и отражение снарядов

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || sp.isSpectator()) return;
        if (!isDomed(sp)) return;
        ServerLevel level = sp.serverLevel();
        Vec3 c = center(sp);

        // живое мерцание на поверхности
        if (sp.tickCount % 2 == 0) {
            for (int i = 0; i < 4; i++) {
                spark(level, ParticleTypes.ELECTRIC_SPARK, c.add(randomUnit(level).scale(RADIUS)));
            }
            if (level.random.nextInt(3) == 0) {
                spark(level, ParticleTypes.END_ROD, c.add(randomUnit(level).scale(RADIUS)));
            }
        }
        if (sp.tickCount % 30 == 0) sound(level, c, SoundEvents.BEACON_AMBIENT, 0.35F, 1.7F);

        // раз в полсекунды напоминаем клиентам о куполе (так его видят и те, кто подошёл позже)
        MobEffectInstance dome = sp.getEffect(ModEffects.DOME);
        if (dome != null && sp.tickCount % 10 == 0) sync(sp, dome.getDuration());

        deflectProjectiles(level, sp, c);
    }

    private static void deflectProjectiles(ServerLevel level, LivingEntity owner, Vec3 c) {
        AABB box = new AABB(c, c).inflate(RADIUS + 3.0);
        for (Projectile proj : level.getEntitiesOfClass(Projectile.class, box,
                p -> !(p instanceof DiscEntity) && !(p instanceof FishingHook))) {
            if (proj.getOwner() == owner) continue;
            Vec3 v = proj.getDeltaMovement();
            if (v.lengthSqr() < 1.0E-3) continue;                       // стоит (воткнувшаяся стрела)

            Vec3 pos = proj.position();
            Vec3 rel = pos.subtract(c);
            double dist = rel.length();
            if (dist < 1.0E-4 || dist < RADIUS - 0.7) continue;           // уже внутри - им займётся событие урона
            if (pos.add(v).subtract(c).length() > RADIUS) continue;      // в этом тике до поверхности не долетит

            Vec3 n = rel.scale(1.0 / dist);                              // внешняя нормаль сферы в точке касания
            double vn = v.dot(n);
            if (vn >= 0.0) continue;                                     // летит наружу

            Vec3 r = v.subtract(n.scale(2.0 * vn));                      // зеркальное отражение
            proj.setPos(c.x + n.x * (RADIUS + 0.25), c.y + n.y * (RADIUS + 0.25), c.z + n.z * (RADIUS + 0.25));
            proj.setDeltaMovement(r);
            proj.setOwner(owner);                                        // теперь это снаряд носителя
            float yaw = (float) (Mth.atan2(r.x, r.z) * (180.0 / Math.PI));
            float pitch = (float) (Mth.atan2(r.y, r.horizontalDistance()) * (180.0 / Math.PI));
            proj.setYRot(yaw);
            proj.setXRot(pitch);
            proj.yRotO = yaw;
            proj.xRotO = pitch;
            proj.hasImpulse = true;
            proj.hurtMarked = true;

            hitEffects(level, owner, n, 1.0F);
        }
    }

    // ------------------------------------------------------------------ урон

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide() || !isDomed(victim)) return;
        if (!(victim.level() instanceof ServerLevel level)) return;

        DamageSource src = event.getSource();
        if (src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;       // пустота, /kill
        Entity attacker = src.getEntity();
        Entity direct = src.getDirectEntity();
        if (attacker == victim) return;
        boolean attack = attacker != null || direct != null
                || src.is(DamageTypeTags.IS_EXPLOSION) || src.is(DamageTypeTags.IS_PROJECTILE);
        if (!attack) return;                                                // падение, огонь и т.п. - не атака

        event.setCanceled(true);

        Vec3 c = center(victim);
        Vec3 from = direct != null ? center(direct) : src.getSourcePosition();
        Vec3 dir = from == null ? randomUnit(level) : from.subtract(c);
        dir = dir.lengthSqr() < 1.0E-6 ? randomUnit(level) : dir.normalize();
        float amount = event.getAmount();
        hitEffects(level, victim, dir, Mth.clamp(amount / 10.0F, 0.6F, 1.6F));

        if (!reflecting && attacker instanceof LivingEntity target) {
            reflectDamage(level, victim, target, amount);
        }
    }

    /** Возвращает урон виновнику и отбрасывает его от купола. */
    private static void reflectDamage(ServerLevel level, LivingEntity domed, LivingEntity target, float amount) {
        reflecting = true;
        try {
            target.invulnerableTime = 0;
            target.hurt(level.damageSources().thorns(domed), amount);
            Vec3 away = target.position().subtract(domed.position()).multiply(1.0, 0.0, 1.0);
            away = away.lengthSqr() < 1.0E-6 ? new Vec3(1.0, 0.0, 0.0) : away.normalize();
            target.knockback(1.1, -away.x, -away.z);
            target.hurtMarked = true;
        } finally {
            reflecting = false;
        }
    }

    /** Метательный диск попал в носителя купола: диск отскакивает, а владелец получает тот же урон. */
    public static void deflectDisc(ServerLevel level, LivingEntity domed, Entity disc, Entity owner, float damage) {
        Vec3 dir = disc.position().subtract(center(domed));
        dir = dir.lengthSqr() < 1.0E-6 ? randomUnit(level) : dir.normalize();
        hitEffects(level, domed, dir, Mth.clamp(damage / 10.0F, 0.6F, 1.6F));
        if (!reflecting && owner instanceof LivingEntity target && target != domed) {
            reflectDamage(level, domed, target, damage);
        }
    }

    // ------------------------------------------------------------------ эффекты попадания и распада

    /**
     * Вспышка в точке удара: искры вразлёт, звук, круги по сфере и пакет клиентам для волны на самой сфере.
     * dir - единичный вектор от центра купола к месту удара.
     */
    private static void hitEffects(ServerLevel level, LivingEntity domed, Vec3 dir, float power) {
        Vec3 c = center(domed);
        Vec3 pt = c.add(dir.scale(RADIUS));

        sound(level, pt, SoundEvents.SHIELD_BLOCK, 0.9F, 1.55F);
        sound(level, pt, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.2F * power, 0.8F + level.random.nextFloat() * 0.3F);
        sound(level, pt, SoundEvents.CONDUIT_ATTACK_TARGET, 0.45F, 1.6F);

        int sparks = (int) (18 * power);
        for (int i = 0; i < sparks; i++) {                 // искры веером наружу от точки удара
            Vec3 v = randomUnit(level);
            if (v.dot(dir) < 0.0) v = v.scale(-1.0);
            v = v.add(dir).normalize();
            shoot(level, (i % 4 == 0) ? ParticleTypes.END_ROD : ParticleTypes.ELECTRIC_SPARK, pt, v, 0.22 * power);
        }

        RIPPLES.add(new Ripple(level, domed.getUUID(), dir));
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(domed,
                new DomeHitPayload(domed.getId(), (float) dir.x, (float) dir.y, (float) dir.z));
    }

    private static void sync(LivingEntity entity, int remaining) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, new DomeSyncPayload(entity.getId(), remaining));
    }

    @SubscribeEvent
    public static void onEffectExpired(MobEffectEvent.Expired event) {
        collapse(event.getEntity(), event.getEffectInstance());
    }

    @SubscribeEvent
    public static void onEffectRemoved(MobEffectEvent.Remove event) {
        collapse(event.getEntity(), event.getEffectInstance());
    }

    /** Купол гаснет: осколки света разлетаются по сфере. */
    private static void collapse(LivingEntity entity, MobEffectInstance inst) {
        if (inst == null || !(inst.getEffect().value() instanceof DomeEffect)) return;
        if (!(entity.level() instanceof ServerLevel level)) return;
        sync(entity, 0);
        Vec3 c = center(entity);
        for (int i = 0; i < 90; i++) {
            Vec3 v = randomUnit(level);
            shoot(level, (i % 3 == 0) ? ParticleTypes.END_ROD : ParticleTypes.ELECTRIC_SPARK,
                    c.add(v.scale(RADIUS)), v, 0.3);
        }
        sound(level, c, SoundEvents.CONDUIT_DEACTIVATE, 1.0F, 1.1F);
        sound(level, c, SoundEvents.GLASS_BREAK, 0.9F, 1.5F);
        sound(level, c, SoundEvents.BEACON_DEACTIVATE, 0.8F, 1.4F);
    }
}
