package net.throwndiscs.entity;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DecoratedPotBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.throwndiscs.item.DiscItem;
import net.throwndiscs.item.DiscTier;
import net.throwndiscs.registry.ModEnchantments;
import net.throwndiscs.registry.ModEntities;
import net.throwndiscs.registry.ModItems;

/**
 * Летящий диск: летит прямо, пробивает мобов, отскакивает от блоков
 * (с каждым отскоком быстрее и дальше), затем возвращается к владельцу
 * сквозь блоки. Каждого моба можно задеть один раз туда и один раз обратно.
 */
public class DiscEntity extends Projectile {
    private static final EntityDataAccessor<ItemStack> DATA_ITEM =
            SynchedEntityData.defineId(DiscEntity.class, EntityDataSerializers.ITEM_STACK);

    public static final int BOUNCE_EXTRA_TICKS = 8;
    private static final double BOUNCE_SPEEDUP = 1.12;
    private static final double MAX_SPEED = 2.5;
    private static final int MAX_LIFETIME = 400;

    private int slot = -1;
    private double speed = 0;  // 0 = ещё не задана
    private int outTicks = 0;
    private int maxOutTicks = -1; // -1 = ещё не задан
    private int bounces = 0;
    private int pierced = 0;
    private boolean returning = false;
    private boolean initialised = false;
    private DiscTier tier = DiscTier.COPPER;
    private int soaring = 0;
    private int seeking = 0;
    private int splitLevel = 0;
    private int ricochet = 0;       // зачарование Рикошет: +1 отскок за уровень
    private boolean split = false;      // этот бросок уже раздваивался
    private boolean grappleEnabled = false; // на диске есть зачарование Крюк
    private boolean pulling = false;        // Крюк активирован: владелец притягивается к диску
    private int pullTicks = 0;
    private boolean clone = false;      // true = призрачная копия (никогда не становится предметом)
    private ItemStack weapon = null;    // настоящий диск-родитель: только для расчёта чар/урона, не сохраняется
    private final Set<Integer> hitIds = new HashSet<>();

    public DiscEntity(EntityType<? extends DiscEntity> type, Level level) {
        super(type, level);
    }

