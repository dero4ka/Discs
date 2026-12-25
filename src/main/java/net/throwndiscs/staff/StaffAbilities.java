package net.throwndiscs.staff;

import java.util.List;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.throwndiscs.item.KingStaffItem;
import net.throwndiscs.staff.StaffPower.Power;

/** Реализация способностей Посоха Короля (ПКМ). Все числа (урон, радиусы, время) - прямо в коде ниже. */
public final class StaffAbilities {
    private StaffAbilities() {
    }

    /** true - взрыв посоха с TNT ломает блоки как настоящий TNT. По умолчанию выключено, чтобы не портить мир. */
    public static final boolean TNT_BREAKS_BLOCKS = false;

    /** Применяет способность. Возвращает перезарядку в тиках или 0, если способность не сработала. */
    public static int use(ServerPlayer p, ItemStack staff, Block block, Power power) {
        ServerLevel level = (ServerLevel) p.level();
        BlockState state = block.defaultBlockState();
        switch (power.ability()) {
            case COMMAND:
                return command(p, staff, power);
            case SHOCKWAVE:
                float dmg = Mth.clamp(4.0F + StaffPower.hardness(block) * 1.2F, 4.0F, 24.0F);
                shockwave(level, p, state, 4.5, dmg, 0.9, 0.45);
                return power.cooldown();
            case SMASH:
                shockwave(level, p, state, 5.5, 20.0F, 0.8, 0.9);
                return power.cooldown();
            case TNT:
                return tnt(level, p, power);
            case LIGHTNING:
                return lightning(level, p, power);
            case BLINK:
                return blink(level, p, power);
            case FROST:
                return frost(level, p, power);
            case LEAP:
                return leap(level, p, power);
            case WEB:
                return web(level, p, state, power);
            case FLAME:
                return flame(level, p, power);
            case BLESS:
                return bless(level, p, power);
            case REVEAL:
                return reveal(level, p, power);
            case SOUL:
                return soul(level, p, power);
            case SONIC:
                return sonic(level, p, power);
            case GROW:
                return grow(level, p, power);
            case PULL:
                return pull(level, p, power);
            default:
                return 0;
        }
    }

    // ------------------------------------------------------------------ команда

    /** Уровень прав команд посоха: 2 - как у командного блока (без /op, /ban, /kick, /stop). */
    public static final int COMMAND_PERMISSION_LEVEL = 2;

    private static int command(ServerPlayer p, ItemStack staff, Power power) {
        String cmd = KingStaffItem.getCommand(staff);
        if (cmd.isBlank()) {
            p.displayClientMessage(Component.translatable("message.throwndiscs.staff.no_command"), true);
            return 0;
        }
        MinecraftServer server = p.getServer();
        if (server == null) return 0;
        // команды выполняются от имени игрока, но с правами не ниже командного блока: оператор не нужен
        CommandSourceStack source = p.createCommandSourceStack();
        if (!source.hasPermission(COMMAND_PERMISSION_LEVEL)) {
            source = source.withPermission(COMMAND_PERMISSION_LEVEL);
        }
        for (String part : cmd.split(";")) {
            String c = part.trim();
            if (!c.isEmpty()) {
                server.getCommands().performPrefixedCommand(source, c);
            }
        }
        return power.cooldown();
    }

    // ------------------------------------------------------------------ прицел

    private static BlockHitResult rayBlock(Level level, ServerPlayer p, double range) {
        Vec3 eye = p.getEyePosition();
        Vec3 end = eye.add(p.getLookAngle().scale(range));
        return level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
    }

    /** Ближайшее живое существо на линии взгляда. */
    private static LivingEntity rayEntity(Level level, ServerPlayer p, double range) {
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        Vec3 end = eye.add(look.scale(range));
        AABB box = p.getBoundingBox().expandTowards(look.scale(range)).inflate(1.0);
        LivingEntity best = null;
        double bestDist = range * range;
        List<LivingEntity> list = level.getEntitiesOfClass(LivingEntity.class, box, e -> e != p && e.isAlive() && !e.isSpectator());
        for (LivingEntity e : list) {
            Optional<Vec3> hit = e.getBoundingBox().inflate(0.3).clip(eye, end);
            if (hit.isPresent()) {
                double d = eye.distanceToSqr(hit.get());
                if (d < bestDist) {
                    bestDist = d;
                    best = e;
                }
            }
        }
        return best;
    }

