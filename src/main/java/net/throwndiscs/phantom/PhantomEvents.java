package net.throwndiscs.phantom;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.throwndiscs.ThrownDiscs;
import net.throwndiscs.entity.PhantomCloneEntity;
import net.throwndiscs.registry.ModEntities;
import net.throwndiscs.registry.ModItems;
import net.throwndiscs.item.PhantomBladesItem;
import net.throwndiscs.network.PhantomStatePayload;

/** Способности Фантомных клинков (вся логика на сервере). */
@EventBusSubscriber(modid = ThrownDiscs.MODID)
public final class PhantomEvents {
    public static final double DASH_DISTANCE = 9.0;
    public static final int DASH_COOLDOWN = 60;       // 3 с
    public static final float DASH_DAMAGE = 16.0F;
    public static final float CROSS_DAMAGE = 14.0F;
    public static final double CROSS_RANGE = 4.5;
    public static final float SHADOW_MULTIPLIER = 2.5F;
    public static final int SHADOW_COOLDOWN = 100;    // 5 с
    public static final int CLONE_COOLDOWN = 600;    // 30 с
    private static final int COMBO_RESET = 30;
    private static final int SWING_MIN_GAP = 6;
    private static final int CROSS_DELAY = 4;         // удар совпадает с моментом скрещивания в анимации

    private record Combo(int count, long last) {}

    private static final Set<UUID> VEILED = new HashSet<>();
    private static final Map<UUID, Long> TOGGLE_READY = new HashMap<>();
    private static final Map<UUID, Long> DASH_READY = new HashMap<>();
    private static final Map<UUID, Long> SHADOW_READY = new HashMap<>();
    private static final Map<UUID, Long> CLONE_READY = new HashMap<>();
    private static final Map<UUID, Combo> COMBO = new HashMap<>();
    private static final Map<UUID, Long> PENDING_CROSS = new HashMap<>();

    private PhantomEvents() {}

    private static boolean holds(Player player) {
        return player.getMainHandItem().getItem() instanceof PhantomBladesItem
                || player.getOffhandItem().getItem() instanceof PhantomBladesItem;
    }

    private static long now(ServerPlayer player) {
        return player.level().getGameTime();
    }

    private static void sound(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
    }

