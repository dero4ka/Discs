package net.throwndiscs.sun;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.throwndiscs.ThrownDiscs;
import net.throwndiscs.network.SunFxPayload;

/** Четыре способности Благословения Солнца. Блоки не ломаются, себя и союзников не задевает. */
@EventBusSubscriber(modid = ThrownDiscs.MODID)
public class SunAbilities {
    public static final int BEAM = 0;     // ЛКМ
    public static final int FLARE = 1;    // ПКМ
    public static final int STARFALL = 2; // Shift+ПКМ
    public static final int CROWN = 3;    // Shift+ЛКМ

    private static final int[] COOLDOWN = {3 * 20, 10 * 20, 45 * 20, 60 * 20};

    public static final double BLADE_RANGE = 32.0;
    public static final int BLADES = 5;
    public static final int BLADE_FIRST = 8;       // когда срывается первый клинок
    public static final int BLADE_STEP = 3;        // пауза между клинками
    public static final int BLADE_FLIGHT = 6;      // время полёта
    public static final double PILLAR_RADIUS = 9.0;
    public static final int PILLAR_DELAY = 10;
    public static final double JUDGE_RADIUS = 6.0;
    public static final int JUDGE_CHARGE = 40;
    public static final int JUDGE_BEAM = 30;
    public static final int CROWN_TICKS = 15 * 20;

    /**
     * Визуальный взрыв для интеграции с модами переработки взрывов.
     * Сохраняет стандартное событие Level.explode, но не ломает блоки и не наносит урон.
     * Урон и отбрасывание способностей по-прежнему рассчитываются отдельно ниже.
     */
    private static final ExplosionDamageCalculator VISUAL_ONLY_EXPLOSION = new ExplosionDamageCalculator() {
        @Override
        public boolean shouldBlockExplode(Explosion explosion, BlockGetter reader, BlockPos pos,
                                          BlockState state, float power) {
            return false;
        }

        @Override
        public boolean shouldDamageEntity(Explosion explosion, Entity entity) {
            return false;
        }
    };

    private static final Map<UUID, long[]> READY = new HashMap<>();
    private static final List<Task> TASKS = new ArrayList<>();
    private static final Map<UUID, Long> CROWNS = new HashMap<>();

    /** Отложенное действие способности: выполнится в момент at, если заклинатель всё ещё в том же мире. */
    private record Task(long at, ServerLevel level, UUID caster, Consumer<ServerPlayer> action) {}

    private static void later(ServerPlayer player, long at, Consumer<ServerPlayer> action) {
        TASKS.add(new Task(at, player.serverLevel(), player.getUUID(), action));
    }

    public static void cast(ServerPlayer player, int ability) {
        if (player.isSpectator()) return;
        long now = player.server.overworld().getGameTime();
        long[] ready = READY.computeIfAbsent(player.getUUID(), id -> new long[4]);
        if (now < ready[ability]) {
            if (ability != BEAM) {
                long left = (ready[ability] - now + 19) / 20;
                player.displayClientMessage(Component.translatable("message.throwndiscs.sun_cooldown", left), true);
            }
            return;
        }
        ready[ability] = now + COOLDOWN[ability];
        switch (ability) {
            case BEAM -> blades(player, now);
            case FLARE -> pillars(player, now);
            case STARFALL -> judgment(player, now);
            default -> crown(player, now);
        }
    }