    /** Точка, в которую смотрит игрок: существо, блок или конец луча. */
    private static Vec3 target(ServerLevel level, ServerPlayer p, double range) {
        LivingEntity e = rayEntity(level, p, range);
        BlockHitResult hit = rayBlock(level, p, range);
        Vec3 eye = p.getEyePosition();
        if (e != null && (hit.getType() == HitResult.Type.MISS || eye.distanceToSqr(e.position()) < eye.distanceToSqr(hit.getLocation()))) {
            return e.position().add(0.0, e.getBbHeight() * 0.5, 0.0);
        }
        return hit.getType() == HitResult.Type.MISS ? eye.add(p.getLookAngle().scale(range)) : hit.getLocation();
    }

    private static void play(ServerLevel level, Vec3 at, net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch);
    }

    private static void particles(ServerLevel level, ParticleOptions type, Vec3 at, int count, double spread, double speed) {
        level.sendParticles(type, at.x, at.y, at.z, count, spread, spread, spread, speed);
    }

    // ------------------------------------------------------------------ способности

    /** Удар по земле: урон и отбрасывание всех живых вокруг, осколки вставленного блока. */
    private static void shockwave(ServerLevel level, ServerPlayer p, BlockState state, double radius, float damage,
                                  double push, double lift) {
        Vec3 c = p.position();
        DamageSource source = level.damageSources().playerAttack(p);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(radius),
                t -> t != p && t.isAlive() && !t.isSpectator())) {
            if (e.distanceTo(p) > radius) continue;
            e.hurt(source, damage);
            Vec3 dir = e.position().subtract(c).multiply(1.0, 0.0, 1.0);
            dir = dir.lengthSqr() < 1.0E-4 ? new Vec3(0.0, 0.0, 0.0) : dir.normalize();
            e.setDeltaMovement(e.getDeltaMovement().add(dir.x * push, lift, dir.z * push));
            e.hurtMarked = true;
        }
        BlockParticleOption debris = new BlockParticleOption(ParticleTypes.BLOCK, state);
        for (int i = 0; i < 36; i++) {
            double a = i * Math.PI * 2.0 / 36.0;
            level.sendParticles(debris, c.x + Math.cos(a) * 1.2, c.y + 0.2, c.z + Math.sin(a) * 1.2, 0,
                    Math.cos(a), 0.15, Math.sin(a), 0.9 + radius * 0.1);
        }
        particles(level, ParticleTypes.POOF, c.add(0.0, 0.2, 0.0), 14, 0.6, 0.05);
        play(level, c, SoundEvents.ANVIL_LAND, 1.0F, 0.7F);
    }

    private static int tnt(ServerLevel level, ServerPlayer p, Power power) {
        Vec3 t = target(level, p, 40.0);
        level.explode(p, t.x, t.y, t.z, 3.5F, TNT_BREAKS_BLOCKS ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE);
        return power.cooldown();
    }

    private static int lightning(ServerLevel level, ServerPlayer p, Power power) {
        Vec3 t = target(level, p, 60.0);
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt == null) return 0;
        bolt.moveTo(t);
        bolt.setCause(p);
        level.addFreshEntity(bolt);
        return power.cooldown();
    }

    private static int blink(ServerLevel level, ServerPlayer p, Power power) {
        Vec3 look = p.getLookAngle();
        BlockHitResult hit = rayBlock(level, p, 32.0);
        Vec3 dest = hit.getType() == HitResult.Type.MISS ? p.getEyePosition().add(look.scale(32.0))
                : hit.getLocation().subtract(look.scale(0.6));
        Vec3 feet = dest.subtract(0.0, p.getEyeHeight(), 0.0);
        for (int i = 0; i < 10; i++) { // если в точке тесно, отступаем назад по лучу
            Vec3 t = feet.subtract(look.scale(0.4 * i));
            if (level.noCollision(p, p.getBoundingBox().move(t.subtract(p.position())))) {
                Vec3 from = p.position().add(0.0, 1.0, 0.0);
                particles(level, ParticleTypes.PORTAL, from, 40, 0.4, 0.6);
                p.teleportTo(t.x, t.y, t.z);
                p.resetFallDistance();
                particles(level, ParticleTypes.PORTAL, t.add(0.0, 1.0, 0.0), 40, 0.4, 0.6);
                play(level, t, SoundEvents.ENDERMAN_TELEPORT, 1.0F, 1.0F);
                return power.cooldown();
            }
        }
        return 0;
    }

    private static int frost(ServerLevel level, ServerPlayer p, Power power) {
        Vec3 c = p.position();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(6.0),
                t -> t != p && t.isAlive() && !t.isSpectator())) {
            if (e.distanceTo(p) > 6.0) continue;
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 160, 3));
            e.setTicksFrozen(Math.max(e.getTicksFrozen(), 300));
            e.hurt(level.damageSources().freeze(), 4.0F);
        }
        for (int i = 0; i < 48; i++) {
            double a = i * Math.PI * 2.0 / 48.0;
            level.sendParticles(ParticleTypes.SNOWFLAKE, c.x, c.y + 0.3, c.z, 0, Math.cos(a), 0.05, Math.sin(a), 0.5);
        }
        play(level, c, SoundEvents.GLASS_BREAK, 1.0F, 0.6F);
        return power.cooldown();
    }

    private static int leap(ServerLevel level, ServerPlayer p, Power power) {
        p.setDeltaMovement(p.getLookAngle().scale(1.5).add(0.0, 0.7, 0.0));
        p.hurtMarked = true;
        p.resetFallDistance();
        p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 100, 0));
        particles(level, ParticleTypes.ITEM_SLIME, p.position().add(0.0, 0.3, 0.0), 24, 0.4, 0.1);
        play(level, p.position(), SoundEvents.SLIME_JUMP, 1.0F, 0.8F);
        return power.cooldown();
    }

    private static int web(ServerLevel level, ServerPlayer p, BlockState state, Power power) {
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(7.0),
                t -> t != p && t.isAlive() && !t.isSpectator())) {
            if (e.distanceTo(p) > 7.0) continue;
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 120, 4));
            particles(level, new BlockParticleOption(ParticleTypes.BLOCK, state), e.position().add(0.0, 0.5, 0.0), 16, 0.4, 0.05);
        }
        play(level, p.position(), SoundEvents.SPIDER_AMBIENT, 1.0F, 0.6F);
        return power.cooldown();
    }

    private static int flame(ServerLevel level, ServerPlayer p, Power power) {
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(8.0),
                t -> t != p && t.isAlive() && !t.isSpectator())) {
            Vec3 to = e.position().add(0.0, e.getBbHeight() * 0.5, 0.0).subtract(eye);
            if (to.length() > 8.0 || to.normalize().dot(look) < 0.8) continue;
            e.setRemainingFireTicks(160);
            e.hurt(level.damageSources().inFire(), 3.0F);
        }
        for (int i = 0; i < 40; i++) {
            double d = 0.8 + level.random.nextDouble() * 7.0;
            Vec3 at = eye.add(look.scale(d));
            level.sendParticles(ParticleTypes.FLAME, at.x, at.y - 0.2, at.z, 1, 0.25 + d * 0.05, 0.25 + d * 0.05, 0.25 + d * 0.05, 0.01);
        }
        play(level, p.position(), SoundEvents.BLAZE_SHOOT, 1.0F, 0.8F);
        return power.cooldown();
    }

    private static int bless(ServerLevel level, ServerPlayer p, Power power) {
        for (ServerPlayer other : level.players()) {
            if (other.distanceTo(p) > 14.0 || other.isSpectator()) continue;
            other.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 600, 1));
            other.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 600, 1));
            other.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 600, 0));
            particles(level, ParticleTypes.HAPPY_VILLAGER, other.position().add(0.0, 1.0, 0.0), 20, 0.5, 0.1);
        }
        play(level, p.position(), SoundEvents.BEACON_POWER_SELECT, 1.0F, 1.2F);
        return power.cooldown();
    }

    private static int reveal(ServerLevel level, ServerPlayer p, Power power) {
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(24.0),
                t -> t != p && t.isAlive() && !t.isSpectator())) {
            if (e.distanceTo(p) > 24.0) continue;
            e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 400, 0));
        }
        particles(level, ParticleTypes.END_ROD, p.position().add(0.0, 1.0, 0.0), 40, 1.0, 0.2);
        play(level, p.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0F, 1.4F);
        return power.cooldown();
    }

    private static int soul(ServerLevel level, ServerPlayer p, Power power) {
        LivingEntity e = rayEntity(level, p, 24.0);
        if (e == null) {
            p.displayClientMessage(Component.translatable("message.throwndiscs.staff.no_target"), true);
            return 0;
        }
        e.hurt(level.damageSources().indirectMagic(p, p), 8.0F);
        p.heal(4.0F);
        Vec3 from = e.position().add(0.0, e.getBbHeight() * 0.5, 0.0);
        Vec3 to = p.position().add(0.0, 1.0, 0.0);
        for (int i = 0; i <= 12; i++) {
            Vec3 at = from.lerp(to, i / 12.0);
            level.sendParticles(ParticleTypes.SOUL, at.x, at.y, at.z, 1, 0.05, 0.05, 0.05, 0.01);
        }
        play(level, from, SoundEvents.WITHER_SHOOT, 0.6F, 1.6F);
        return power.cooldown();
    }

    private static int sonic(ServerLevel level, ServerPlayer p, Power power) {
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        double range = 24.0;
        Vec3 end = eye.add(look.scale(range));
        DamageSource source = level.damageSources().sonicBoom(p);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().expandTowards(look.scale(range)).inflate(2.0),
                t -> t != p && t.isAlive() && !t.isSpectator())) {
            if (e.getBoundingBox().inflate(0.8).clip(eye, end).isPresent()) {
                e.hurt(source, 12.0F);
                e.setDeltaMovement(e.getDeltaMovement().add(look.scale(1.2)));
                e.hurtMarked = true;
            }
        }
        for (double d = 1.0; d < range; d += 1.5) {
            Vec3 at = eye.add(look.scale(d));
            level.sendParticles(ParticleTypes.SONIC_BOOM, at.x, at.y, at.z, 1, 0.0, 0.0, 0.0, 0.0);
        }
        play(level, eye, SoundEvents.WARDEN_SONIC_BOOM, 1.0F, 1.0F);
        return power.cooldown();
    }

    private static int grow(ServerLevel level, ServerPlayer p, Power power) {
        BlockHitResult hit = rayBlock(level, p, 20.0);
        BlockPos center = hit.getType() == HitResult.Type.MISS ? p.blockPosition() : hit.getBlockPos();
        ItemStack meal = new ItemStack(Items.BONE_MEAL, 64);   // applyBonemeal тратит по 1 за каждый успешный рост
        int grown = 0;
        for (int i = 0; i < 40; i++) {
            BlockPos at = center.offset(level.random.nextInt(9) - 4, level.random.nextInt(5) - 2, level.random.nextInt(9) - 4);
            if (BoneMealItem.applyBonemeal(meal, level, at, p)) {
                level.levelEvent(1505, at, 15);
                grown++;
            }
        }
        p.heal(2.0F);
        return grown > 0 ? power.cooldown() : 10;
    }

    private static int pull(ServerLevel level, ServerPlayer p, Power power) {
        Vec3 c = p.position().add(0.0, 1.0, 0.0);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(14.0),
                t -> t != p && t.isAlive() && !t.isSpectator())) {
            if (e.distanceTo(p) > 14.0) continue;
            Vec3 dir = c.subtract(e.position()).normalize();
            e.setDeltaMovement(dir.scale(1.2).add(0.0, 0.25, 0.0));
            e.hurtMarked = true;
        }
        particles(level, ParticleTypes.REVERSE_PORTAL, c, 60, 1.5, 0.2);
        play(level, c, SoundEvents.ENDERMAN_TELEPORT, 0.8F, 0.5F);
        return power.cooldown();
    }
}
