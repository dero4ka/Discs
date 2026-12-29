package net.throwndiscs.staff;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.throwndiscs.ThrownDiscs;
import net.throwndiscs.item.KingStaffItem;
import net.throwndiscs.network.CataclysmPayload;
import net.throwndiscs.registry.ModBlocks;

/**
 * "Раскол небес" (Shift + средняя кнопка мыши, посох с творческой травой).
 * Заряд -> взрыв и взлёт -> столб света -> взмахи лучом, дыра сверху расширяется -> финальный удар.
 * Ломаются только блоки выше ног игрока на 3 и более; бедрок и блоки с данными (сундуки и т.п.) остаются.
 */
@EventBusSubscriber(modid = ThrownDiscs.MODID)
public final class StaffCataclysm {
    // Границы фаз в тиках (их же использует отрисовка на клиенте)
    public static final int BURST = 40;
    public static final int PILLAR = 55;
    public static final int SWEEP = 150;
    public static final int FINALE = 260;
    public static final int END = 300;

    public static final int HEIGHT = 64;
    public static final double BEAM_LENGTH = 80.0;
    private static final int BREAK_PER_TICK = 4000;
    private static final int CHECK_PER_TICK = 30000;
    private static final ResourceLocation HOVER =
            ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "cataclysm_hover");

    private static final Map<UUID, Cast> CASTS = new HashMap<>();
    private static final Map<UUID, Job> JOBS = new HashMap<>();

    private static final class Cast {
        final ServerLevel level;
        final float yaw;
        int age;

        Cast(ServerPlayer p) {
            level = p.serverLevel();
            yaw = p.getYRot();
        }
    }

    /** Разрушение идёт порциями и может закончиться уже после анимации. */
    private static final class Job {
        final ServerLevel level;
        final BlockPos base;
        final int radius;
        final List<int[]> columns = new ArrayList<>(); // {x, z}, от центра к краю
        int next;
        int y = 3;
        int age;
        int broken;

        Job(ServerPlayer p, int radius) {
            this.level = p.serverLevel();
            this.base = p.blockPosition();
            this.radius = radius;
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    if (x * x + z * z <= radius * radius) columns.add(new int[] {x, z});
                }
            }
            columns.sort(Comparator.comparingInt(c -> c[0] * c[0] + c[1] * c[1]));
        }
    }

    private StaffCataclysm() {
    }

    /** Направление луча на тике age: вверх, а во время взмахов качается вправо и влево. */
    public static Vec3 beamDir(float yaw, float age) {
        double tilt = 0;
        if (age > SWEEP && age < FINALE) {
            tilt = Math.toRadians(70) * Math.sin((age - SWEEP) / (FINALE - SWEEP) * Math.PI * 2);
        }
        double rad = Math.toRadians(yaw);
        double side = Math.sin(tilt);
        return new Vec3(-Math.cos(rad) * side, Math.cos(tilt), -Math.sin(rad) * side);
    }

    /** Радиус раскола для блока в посохе; 0 - этим блоком раскол не применить. */
    public static int radius(Block block) {
        if (block == ModBlocks.FUSED_CREATIVE_GRASS.get()) return 100; // ширина 200 блоков
        if (block == ModBlocks.CREATIVE_GRASS.get()) return 48;
        return 0;
    }

    public static void start(ServerPlayer p) {
        if (!holdsStaff(p) || CASTS.containsKey(p.getUUID())) return;
        int radius = radius(KingStaffItem.getBlock(p.getMainHandItem()));
        Cast cast = new Cast(p);
        CASTS.put(p.getUUID(), cast);
        JOBS.put(p.getUUID(), new Job(p, radius));
        AttributeInstance gravity = p.getAttribute(Attributes.GRAVITY);
        if (gravity != null) { // временный модификатор: в сохранение не попадает
            gravity.addOrUpdateTransientModifier(
                    new AttributeModifier(HOVER, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p,
                new CataclysmPayload(p.getId(), cast.yaw, true, radius, p.blockPosition()));
        sound(p, SoundEvents.WARDEN_SONIC_CHARGE, 3.0F, 0.6F);
    }

    private static boolean holdsStaff(ServerPlayer p) {
        ItemStack stack = p.getMainHandItem();
        return stack.getItem() instanceof KingStaffItem && radius(KingStaffItem.getBlock(stack)) > 0;
    }

    private static void stop(ServerPlayer p, boolean aborted) {
        if (CASTS.remove(p.getUUID()) == null) return;
        AttributeInstance gravity = p.getAttribute(Attributes.GRAVITY);
        if (gravity != null) gravity.removeModifier(HOVER);
        p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 200, 0));
        p.resetFallDistance();
        if (aborted) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new CataclysmPayload(p.getId(), 0, false, 0, BlockPos.ZERO));
        }
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        work(p);
        Cast c = CASTS.get(p.getUUID());
        if (c == null) return;
        if (!p.isAlive() || p.isSpectator() || p.serverLevel() != c.level || !holdsStaff(p)) {
            stop(p, true);
            JOBS.remove(p.getUUID());
            return;
        }
        int t = ++c.age;
        p.resetFallDistance();

        // подъём на взрыве, затем зависание
        if (t >= BURST && t < PILLAR) move(p, new Vec3(0, 0.3, 0));
        else if (t == PILLAR || (t > PILLAR && t % 5 == 0)) move(p, Vec3.ZERO);

        if (t == BURST) {
            sound(p, SoundEvents.LIGHTNING_BOLT_THUNDER, 6.0F, 0.8F);
            sound(p, SoundEvents.GENERIC_EXPLODE.value(), 4.0F, 0.6F);
            blast(p, 12.0, 12.0F);
        }
        if (t == PILLAR) sound(p, SoundEvents.BEACON_ACTIVATE, 8.0F, 0.5F);
        if (t > SWEEP && t < FINALE && t % 18 == 0) sound(p, SoundEvents.LIGHTNING_BOLT_THUNDER, 8.0F, 1.4F);
        if (t == FINALE) {
            sound(p, SoundEvents.END_PORTAL_SPAWN, 2.0F, 1.4F);
            sound(p, SoundEvents.GENERIC_EXPLODE.value(), 8.0F, 0.5F);
            blast(p, 32.0, 24.0F);
        }
        if (t >= END) stop(p, false);
    }

    /** Очередная порция разрушения: дыра расширяется вместе с разломом в небе. */
    private static void work(ServerPlayer p) {
        Job job = JOBS.get(p.getUUID());
        if (job == null) return;
        if (p.serverLevel() != job.level) {
            JOBS.remove(p.getUUID());
            return;
        }
        int t = ++job.age;
        if (t <= PILLAR) return;
        double open = job.radius * Math.min(1.0, (t - PILLAR) / (double) (FINALE - PILLAR));
        int broke = 0;
        int checked = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        while (job.next < job.columns.size() && broke < BREAK_PER_TICK && checked < CHECK_PER_TICK) {
            int[] col = job.columns.get(job.next);
            if (col[0] * col[0] + col[1] * col[1] > open * open) break;
            int x = job.base.getX() + col[0];
            int z = job.base.getZ() + col[1];
            pos.set(x, job.base.getY(), z);
            int top = job.level.isLoaded(pos) // незагруженные чанки не трогаем
                    ? Math.min(HEIGHT, job.level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - job.base.getY())
                    : 0;
            for (; job.y <= top && broke < BREAK_PER_TICK; job.y++) {
                checked++;
                pos.set(x, job.base.getY() + job.y, z);
                if (destroy(p, job, pos)) broke++;
            }
            if (job.y > top) {
                job.next++;
                job.y = 3;
                checked++;
            }
        }
        if (job.next >= job.columns.size()) JOBS.remove(p.getUUID());
    }

    private static void move(ServerPlayer p, Vec3 motion) {
        p.setDeltaMovement(motion);
        p.hurtMarked = true;
    }

    private static void sound(ServerPlayer p, SoundEvent sound, float volume, float pitch) {
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
    }

    /** Отбрасывает и ранит существ вокруг. */
    private static void blast(ServerPlayer p, double radius, float damage) {
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(radius),
                e -> e != p && e.isAlive() && !e.isSpectator() && !e.isAlliedTo(p))) {
            if (e.hurt(p.damageSources().indirectMagic(p, p), damage)) {
                Vec3 away = e.position().subtract(p.position()).multiply(1, 0, 1).normalize();
                e.push(away.x * 1.4, 0.7, away.z * 1.4);
                e.hurtMarked = true;
            }
        }
        p.serverLevel().sendParticles(ParticleTypes.FLASH, p.getX(), p.getY() + 2, p.getZ(), 3, 1, 1, 1, 0);
    }

    private static boolean destroy(ServerPlayer p, Job job, BlockPos pos) {
        ServerLevel level = job.level;
        if (level.isOutsideBuildHeight(pos)) return false;
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0) return false;
        // приват спавна, режим приключения и запреты других модов
        if (!p.mayBuild() || !level.mayInteract(p, pos) || !EventHooks.onEntityDestroyBlock(p, pos, state)) return false;
        // без выпадения предметов; изредка осколки
        if (++job.broken % 200 == 0) level.levelEvent(2001, pos, Block.getId(state));
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        return true;
    }

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && CASTS.containsKey(p.getUUID())
                && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            event.setCanceled(true); // во время ритуала король неуязвим
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            stop(p, true);
            JOBS.remove(p.getUUID());
        }
    }
}