    // ---- ЛКМ: пять клинков света появляются за спиной и по очереди летят в цель
    private static void blades(ServerPlayer player, long now) {
        ServerLevel level = player.serverLevel();
        Vec3 eye = player.getEyePosition();
        Vec3 end = player.pick(BLADE_RANGE, 1.0F, false).getLocation();
        double best = eye.distanceToSqr(end);
        Vec3 aimed = null;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(eye, end).inflate(1.0),
                e -> isEnemy(player, e))) {
            if (e.getBoundingBox().inflate(0.4).clip(eye, end).isPresent() && eye.distanceToSqr(e.position()) < best) {
                best = eye.distanceToSqr(e.position());
                aimed = e.getBoundingBox().getCenter();
            }
        }
        Vec3 target = aimed != null ? aimed : end;
        send(player, BEAM, BLADE_FIRST + BLADE_STEP * BLADES + BLADE_FLIGHT + 8, eye, target);
        sound(level, eye, SoundEvents.BEACON_POWER_SELECT, 0.8F, 1.8F);
        for (int i = 0; i < BLADES; i++) {
            later(player, now + BLADE_FIRST + (long) BLADE_STEP * i + BLADE_FLIGHT, caster -> {
                for (LivingEntity e : around(level, caster, target, 2.5)) hurt(caster, e, 7.0F);
                visualBlast(level, caster, target, 1.25F);
                level.sendParticles(ParticleTypes.END_ROD, target.x, target.y, target.z, 8, 0.16, 0.16, 0.16, 0.12);
            });
        }
    }

    // ---- ПКМ: солнечная печать под ногами, затем из неё бьют столпы света
    private static void pillars(ServerPlayer player, long now) {
        ServerLevel level = player.serverLevel();
        Vec3 c = player.position();
        send(player, FLARE, 40, c, c);
        sound(level, c, SoundEvents.BEACON_ACTIVATE, 1.2F, 1.8F);
        later(player, now + PILLAR_DELAY, caster -> {
            for (LivingEntity e : around(level, caster, c, PILLAR_RADIUS)) {
                hurt(caster, e, 18.0F);
                e.knockback(0.9, c.x - e.getX(), c.z - e.getZ());
                e.setDeltaMovement(e.getDeltaMovement().add(0, 0.7, 0));
                e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100, 0));
                e.hurtMarked = true;
            }
            visualBlast(level, caster, c, 3.8F);
            level.sendParticles(ParticleTypes.FLAME, c.x, c.y + 0.2, c.z, 48, 2.8, 0.18, 2.8, 0.035);
        });
        // Восемь отдельных вспышек под основаниями столпов: волна проходит по кругу,
        // и каждый импульс становится отдельным событием для Explosion Overhaul.
        for (int i = 0; i < 8; i++) {
            final int index = i;
            later(player, now + PILLAR_DELAY + 2L + index * 2L, caster -> {
                double angle = Math.PI * 2.0 * index / 8.0;
                Vec3 impact = c.add(Math.cos(angle) * PILLAR_RADIUS * 0.84, 0.15,
                        Math.sin(angle) * PILLAR_RADIUS * 0.84);
                visualBlast(level, caster, impact, 1.35F);
            });
        }
    }

    // ---- Shift+ПКМ: Суд Солнца - печать в точке взгляда, накопление и огромный столп света с неба
    private static void judgment(ServerPlayer player, long now) {
        ServerLevel level = player.serverLevel();
        Vec3 c = player.pick(48.0, 1.0F, false).getLocation();
        send(player, STARFALL, JUDGE_CHARGE + JUDGE_BEAM + 16, c, c);
        sound(level, c, SoundEvents.BEACON_ACTIVATE, 3.0F, 0.5F);
        sound(level, player.position(), SoundEvents.TOTEM_USE, 0.6F, 0.7F);
        later(player, now + JUDGE_CHARGE, caster -> {
            level.sendParticles(ParticleTypes.FLASH, c.x, c.y + 1, c.z, 3, 1, 1, 1, 0);
            sound(level, c, SoundEvents.LIGHTNING_BOLT_THUNDER, 3.0F, 0.6F);
        });
        for (int i = 0; i < JUDGE_BEAM; i += 5) {
            later(player, now + JUDGE_CHARGE + i, caster -> {
                for (LivingEntity e : around(level, caster, c, JUDGE_RADIUS)) hurt(caster, e, 8.0F);
                level.sendParticles(ParticleTypes.LAVA, c.x, c.y + 0.3, c.z, 15, 2.5, 0.2, 2.5, 0);
                sound(level, c, SoundEvents.BLAZE_SHOOT, 2.0F, 0.6F);
            });
        }
        later(player, now + JUDGE_CHARGE + JUDGE_BEAM, caster -> {
            for (LivingEntity e : around(level, caster, c, PILLAR_RADIUS)) {
                hurt(caster, e, 20.0F);
                e.knockback(2.5, c.x - e.getX(), c.z - e.getZ());
                e.hurtMarked = true;
            }
            visualBlast(level, caster, c, 7.0F);
            level.sendParticles(ParticleTypes.FLAME, c.x, c.y + 0.5, c.z, 72, 1.8, 0.75, 1.8, 0.08);
        });
    }

    // ---- Shift+ЛКМ: корона солнца - нимб, огненные сферы и усиления на 15 секунд
    private static void crown(ServerPlayer player, long now) {
        ServerLevel level = player.serverLevel();
        CROWNS.put(player.getUUID(), now + CROWN_TICKS);
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, CROWN_TICKS, 1));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, CROWN_TICKS, 1));
        player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, CROWN_TICKS, 0));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, CROWN_TICKS, 1));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, CROWN_TICKS, 1));
        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, CROWN_TICKS, 0));
        send(player, CROWN, CROWN_TICKS, player.position(), player.position());
        sound(level, player.position(), SoundEvents.TOTEM_USE, 1.0F, 1.3F);
        sound(level, player.position(), SoundEvents.BEACON_ACTIVATE, 1.0F, 1.4F);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        long now = event.getServer().overworld().getGameTime();
        // сначала забираем наступившие действия из списка, потом выполняем
        List<Task> due = new ArrayList<>();
        for (Iterator<Task> it = TASKS.iterator(); it.hasNext(); ) {
            Task task = it.next();
            if (now >= task.at) {
                it.remove();
                due.add(task);
            }
        }
        for (Task task : due) {
            ServerPlayer caster = event.getServer().getPlayerList().getPlayer(task.caster);
            if (caster != null && caster.level() == task.level) task.action.accept(caster);
        }
        for (Iterator<Map.Entry<UUID, Long>> it = CROWNS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Long> entry = it.next();
            ServerPlayer player = event.getServer().getPlayerList().getPlayer(entry.getKey());
            if (player == null || !player.isAlive() || now >= entry.getValue()) {
                it.remove();
                continue;
            }
            if (now % 10 != 0) continue;
            ServerLevel level = player.serverLevel();
            for (LivingEntity target : around(level, player, player.position(), 4.0)) {
                hurt(player, target, 5.0F);
                level.sendParticles(ParticleTypes.FLAME, target.getX(), target.getY(0.5), target.getZ(),
                        10, 0.3, 0.4, 0.3, 0.02);
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        READY.clear();
        TASKS.clear();
        CROWNS.clear();
    }

    private static boolean isEnemy(ServerPlayer caster, LivingEntity e) {
        if (e == caster || !e.isAlive() || e.isSpectator() || e instanceof ArmorStand) return false;
        if (caster.isAlliedTo(e)) return false;
        return !(e instanceof OwnableEntity pet && caster.getUUID().equals(pet.getOwnerUUID()));
    }

    /**
     * Запускает полноценное событие взрыва для совместимых модов эффектов.
     * Ванильное разрушение блоков и урон от этого взрыва отключены: способности
     * наносят свой урон через hurt() и собственную систему отбрасывания.
     */
    private static void visualBlast(ServerLevel level, ServerPlayer caster, Vec3 at, float power) {
        level.explode(caster, caster.damageSources().explosion(caster, caster), VISUAL_ONLY_EXPLOSION,
                at.x, at.y, at.z, power, false, Level.ExplosionInteraction.NONE);
    }

    private static List<LivingEntity> around(ServerLevel level, ServerPlayer caster, Vec3 c, double radius) {
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(radius),
                e -> isEnemy(caster, e) && e.position().distanceToSqr(c) <= radius * radius);
    }

    private static void hurt(ServerPlayer caster, LivingEntity target, float amount) {
        target.invulnerableTime = 0;
        target.igniteForSeconds(5.0F);
        target.hurt(caster.damageSources().indirectMagic(caster, caster), amount);
    }

    private static void send(ServerPlayer player, int kind, int duration, Vec3 a, Vec3 b) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                new SunFxPayload(kind, player.getId(), duration, a.x, a.y, a.z, b.x, b.y, b.z));
    }

    private static void sound(ServerLevel level, Vec3 at, SoundEvent s, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, s, SoundSource.PLAYERS, volume, pitch);
    }
}