    private static void broadcast(ServerPlayer player, int kind, int value) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new PhantomStatePayload(player.getId(), kind, value));
    }

    // ---------------------------------------------------------------- невидимость

    public static void toggleVeil(ServerPlayer player) {
        long now = now(player);
        if (now < TOGGLE_READY.getOrDefault(player.getUUID(), 0L)) return; // зажатая ПКМ не должна мигать
        TOGGLE_READY.put(player.getUUID(), now + 10);
        if (VEILED.contains(player.getUUID())) {
            unveil(player);
            player.displayClientMessage(Component.translatable("message.throwndiscs.phantom_blades.visible"), true);
            sound(player, SoundEvents.ILLUSIONER_MIRROR_MOVE, 0.7F, 0.8F);
        } else {
            VEILED.add(player.getUUID());
            player.setInvisible(true);
            broadcast(player, PhantomStatePayload.VEIL, 1);
            // мобы, уже выбравшие игрока целью, теряют его
            for (Mob mob : player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(48.0),
                    m -> m.getTarget() == player)) {
                mob.setTarget(null);
                mob.getNavigation().stop();
            }
            player.displayClientMessage(Component.translatable("message.throwndiscs.phantom_blades.hidden"), true);
            sound(player, SoundEvents.ILLUSIONER_PREPARE_MIRROR, 0.7F, 1.4F);
        }
        player.serverLevel().sendParticles(ParticleTypes.REVERSE_PORTAL,
                player.getX(), player.getY() + 1.0, player.getZ(), 60, 0.3, 0.7, 0.3, 0.06);
    }

    private static void unveil(ServerPlayer player) {
        if (!VEILED.remove(player.getUUID())) return;
        player.setInvisible(player.hasEffect(MobEffects.INVISIBILITY));
        broadcast(player, PhantomStatePayload.VEIL, 0);
    }

    // ---------------------------------------------------------------- рывок

    public static void dash(ServerPlayer player) {
        long now = now(player);
        long ready = DASH_READY.getOrDefault(player.getUUID(), 0L);
        if (now < ready) {
            player.displayClientMessage(Component.translatable("message.throwndiscs.phantom_blades.dash_wait",
                    (ready - now + 19) / 20), true);
            return;
        }
        ServerLevel level = player.serverLevel();
        Vec3 dir = player.getLookAngle();
        if (player.onGround() && dir.y < 0.2) { // с земли и взгляд не вверх: рывок строго вдоль земли
            Vec3 flat = new Vec3(dir.x, 0, dir.z);
            if (flat.lengthSqr() > 1.0E-4) dir = flat.normalize();
        }
        AABB box = player.getBoundingBox();
        Vec3 from = player.position();
        Vec3 offset = Vec3.ZERO;
        double lift = 0;
        for (double d = 0.5; d <= DASH_DISTANCE; d += 0.5) {
            Vec3 step = dir.scale(d).add(0, lift, 0);
            if (!level.noCollision(player, box.move(step))) {
                // пробуем подняться на ступеньку в один блок
                if (level.noCollision(player, box.move(step.add(0, 1.0, 0)))) {
                    lift += 1.0;
                    step = step.add(0, 1.0, 0);
                } else {
                    break;
                }
            }
            offset = step;
        }
        if (offset.lengthSqr() < 1.0) return;
        Vec3 to = from.add(offset);

        Vec3 a = from.add(0, 1.0, 0);
        Vec3 b = to.add(0, 1.0, 0);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                box.minmax(box.move(offset)).inflate(1.5), e -> isEnemy(player, e))) {
            AABB hit = target.getBoundingBox().inflate(1.0);
            if (hit.contains(a) || hit.clip(a, b).isPresent()) {
                strike(player, target, DASH_DAMAGE);
            }
        }
        for (double d = 0; d <= 1.0; d += 0.08) {
            Vec3 p = a.lerp(b, d);
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, p.x, p.y, p.z, 6, 0.15, 0.35, 0.15, 0.02);
            level.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 1, 0.1, 0.2, 0.1, 0.01);
        }
        sound(player, SoundEvents.PHANTOM_SWOOP, 0.8F, 1.3F);
        player.teleportTo(to.x, to.y, to.z);
        player.resetFallDistance();
        sound(player, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 0.7F);
        DASH_READY.put(player.getUUID(), now + DASH_COOLDOWN);
    }

    public static boolean isVeiled(Player player) {
        return VEILED.contains(player.getUUID());
    }

    // ---------------------------------------------------------------- двойники

    /** Shift+ЛКМ: по двойнику справа и слева. */
    public static void summonClones(ServerPlayer player) {
        if (player.isSpectator() || !(player.getMainHandItem().getItem() instanceof PhantomBladesItem)) return;
        long now = now(player);
        long ready = CLONE_READY.getOrDefault(player.getUUID(), 0L);
        if (now < ready) {
            player.displayClientMessage(Component.translatable("message.throwndiscs.phantom_blades.clone_wait",
                    (ready - now + 19) / 20), true);
            return;
        }
        CLONE_READY.put(player.getUUID(), now + CLONE_COOLDOWN);
        ServerLevel level = player.serverLevel();
        float yaw = player.getYRot();
        Vec3 right = new Vec3(-Mth.cos(yaw * Mth.DEG_TO_RAD), 0, -Mth.sin(yaw * Mth.DEG_TO_RAD));
        for (int side = -1; side <= 1; side += 2) {
            PhantomCloneEntity clone = ModEntities.PHANTOM_CLONE.get().create(level);
            if (clone == null) continue;
            Vec3 pos = player.position().add(right.scale(1.7 * side));
            clone.moveTo(pos.x, pos.y, pos.z, yaw, 0.0F);
            if (!level.noCollision(clone)) clone.moveTo(player.getX(), player.getY(), player.getZ(), yaw, 0.0F);
            clone.setYHeadRot(yaw);
            clone.setYBodyRot(yaw);
            clone.setOwner(player);
            clone.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.PHANTOM_BLADES.get()));
            clone.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(ModItems.PHANTOM_BLADES.get()));
            for (EquipmentSlot slot : new EquipmentSlot[] {
                    EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                clone.setItemSlot(slot, player.getItemBySlot(slot).copy());
            }
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                clone.setDropChance(slot, 0.0F); // копии вещей никогда не выпадают
            }
            level.addFreshEntity(clone);
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, clone.getX(), clone.getY() + 1.0, clone.getZ(),
                    70, 0.2, 0.8, 0.2, 0.1);
        }
        sound(player, SoundEvents.ILLUSIONER_PREPARE_MIRROR, 1.0F, 0.7F);
    }

    private static boolean isEnemy(ServerPlayer player, LivingEntity e) {
        if (e instanceof PhantomCloneEntity clone && clone.isOwnedBy(player)) return false;
        return e != player && e.isAlive() && !(e instanceof ArmorStand) && !e.isAlliedTo(player)
                && !(e instanceof Player other && !player.canHarmPlayer(other));
    }

    private static void strike(ServerPlayer player, LivingEntity target, float damage) {
        target.invulnerableTime = 0;
        if (target.hurt(player.damageSources().playerAttack(player), damage)) {
            target.knockback(0.5, player.getX() - target.getX(), player.getZ() - target.getZ());
        }
        target.invulnerableTime = 0; // чтобы обычный удар тем же взмахом тоже прошёл
    }

    // ---------------------------------------------------------------- комбо ударов

    /** Взмах: правый, левый, затем двойной крест. */
    public static void handleSwing(ServerPlayer player) {
        if (player.isSpectator() || !(player.getMainHandItem().getItem() instanceof PhantomBladesItem)) return;
        long now = now(player);
        Combo last = COMBO.get(player.getUUID());
        if (last != null && now - last.last() < SWING_MIN_GAP) return;
        int count = last == null || now - last.last() > COMBO_RESET ? 0 : last.count() + 1;
        COMBO.put(player.getUUID(), new Combo(count, now));
        int move = count % 3;
        broadcast(player, PhantomStatePayload.SWING, move);
        if (move != 0 && player.getOffhandItem().isEmpty()) {
            player.swing(InteractionHand.OFF_HAND, true); // чтобы другие видели взмах левой
        }
        if (move == 2) PENDING_CROSS.put(player.getUUID(), now + CROSS_DELAY);
        sound(player, SoundEvents.PLAYER_ATTACK_SWEEP, 0.6F, 1.3F + 0.2F * move);
    }

    private static void cross(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(CROSS_RANGE), e -> isEnemy(player, e))) {
            Vec3 to = target.getBoundingBox().getCenter().subtract(eye);
            if (to.length() <= CROSS_RANGE && (to.length() < 1.5 || to.normalize().dot(look) > 0.35)
                    && player.hasLineOfSight(target)) {
                strike(player, target, CROSS_DAMAGE);
            }
        }
        Vec3 side = look.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(look).normalize();
        Vec3 center = eye.add(look.scale(2.5));
        for (double t = -1.4; t <= 1.4; t += 0.14) {
            for (int s = -1; s <= 1; s += 2) {
                Vec3 p = center.add(side.scale(t)).add(up.scale(t * s * 0.8));
                level.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 1, 0, 0, 0, 0.0);
                level.sendParticles(ParticleTypes.WITCH, p.x, p.y, p.z, 1, 0.05, 0.05, 0.05, 0.0);
            }
        }
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, center.x, center.y, center.z, 2, 0.4, 0.2, 0.4, 0.0);
        sound(player, SoundEvents.PLAYER_ATTACK_STRONG, 1.0F, 0.6F);
    }

    // ---------------------------------------------------------------- события

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Long cross = PENDING_CROSS.get(player.getUUID());
        if (cross != null && now(player) >= cross) {
            PENDING_CROSS.remove(player.getUUID());
            if (player.isAlive()) cross(player);
        }
        if (!VEILED.contains(player.getUUID())) return;
        boolean hasBlades = player.getInventory().hasAnyMatching(s -> s.getItem() instanceof PhantomBladesItem)
                || player.containerMenu.getCarried().getItem() instanceof PhantomBladesItem;
        if (!hasBlades) {
            unveil(player);
            return;
        }
        player.setInvisible(true);
        if (player.tickCount % 10 == 0) {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 25, 1, true, false, true));
        }
    }

    /** Удар из тени: первый удар из невидимости (раз в 5 с) сильнее и ослепляет. */
    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (!(event.getSource().getDirectEntity() instanceof ServerPlayer player)) return;
        if (!event.getSource().is(DamageTypes.PLAYER_ATTACK) || !VEILED.contains(player.getUUID()) || !holds(player)) return;
        long now = now(player);
        if (now < SHADOW_READY.getOrDefault(player.getUUID(), 0L)) return;
        SHADOW_READY.put(player.getUUID(), now + SHADOW_COOLDOWN);
        LivingEntity target = event.getEntity();
        event.setAmount(event.getAmount() * SHADOW_MULTIPLIER);
        target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0));
        player.serverLevel().sendParticles(ParticleTypes.SOUL, target.getX(), target.getY(0.6), target.getZ(),
                20, 0.3, 0.4, 0.3, 0.05);
        sound(player, SoundEvents.PLAYER_ATTACK_CRIT, 1.0F, 0.6F);
    }

    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent event) {
        if (event.getNewAboutToBeSetTarget() instanceof ServerPlayer player && VEILED.contains(player.getUUID())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        if (event.getEntity() instanceof PhantomCloneEntity
                || event.getEntity() instanceof Player player && holds(player)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) unveil(player);
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer watcher && event.getTarget() instanceof ServerPlayer target
                && VEILED.contains(target.getUUID())) {
            PacketDistributor.sendToPlayer(watcher, new PhantomStatePayload(target.getId(), PhantomStatePayload.VEIL, 1));
        }
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && VEILED.contains(player.getUUID())) {
            broadcast(player, PhantomStatePayload.VEIL, 1);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            unveil(player);
            PENDING_CROSS.remove(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        VEILED.clear();
        TOGGLE_READY.clear();
        DASH_READY.clear();
        SHADOW_READY.clear();
        CLONE_READY.clear();
        COMBO.clear();
        PENDING_CROSS.clear();
    }
}