    public DiscEntity(Level level, LivingEntity owner, ItemStack stack, int slot) {
        super(ModEntities.DISC.get(), level);
        this.setOwner(owner);
        this.setItem(stack);
        this.slot = slot;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_ITEM, ItemStack.EMPTY);
    }

    /** Можно ли активировать Крюк (только настоящий диск с зачарованием, не копия). */
    public boolean canGrapple() {
        if (!initialised && !level().isClientSide) initialise();
        return grappleEnabled && !clone;
    }

    public void startGrapple() {
        pulling = true;
        pullTicks = 0;
    }

    /** Притягивает владельца к диску; заканчивается, когда владелец долетел или вышло время. */
    private void tickPull(Entity owner) {
        Vec3 toDisc = position().subtract(owner.getBoundingBox().getCenter());
        double dist = toDisc.length();
        if (dist < 1.5 || ++pullTicks > 40) {
            pulling = false;
            return;
        }
        double power = Math.min(1.4, 0.6 + dist * 0.1);
        owner.setDeltaMovement(toDisc.scale(power / dist));
        owner.fallDistance = 0;
        owner.hurtMarked = true; // синхронизировать скорость с клиентом
    }

    public ItemStack getItem() {
        return this.getEntityData().get(DATA_ITEM);
    }

    public void setItem(ItemStack stack) {
        this.getEntityData().set(DATA_ITEM, stack.copyWithCount(1));
    }

    /** Настоящий диск, по которому считаются чары (у призрачной копии - диск-родитель). */
    public ItemStack getWeapon() {
        return weapon != null ? weapon : getItem();
    }

    /** Один раз на сервере: считываем тир и зачарования. */
    private void initialise() {
        initialised = true;
        ItemStack stack = getItem();
        tier = stack.getItem() instanceof DiscItem d ? d.getTier() : DiscTier.COPPER;
        soaring = ModEnchantments.level(level(), stack, ModEnchantments.SOARING);
        seeking = ModEnchantments.level(level(), stack, ModEnchantments.SEEKING);
        splitLevel = ModEnchantments.level(level(), stack, ModEnchantments.SPLITTING);
        ricochet = ModEnchantments.level(level(), stack, ModEnchantments.RICOCHET);
        grappleEnabled = ModEnchantments.level(level(), stack, ModEnchantments.GRAPPLE) > 0;
        weapon = stack;
        if (speed <= 0) speed = tier.speed();
        if (maxOutTicks < 0) {
            int base = DiscTier.BASE_FLIGHT_TICKS;
            maxOutTicks = base + (int) Math.round(base * 0.25 * soaring); // Парение: +25% дальности за уровень
        }
    }

    @Override
    public void tick() {
        super.tick();
        Vec3 pos = position();
        Vec3 vel = getDeltaMovement();

        if (level().isClientSide) {
            setPos(pos.add(vel));
            return;
        }
        if (clone && weapon == null) { // копия после перезагрузки мира - просто исчезает
            discard();
            return;
        }
        if (!initialised) initialise();

        Entity owner = getOwner();
        if (owner == null || !owner.isAlive() || owner.level() != level() || tickCount > MAX_LIFETIME) {
            dropAndDiscard();
            return;
        }

        if (pulling) tickPull(owner);

        if (returning) {
            tickReturn(owner, pos, vel);
        } else {
            tickOutgoing(pos, vel);
        }
    }

    // ---------------------------------------------------------------- outgoing

    private void tickOutgoing(Vec3 pos, Vec3 vel) {
        if (++outTicks > maxOutTicks) {
            startReturn();
            return;
        }
        if (seeking > 0) vel = steerToEnemy(pos, vel);
        setDeltaMovement(vel);

        Vec3 end = pos.add(vel);
        BlockHitResult hit = level().clip(new ClipContext(pos, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (hit.getType() == HitResult.Type.BLOCK) end = hit.getLocation();

        damageAlong(pos, end);
        if (returning) return; // достигли лимита пробития

        if (hit.getType() == HitResult.Type.BLOCK) {
            bounce(hit, vel);
        } else {
            setPos(end);
        }
    }

    private Vec3 steerToEnemy(Vec3 pos, Vec3 vel) {
        if (vel.lengthSqr() < 1.0E-6) return vel;
        Vec3 heading = vel.normalize();
        LivingEntity best = null;
        Vec3 bestDir = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(10),
                e -> e instanceof Enemy && e.isAlive() && !hitIds.contains(e.getId()))) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(pos);
            double d = to.length();
            if (d < 0.5 || to.normalize().dot(heading) < 0.5) continue; // только впереди (~60 град.)
            if (d < bestDist) {
                bestDist = d;
                best = e;
                bestDir = to.normalize();
            }
        }
        if (best == null) return vel;
        Vec3 steered = heading.lerp(bestDir, Math.min(0.12 * seeking, 0.5)).normalize();
        return steered.scale(speed);
    }

    private void bounce(BlockHitResult hit, Vec3 vel) {
        BlockPos blockPos = hit.getBlockPos();
        if (level().getBlockState(blockPos).getBlock() instanceof DecoratedPotBlock) {
            level().destroyBlock(blockPos, true, this); // горшки разбиваются
        }
        Direction face = hit.getDirection();
        Vec3 reflected = switch (face.getAxis()) {
            case X -> new Vec3(-vel.x, vel.y, vel.z);
            case Y -> new Vec3(vel.x, -vel.y, vel.z);
            case Z -> new Vec3(vel.x, vel.y, -vel.z);
        };
        setPos(hit.getLocation().add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.15)));
        trySplit(position(), reflected);
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.ARROW_HIT, SoundSource.PLAYERS, 0.7F, 1.6F);

        bounces++;
        hitIds.clear(); // после отскока мобов можно задеть снова
        if (bounces > tier.bounces() + ricochet) {
            startReturn();
            return;
        }
        speed = Math.min(speed * BOUNCE_SPEEDUP, MAX_SPEED);
        maxOutTicks += BOUNCE_EXTRA_TICKS;
        setDeltaMovement(reflected.normalize().scale(speed));
    }

    private void startReturn() {
        returning = true;
        if (clone) { // копия не возвращается: просто растворяется
            if (level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.POOF, getX(), getY(), getZ(), 4, 0.1, 0.1, 0.1, 0.02);
            }
            discard();
            return;
        }
        hitIds.clear(); // на обратном пути каждого моба можно задеть ещё раз
    }

    // ---------------------------------------------------------------- returning

    private void tickReturn(Entity owner, Vec3 pos, Vec3 vel) {
        Vec3 toOwner = owner.getBoundingBox().getCenter().subtract(pos);
        double dist = toOwner.length();
        double returnSpeed = Math.max(speed * 1.25, 1.2);

        if (dist < Math.max(1.5, returnSpeed) || getBoundingBox().intersects(owner.getBoundingBox())) {
            catchDisc(owner);
            return;
        }
        Vec3 want = toOwner.scale(1.0 / dist).scale(returnSpeed);
        vel = vel.lerp(want, 0.4); // плавный разворот; блоки при возврате игнорируются
        setDeltaMovement(vel);

        Vec3 end = pos.add(vel);
        damageAlong(pos, end);
        setPos(end);
    }

    private void catchDisc(Entity owner) {
        if (clone) {
            discard();
            return;
        }
        if (owner instanceof Player player) {
            if (player.hasInfiniteMaterials()) { // в творческом диск и не покидал руку
                discard();
                return;
            }
            ItemStack stack = getItem().copy();
            Inventory inv = player.getInventory();
            if (slot >= 0 && slot < inv.getContainerSize() && inv.getItem(slot).isEmpty()) {
                inv.setItem(slot, stack);
            } else if (!inv.add(stack)) {
                player.drop(stack, false);
            }
            level().playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.5F, 1.2F);
        } else {
            spawnAtLocation(getItem().copy());
        }
        discard();
    }

    // ---------------------------------------------------------------- damage

    private boolean canHit(Entity e) {
        return e != getOwner() && e.isAlive() && e.canBeHitByProjectile() && !e.isSpectator();
    }

    private void damageAlong(Vec3 from, Vec3 to) {
        AABB sweep = new AABB(from, to).inflate(0.8);
        for (Entity e : level().getEntities(this, sweep, this::canHit)) {
            if (hitIds.contains(e.getId())) continue;
            AABB box = e.getBoundingBox().inflate(0.3);
            if (!box.contains(from) && box.clip(from, to).isEmpty()) continue;

            hitIds.add(e.getId());
            hurtTarget(e);
            trySplit(from, getDeltaMovement());
            if (!returning && ++pierced >= tier.pierce()) {
                startReturn();
                return;
            }
        }
    }

    private void hurtTarget(Entity target) {
        if (!(level() instanceof ServerLevel serverLevel)) return;
        // Купол: диск отражается, цель не получает ни урона, ни слепоты, ни эха, ни молний; владелец получает урон обратно
        if (target instanceof LivingEntity domed && net.throwndiscs.dome.DomeEvents.isDomed(domed)) {
            net.throwndiscs.dome.DomeEvents.deflectDisc(serverLevel, domed, this, getOwner(), tier.damage());
            return;
        }
        ItemStack weapon = this.weapon != null ? this.weapon : getItem();
        DamageSource source = damageSources().thrown(this, getOwner());

        // Острота / Небесная кара / Бич членистоногих и т.п. считаются самой игрой
        float damage = EnchantmentHelper.modifyDamage(serverLevel, weapon, target, source, tier.damage());
        if (target.hurt(source, damage)) {
            int kb = ModEnchantments.level(level(), weapon, Enchantments.KNOCKBACK);
            Vec3 dir = getDeltaMovement().multiply(1, 0, 1).normalize();
            if (target instanceof LivingEntity living) {
                living.knockback(0.4 + 0.5 * kb, -dir.x, -dir.z);
            }
            level().playSound(null, target.getX(), target.getY(), target.getZ(),
                    SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.8F, 1.0F);
        }
        // кольцо эха - только у Резонатора Бездны (диск вардена), у остальных дисков его нет
        if (tier == DiscTier.WARDEN && !clone && target instanceof LivingEntity livingTarget) {
            net.throwndiscs.EchoRingEvents.applyEchoRing(serverLevel, livingTarget, getOwner());
        }
        if (tier == DiscTier.DIVINE && !clone) strikeLightning(serverLevel, target);
        if (tier == DiscTier.WARDEN) wardenHit(serverLevel, target, weapon);
    }

    /** Резонатор Бездны (диск вардена): слепота цели на 5 секунд, звуковая волна и серия ударов как у булавы (WardenCombo). */
    private void wardenHit(ServerLevel serverLevel, Entity target, ItemStack weapon) {
        if (target instanceof LivingEntity living) {
            living.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100, 0));
        }
        serverLevel.sendParticles(ParticleTypes.SONIC_BOOM, target.getX(), target.getY() + target.getBbHeight() * 0.5,
                target.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
        if (!clone) {
            serverLevel.playSound(null, target.getX(), target.getY(), target.getZ(),
                    SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.5F, 1.4F);
            // серия ударов "как булавой": всего WardenCombo.TOTAL_HITS (первый - сам диск)
            net.throwndiscs.WardenCombo.start(serverLevel, target, getOwner(), weapon);
        }
    }

    /** Божественный диск: две молнии в точку попадания (молнии не бьют по призрачным копиям). */
    private void strikeLightning(ServerLevel serverLevel, Entity target) {
        for (int i = 0; i < 2; i++) {
            LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(serverLevel);
            if (bolt == null) continue;
            bolt.moveTo(target.getX(), target.getY(), target.getZ());
            if (getOwner() instanceof ServerPlayer sp) bolt.setCause(sp);
            serverLevel.addFreshEntity(bolt);
        }
    }

    private void dropAndDiscard() {
        if (clone) { // копия НИКОГДА не выдаёт предмет
            discard();
            return;
        }
        Entity owner = getOwner();
        boolean creativeOwner = owner instanceof Player p && p.hasInfiniteMaterials();
        if (!creativeOwner && !getItem().isEmpty()) {
            spawnAtLocation(getItem().copy());
        }
        discard();
    }

    // ---------------------------------------------------------------- splitting

    /**
     * Зачарование "Раздвоение": при первом попадании (в блок или моба) создаём призрачные копии.
     * Копия - отдельная сущность с призрачным предметом-картинкой: она бьёт и отскакивает,
     * но не имеет настоящего предмета, не возвращается и не выпадает - дюпнуть диск нельзя.
     * Копии сами не раздваиваются.
     */
    private void trySplit(Vec3 pos, Vec3 dir) {
        if (clone || split || returning || splitLevel <= 0) return;
        if (!(getOwner() instanceof LivingEntity ownerEntity) || dir.lengthSqr() < 1.0E-6) return;
        split = true;

        for (int i = 0; i < splitLevel; i++) {
            double angle = Math.toRadians((i % 2 == 0 ? 25 : -25) * (i / 2 + 1));
            Vec3 d = dir.normalize().yRot((float) angle).scale(speed);

            DiscEntity c = new DiscEntity(level(), ownerEntity, new ItemStack(ModItems.ghostFor(tier)), slot);
            c.clone = true;
            c.initialised = true;
            c.tier = tier;
            c.weapon = getItem().copy(); // только для урона и зачарований
            c.split = true;
            c.speed = speed;
            c.bounces = bounces;
            c.ricochet = ricochet;
            c.pierced = pierced;
            c.outTicks = outTicks;
            c.maxOutTicks = outTicks + 12;
            c.hitIds.addAll(hitIds);
            c.setPos(pos);
            c.setDeltaMovement(d);
            level().addFreshEntity(c);
        }
        level().playSound(null, pos.x, pos.y, pos.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8F, 1.4F);
    }

    // ---------------------------------------------------------------- save/load

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (!getItem().isEmpty()) tag.put("Item", getItem().save(registryAccess()));
        tag.putInt("Slot", slot);
        tag.putDouble("Speed", speed);
        tag.putInt("OutTicks", outTicks);
        tag.putInt("MaxOutTicks", maxOutTicks);
        tag.putInt("Bounces", bounces);
        tag.putInt("Pierced", pierced);
        tag.putBoolean("Returning", returning);
        tag.putBoolean("Clone", clone);
        tag.putBoolean("Split", split);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Item")) {
            ItemStack.parse(registryAccess(), tag.getCompound("Item")).ifPresent(this::setItem);
        }
        slot = tag.getInt("Slot");
        if (tag.contains("Speed")) speed = tag.getDouble("Speed");
        outTicks = tag.getInt("OutTicks");
        if (tag.contains("MaxOutTicks")) maxOutTicks = tag.getInt("MaxOutTicks");
        bounces = tag.getInt("Bounces");
        pierced = tag.getInt("Pierced");
        returning = tag.getBoolean("Returning");
        clone = tag.getBoolean("Clone");
        split = tag.getBoolean("Split");
    }
}
