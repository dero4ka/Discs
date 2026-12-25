package net.throwndiscs.entity;

import java.util.Comparator;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.throwndiscs.phantom.PhantomEvents;

/**
 * Фантомный двойник (Shift+ЛКМ с Фантомными клинками): выходит из разлома рядом с хозяином и сам ищет цель.
 * Приоритет: игроки, затем враждебные мобы, затем остальные. Не сохраняется в мире, ничего не выбрасывает.
 */
public class PhantomCloneEntity extends PathfinderMob {
    public static final int EMERGE_TICKS = 16;
    public static final int LIFETIME = 400;          // 20 с
    public static final float DAMAGE = 10.0F;
    private static final int ATTACK_INTERVAL = 12;
    private static final double PLAYER_RANGE = 32.0;
    private static final double MOB_RANGE = 20.0;
    private static final double LEASH = 40.0;        // дальше от хозяина не уходит

    private static final EntityDataAccessor<Optional<UUID>> OWNER =
            SynchedEntityData.defineId(PhantomCloneEntity.class, EntityDataSerializers.OPTIONAL_UUID);

    private int attackDelay;
    private boolean leftHand;

    public PhantomCloneEntity(EntityType<? extends PhantomCloneEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40.0)
                .add(Attributes.MOVEMENT_SPEED, 0.36)
                .add(Attributes.ATTACK_DAMAGE, DAMAGE)
                .add(Attributes.FOLLOW_RANGE, PLAYER_RANGE)
                .add(Attributes.STEP_HEIGHT, 1.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(OWNER, Optional.empty());
    }

    public void setOwner(Player owner) {
        entityData.set(OWNER, Optional.of(owner.getUUID()));
    }

    public UUID getOwnerId() {
        return entityData.get(OWNER).orElse(null);
    }

    public boolean isOwnedBy(Player player) {
        return player.getUUID().equals(getOwnerId());
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
    }

    @Override
    public void aiStep() {
        updateSwingTime(); // без этого у не-монстров взмах руки не анимируется
        super.aiStep();
        if (level().isClientSide && tickCount % 2 == 0) {
            level().addParticle(ParticleTypes.REVERSE_PORTAL, getRandomX(0.6), getRandomY(), getRandomZ(0.6), 0, 0.01, 0);
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        UUID ownerId = getOwnerId();
        ServerPlayer owner = ownerId == null ? null : level().getServer().getPlayerList().getPlayer(ownerId);
        if (owner == null || !owner.isAlive() || owner.level() != level() || tickCount >= LIFETIME) {
            vanish();
            return;
        }
        if (tickCount < EMERGE_TICKS) return; // ещё выходит из разлома
        if (attackDelay > 0) attackDelay--;

        LivingEntity target = getTarget();
        if (target != null && (!isValid(owner, target) || target.distanceToSqr(owner) > LEASH * LEASH)) {
            target = null;
            setTarget(null);
        }
        if (target == null || tickCount % 10 == 0) {
            target = findTarget(owner);
            setTarget(target);
        }

        if (target == null) {
            double distance = distanceToSqr(owner);
            if (distance > 32 * 32) teleportTo(owner.getX(), owner.getY(), owner.getZ());
            else if (distance > 16) getNavigation().moveTo(owner, 1.0);
            else getNavigation().stop();
            return;
        }
        getLookControl().setLookAt(target, 60.0F, 60.0F);
        if (tickCount % 4 == 0) getNavigation().moveTo(target, 1.2);
        if (attackDelay == 0 && getBoundingBox().inflate(1.2, 0.6, 1.2).intersects(target.getBoundingBox())
                && hasLineOfSight(target)) {
            attack(owner, target);
        }
    }

    private LivingEntity findTarget(ServerPlayer owner) {
        LivingEntity current = getTarget();
        return level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(PLAYER_RANGE, 12.0, PLAYER_RANGE),
                        e -> isValid(owner, e)
                                && distanceToSqr(e) <= square(e instanceof Player ? PLAYER_RANGE : MOB_RANGE)
                                && e.distanceToSqr(owner) <= LEASH * LEASH
                                && (e == current || hasLineOfSight(e)))
                .stream()
                .min(Comparator.<LivingEntity>comparingInt(PhantomCloneEntity::priority).thenComparingDouble(this::distanceToSqr))
                .orElse(null);
    }

    private static double square(double v) {
        return v * v;
    }

    private static int priority(LivingEntity e) {
        if (e instanceof Player) return 0;
        return e instanceof Enemy ? 1 : 2;
    }

    private boolean isValid(ServerPlayer owner, LivingEntity e) {
        if (e == this || e == owner || !e.isAlive() || e.level() != level()) return false;
        if (e instanceof ArmorStand || e instanceof AbstractVillager || e.isAlliedTo(owner)) return false;
        if (e instanceof PhantomCloneEntity clone && clone.isOwnedBy(owner)) return false;
        if (e instanceof OwnableEntity pet && owner.getUUID().equals(pet.getOwnerUUID())) return false;
        if (e instanceof Player player) {
            return !player.isCreative() && !player.isSpectator() && owner.canHarmPlayer(player)
                    && !PhantomEvents.isVeiled(player);
        }
        return true;
    }

    private void attack(ServerPlayer owner, LivingEntity target) {
        attackDelay = ATTACK_INTERVAL;
        leftHand = !leftHand;
        swing(leftHand ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND, true);
        DamageSource source;
        if (target instanceof Player) {
            // автор урона - хозяин: урон по игрокам не обнуляется на мирной сложности, и в чате виден убийца
            source = new DamageSource(level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                    .getHolderOrThrow(DamageTypes.MOB_ATTACK), this, owner);
        } else {
            // мобы отвечают двойнику, а не хозяину; опыт и лут всё равно как за убийство игроком
            source = damageSources().mobAttack(this);
            target.setLastHurtByPlayer(owner);
        }
        target.invulnerableTime = 0; // чтобы удары двух двойников не гасили друг друга
        if (target.hurt(source, DAMAGE)) {
            target.knockback(0.3, getX() - target.getX(), getZ() - target.getZ());
        }
        playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.7F, 1.5F);
        ((ServerLevel) level()).sendParticles(ParticleTypes.SWEEP_ATTACK,
                target.getX(), target.getY(0.6), target.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
    }

    private void vanish() {
        ServerLevel level = (ServerLevel) level();
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, getX(), getY() + 1.0, getZ(), 50, 0.25, 0.7, 0.25, 0.08);
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 0.6F, 0.7F);
        discard();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() != null && source.getEntity().getUUID().equals(getOwnerId())) return false;
        return super.hurt(source, amount);
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected boolean shouldDropLoot() {
        return false;
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("Owner")) entityData.set(OWNER, Optional.of(tag.getUUID("Owner")));
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (getOwnerId() != null) tag.putUUID("Owner", getOwnerId());
    }
}
