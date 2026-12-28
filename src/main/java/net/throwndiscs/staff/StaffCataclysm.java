package net.throwndiscs.staff;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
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

/**
 * "Раскол небес" (Shift + средняя кнопка мыши, посох с командным блоком).
 * Заряд -> взрыв и взлёт -> столб света, расширяющий дыру сверху -> взмахи лучом -> финальный удар.
 * Ломаются только блоки выше ног игрока на 3 и более; бедрок и блоки с данными (сундуки и т.п.) остаются.
 */
@EventBusSubscriber(modid = ThrownDiscs.MODID)
public final class StaffCataclysm {
    // Границы фаз в тиках (их же использует отрисовка на клиенте)
    public static final int BURST = 30;
    public static final int PILLAR = 40;
    public static final int SWEEP = 100;
    public static final int FINALE = 170;
    public static final int END = 195;

    public static final double RADIUS = 16.0;
    public static final int HEIGHT = 40;
    public static final double BEAM_LENGTH = 48.0;
    private static final double CUT_RADIUS = 3.0;
    private static final int COOLDOWN = 20 * 60;
    private static final String TAG_READY = "KingStaffCataclysmReady";
    private static final ResourceLocation HOVER =
            ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "cataclysm_hover");

    private static final Map<UUID, Cast> CASTS = new HashMap<>();

    private static final class Cast {
        final ServerLevel level;
        final Vec3 anchor;
        final float yaw;
        int age;
        double cleared;
        int broken;

        Cast(ServerPlayer p) {
            level = p.serverLevel();
            anchor = p.position();
            yaw = p.getYRot();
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

    public static void start(ServerPlayer p) {
        if (!holdsStaff(p) || CASTS.containsKey(p.getUUID())) return;
        long now = p.level().getGameTime();
        CompoundTag data = p.getPersistentData();
        long left = data.getLong(TAG_READY) - now;
        if (left > 0 && left <= COOLDOWN) {
            p.displayClientMessage(Component.translatable("message.throwndiscs.staff.cataclysm_cooldown", left / 20 + 1), true);
            return;
        }
        data.putLong(TAG_READY, now + COOLDOWN);
        Cast cast = new Cast(p);
        CASTS.put(p.getUUID(), cast);
        AttributeInstance gravity = p.getAttribute(Attributes.GRAVITY);
        if (gravity != null) { // временный модификатор: в сохранение не попадает
            gravity.addOrUpdateTransientModifier(
                    new AttributeModifier(HOVER, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new CataclysmPayload(p.getId(), cast.yaw, true));
        sound(p, SoundEvents.WARDEN_SONIC_CHARGE, 3.0F, 0.6F);
    }

    private static boolean holdsStaff(ServerPlayer p) {
        ItemStack stack = p.getMainHandItem();
        return stack.getItem() instanceof KingStaffItem
                && KingStaffItem.isCommandBlock(KingStaffItem.getBlock(stack));
    }

    private static void stop(ServerPlayer p, boolean aborted) {
        if (CASTS.remove(p.getUUID()) == null) return;
        AttributeInstance gravity = p.getAttribute(Attributes.GRAVITY);
        if (gravity != null) gravity.removeModifier(HOVER);
        p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 200, 0));
        p.resetFallDistance();
        if (aborted) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new CataclysmPayload(p.getId(), 0, false));
        }
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Cast c = CASTS.get(p.getUUID());
        if (c == null) return;
        if (!p.isAlive() || p.isSpectator() || p.serverLevel() != c.level
                || !holdsStaff(p)) {
            stop(p, true);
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
            blast(p, 10.0, 12.0F);
        }
        if (t == PILLAR) sound(p, SoundEvents.BEACON_ACTIVATE, 6.0F, 0.5F);
        if (t > PILLAR && t <= SWEEP) widen(p, c, 2.0 + (RADIUS - 2.0) * (t - PILLAR) / (SWEEP - PILLAR));
        if (t > SWEEP && t <= FINALE) {
            cut(p, c, beamDir(c.yaw, t));
            if (t % 17 == 0) sound(p, SoundEvents.LIGHTNING_BOLT_THUNDER, 5.0F, 1.4F);
        }
        if (t == FINALE) {
            sound(p, SoundEvents.END_PORTAL_SPAWN, 2.0F, 1.4F);
            sound(p, SoundEvents.GENERIC_EXPLODE.value(), 6.0F, 0.5F);
            blast(p, 20.0, 20.0F);
        }
        if (t >= END) stop(p, false);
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

    /** Расширяет дыру над головой: кольцо от прошлого радиуса до нового. */
    private static void widen(ServerPlayer p, Cast c, double radius) {
        BlockPos base = BlockPos.containing(c.anchor);
        int r = (int) Math.ceil(radius);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > radius || (c.cleared > 0 && d <= c.cleared)) continue;
                for (int y = 3; y <= HEIGHT; y++) {
                    pos.set(base.getX() + x, base.getY() + y, base.getZ() + z);
                    destroy(p, c, pos);
                }
            }
        }
        c.cleared = radius;
    }

    /** Прорезает борозду вдоль наклонённого луча. */
    private static void cut(ServerPlayer p, Cast c, Vec3 dir) {
        Vec3 from = c.anchor.add(0, 6, 0);
        int r = (int) Math.ceil(CUT_RADIUS);
        double minY = c.anchor.y + 3;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (double s = 2; s <= BEAM_LENGTH; s += 2) {
            BlockPos center = BlockPos.containing(from.add(dir.scale(s)));
            for (int x = -r; x <= r; x++) {
                for (int y = -r; y <= r; y++) {
                    for (int z = -r; z <= r; z++) {
                        if (x * x + y * y + z * z > CUT_RADIUS * CUT_RADIUS) continue;
                        pos.set(center.getX() + x, center.getY() + y, center.getZ() + z);
                        if (pos.getY() >= minY) destroy(p, c, pos);
                    }
                }
            }
        }
    }

    private static void destroy(ServerPlayer p, Cast c, BlockPos pos) {
        ServerLevel level = c.level;
        if (level.isOutsideBuildHeight(pos) || !level.isLoaded(pos)) return;
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0) return;
        // приват спавна, режим приключения и запреты других модов
        if (!p.mayBuild() || !level.mayInteract(p, pos) || !EventHooks.onEntityDestroyBlock(p, pos, state)) return;
        // без выпадения предметов, иначе тысячи дропов повесят игру; часть блоков разлетается осколками
        if (++c.broken % 80 == 0) level.levelEvent(2001, pos, Block.getId(state));
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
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
        if (event.getEntity() instanceof ServerPlayer p) stop(p, true);
    }
}
