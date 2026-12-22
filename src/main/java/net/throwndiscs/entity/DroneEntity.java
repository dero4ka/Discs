package net.throwndiscs.entity;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.throwndiscs.client.DroneSoundInstance;
import net.throwndiscs.network.DroneStatePayload;

/**
 * Дрон (все виды - см. DroneType). Появляется по первому нажатию пульта (лежит на земле), по второму нажатию игрок
 * садится "в очки": камера переключается на дрон (клиент: client/DroneFpv), а ввод уходит на сервер пакетом
 * DroneInputPayload и двигает дрон здесь. Перезарядки у пульта нет.
 *
 * Квадрокоптеры (Шершень, Ястреб): W/S/A/D - полёт относительно взгляда, Пробел - вверх, Shift - вниз, мышь - камера и курс.
 * Самолёты (Скорпион, Копьё): мышь - курс и высота (дрон поворачивает с ограниченной скоростью), W/S - тяга.
 * ЛКМ - подрыв, X (настраивается) - выйти из управления, дрон упадёт на месте.
 * Дрон взрывается (урон DroneType.damage, блоки не ломаются, см. DroneBlast) при ударе о моба/игрока, при сильном
 * ударе о блок и по ЛКМ. Без управления (сел на землю, кончилась батарея, потеряна связь) дрон просто падает.
 */
public class DroneEntity extends Entity implements TraceableEntity {
    // ---------------------------------------------------------------- настройки
    /** Дальность связи (блоков). Дальше - потеря сигнала, управление отключается. Не больше расстояния прорисовки сервера. */
    public static final double MAX_RANGE = 96.0;
    /** Лежащий без дела дрон исчезает через столько тиков. */
    public static final int IDLE_DESPAWN_TICKS = 5 * 60 * 20;

    // причины окончания управления (ключи message.throwndiscs.drone.end.N в lang)
    public static final int END_EXIT = 0;
    public static final int END_BATTERY = 1;
    public static final int END_SIGNAL = 2;
    public static final int END_DESTROYED = 3;
    public static final int END_PILOT = 4;

    private static final EntityDataAccessor<Optional<UUID>> DATA_OWNER =
            SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Boolean> DATA_CONTROLLED =
            SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.BOOLEAN);

    /** Дрон каждого владельца (только сервер). Чистится при удалении дрона и при остановке сервера. */
    private static final Map<UUID, DroneEntity> BY_OWNER = new HashMap<>();

    private final DroneType droneType;

    // ---- сервер: ввод пилота
    private float inForward, inStrafe, inVertical, inYaw, inPitch;
    private boolean reqDetonate, reqExit;
    private float throttle = 0.65F;
    private int controlTicks, controlAge;
    private int idleTicks, offlineTicks;
    private boolean exploded;

    // ---- клиент: плавный наклон корпуса, вращение винтов, сглаженный курс (читает DroneRenderer и DroneFpv)
    public float leanPitch, leanPitchO, leanRoll, leanRollO;
    public float propSpin, propSpinO, propSpeed;
    public float viewYaw, viewYawO, viewPitch, viewPitchO;
    private boolean viewInit;
    private float lastYaw;

    public DroneEntity(EntityType<? extends DroneEntity> type, Level level, DroneType droneType) {
        super(type, level);
        this.droneType = droneType;
        this.setSilent(true); // шаги и прочие звуки Entity не нужны, свои звуки играем сами
    }

    public DroneType getDroneType() {
        return droneType;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_OWNER, Optional.empty());
        builder.define(DATA_CONTROLLED, false);
    }

    // ------------------------------------------------------------------ владелец и поиск

    public void setOwner(Player player) {
        this.entityData.set(DATA_OWNER, Optional.of(player.getUUID()));
        BY_OWNER.put(player.getUUID(), this);
    }

    public UUID getOwnerId() {
        return this.entityData.get(DATA_OWNER).orElse(null);
    }

    @Override
    public Entity getOwner() {
        UUID id = getOwnerId();
        return id == null ? null : this.level().getPlayerByUUID(id);
    }

    public boolean isControlled() {
        return this.entityData.get(DATA_CONTROLLED);
    }

    /** Дрон этого игрока, если он есть (даже в другом измерении или мёртвый - проверку делает вызывающий). */
    public static DroneEntity registered(UUID owner) {
        DroneEntity d = BY_OWNER.get(owner);
        if (d != null && d.isRemoved()) {
            BY_OWNER.remove(owner, d);
            return null;
        }
        return d;
    }

    public static void clearRegistry() {
        BY_OWNER.clear();
    }

    // ------------------------------------------------------------------ управление

    /** Включает управление: камера игрока переходит на дрон. false - уже управляется или взорван. */
    public boolean startControl(ServerPlayer pilot) {
        if (isControlled() || exploded || isRemoved()) return false;
        controlTicks = droneType.flightTicks;
        controlAge = 0;
        throttle = 0.65F;
        inYaw = pilot.getYRot();
        inPitch = droneType.isPlane() ? -18.0F : pilot.getXRot();
        inForward = inStrafe = inVertical = 0.0F;
        reqDetonate = false;
        reqExit = false;
        if (droneType.isPlane()) { // самолёт стартует с лёгким набором высоты
            setRot(inYaw, -18.0F);
            setDeltaMovement(direction(inYaw, -18.0F).scale(droneType.minSpeed * 0.8));
        }
        this.entityData.set(DATA_CONTROLLED, true);
        PacketDistributor.sendToPlayer(pilot, new DroneStatePayload(true, getId(), droneType.flightTicks));
        this.level().playSound(null, getX(), getY(), getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.9F, 1.9F);
        return true;
    }

    /** Выключает управление (камера возвращается к игроку). reason - одна из END_*. */
    public void endControl(ServerPlayer pilot, int reason) {
        if (!isControlled()) return;
        this.entityData.set(DATA_CONTROLLED, false);
        reqDetonate = false;
        reqExit = false;
        if (pilot != null) {
            PacketDistributor.sendToPlayer(pilot, new DroneStatePayload(false, getId(), 0));
            pilot.displayClientMessage(Component.translatable("message.throwndiscs.drone.end." + reason), true);
            this.level().playSound(null, getX(), getY(), getZ(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.8F, 1.6F);
        }
    }

    /** Ввод пилота за один тик клиента (приходит пакетом DroneInputPayload). */
    public void applyInput(float forward, float strafe, float vertical, float yaw, float pitch,
                           boolean detonate, boolean exit) {
        inForward = unit(forward);
        inStrafe = unit(strafe);
        inVertical = unit(vertical);
        if (Float.isFinite(yaw)) inYaw = Mth.wrapDegrees(yaw);
        if (Float.isFinite(pitch)) inPitch = Mth.clamp(pitch, -90.0F, 90.0F);
        if (detonate) reqDetonate = true;
        if (exit) reqExit = true;
    }

    private static float unit(float v) {
        return Float.isFinite(v) ? Mth.clamp(v, -1.0F, 1.0F) : 0.0F;
    }

    /** Единичный вектор взгляда по курсу и наклону (наклон вниз - положительный, как у Minecraft). */
    private static Vec3 direction(float yaw, float pitch) {
        double y = yaw * (Math.PI / 180.0);
        double p = pitch * (Math.PI / 180.0);
        return new Vec3(-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p));
    }

    // ------------------------------------------------------------------ тик

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            clientTick();
        } else {
            serverTick();
        }
    }

    private void serverTick() {
        UUID ownerId = getOwnerId();
        ServerPlayer pilot = null;
        if (ownerId != null) {
            BY_OWNER.put(ownerId, this);
            if (this.level().getPlayerByUUID(ownerId) instanceof ServerPlayer sp) pilot = sp;
        }
        if (isControlled()) {
            controlledTick(pilot);
        } else {
            idleTick(pilot);
        }
    }

    private void controlledTick(ServerPlayer pilot) {
        if (pilot == null || !pilot.isAlive() || pilot.isSpectator()) {
            endControl(pilot, END_PILOT);
            return;
        }
        if (reqExit) {
            endControl(pilot, END_EXIT);
            return;
        }
        if (reqDetonate) {
            detonate();
            return;
        }
        if (--controlTicks <= 0) {
            endControl(pilot, END_BATTERY);
            return;
        }
        if (distanceTo(pilot) > MAX_RANGE) {
            endControl(pilot, END_SIGNAL);
            return;
        }
        controlAge++;

        Vec3 vel;
        if (droneType.isPlane()) {
            vel = planeVelocity();
        } else {
            vel = quadVelocity();
        }
        setDeltaMovement(vel);
        move(MoverType.SELF, vel);

        // сколько скорости съел удар (move обнуляет составляющие, в которые упёрлись)
        Vec3 after = getDeltaMovement();
        if (controlAge > 8 && vel.subtract(after).length() > droneType.crashSpeed) {
            detonate();
            return;
        }
        // таран: любое живое существо (кроме пилота), на достаточной скорости
        if (after.length() > 0.12) {
            UUID ownerId = getOwnerId();
            boolean hit = !this.level().getEntities(this, getBoundingBox().inflate(0.15), e ->
                    e.isAlive() && !e.isSpectator() && e instanceof LivingEntity
                            && !e.getUUID().equals(ownerId)).isEmpty();
            if (hit) {
                detonate();
            }
        }
    }

    private Vec3 quadVelocity() {
        setRot(inYaw, inPitch);
        double yawRad = inYaw * (Math.PI / 180.0);
        double fx = -Math.sin(yawRad), fz = Math.cos(yawRad); // вперёд
        double lx = Math.cos(yawRad), lz = Math.sin(yawRad);  // влево
        double mx = fx * inForward + lx * inStrafe;
        double mz = fz * inForward + lz * inStrafe;
        double len = Math.sqrt(mx * mx + mz * mz);
        if (len > 1.0) {
            mx /= len;
            mz /= len;
        }
        Vec3 target = new Vec3(mx * droneType.maxSpeed, inVertical * droneType.vertSpeed, mz * droneType.maxSpeed);
        Vec3 vel = getDeltaMovement();
        return vel.add(target.subtract(vel).scale(droneType.accel));
    }

    private Vec3 planeVelocity() {
        throttle = Mth.clamp(throttle + inForward * 0.025F, 0.0F, 1.0F); // W - прибавить тягу, S - убавить
        // первые полсекунды после запуска самолёт набирает высоту, чтобы не врезаться сразу в землю
        float wantPitch = controlAge < 30 ? Math.min(inPitch, -12.0F) : inPitch;
        wantPitch = Mth.clamp(wantPitch, -75.0F, 75.0F);
        float yaw = getYRot();
        float pitch = getXRot();
        yaw += Mth.clamp(Mth.wrapDegrees(inYaw - yaw), -droneType.turnYaw, droneType.turnYaw);
        pitch += Mth.clamp(wantPitch - pitch, -droneType.turnPitch, droneType.turnPitch);
        setRot(yaw, pitch);
        double speed = Mth.lerp(throttle, droneType.minSpeed, droneType.maxSpeed);
        Vec3 target = direction(yaw, pitch).scale(speed);
        Vec3 vel = getDeltaMovement();
        return vel.add(target.subtract(vel).scale(droneType.accel));
    }

    private void idleTick(ServerPlayer pilot) {
        Vec3 v = getDeltaMovement();
        double drag = droneType.isPlane() ? 0.9 : 0.7;
        v = new Vec3(v.x * drag, (v.y - 0.04) * 0.98, v.z * drag);
        setDeltaMovement(v);
        move(MoverType.SELF, v);
        if (onGround()) {
            setDeltaMovement(getDeltaMovement().multiply(0.5, 0.0, 0.5));
        }
        if (++idleTicks > IDLE_DESPAWN_TICKS) {
            discard();
            return;
        }
        if (pilot == null) {
            if (++offlineTicks > 20 * 60) discard(); // владелец давно не в этом мире
        } else {
            offlineTicks = 0;
        }
    }

    private void clientTick() {
        if (!viewInit) {
            viewYaw = viewYawO = getYRot();
            viewPitch = viewPitchO = getXRot();
            lastYaw = getYRot();
            viewInit = true;
        }
        leanPitchO = leanPitch;
        leanRollO = leanRoll;
        propSpinO = propSpin;
        viewYawO = viewYaw;
        viewPitchO = viewPitch;
        // сглаживаем курс и наклон (пакеты приходят раз в тик, без сглаживания картинка дёргается)
        viewYaw += Mth.wrapDegrees(getYRot() - viewYaw) * 0.6F;
        viewPitch += (getXRot() - viewPitch) * 0.6F;

        Vec3 v = getDeltaMovement();
        float targetPitch = 0.0F;
        float targetRoll;
        if (droneType.isPlane()) {
            float dy = Mth.wrapDegrees(getYRot() - lastYaw); // поворот за тик -> крен в вираже
            lastYaw = getYRot();
            targetRoll = Mth.clamp(dy * 3.5F, -38.0F, 38.0F);
        } else {
            double yawRad = getYRot() * (Math.PI / 180.0);
            double fwd = v.x * -Math.sin(yawRad) + v.z * Math.cos(yawRad);
            double left = v.x * Math.cos(yawRad) + v.z * Math.sin(yawRad);
            targetPitch = (float) Mth.clamp(fwd / droneType.maxSpeed, -1.0, 1.0) * 28.0F; // нос вниз при полёте вперёд
            targetRoll = (float) Mth.clamp(-left / droneType.maxSpeed, -1.0, 1.0) * 26.0F; // крен в сторону движения
        }
        leanPitch += (targetPitch - leanPitch) * 0.25F;
        leanRoll += (targetRoll - leanRoll) * 0.25F;
        propSpeed += ((isControlled() ? 1.0F : 0.0F) - propSpeed) * 0.12F;
        propSpin += propSpeed * 110.0F;
        // предсказание: двигаемся по скорости, которую прислал сервер (позицию он поправляет каждый тик)
        setPos(getX() + v.x, getY() + v.y, getZ() + v.z);
    }

    // ------------------------------------------------------------------ взрыв и урон

    public void detonate() {
        if (this.level().isClientSide || exploded) return;
        exploded = true;
        UUID ownerId = getOwnerId();
        if (isControlled()) {
            endControl(ownerId != null && this.level().getPlayerByUUID(ownerId) instanceof ServerPlayer sp ? sp : null,
                    END_DESTROYED);
        }
        if (this.level() instanceof ServerLevel serverLevel) {
            DroneBlast.detonate(serverLevel, this, getOwner(), position().add(0.0, getBbHeight() * 0.5, 0.0));
        }
        discard();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.level().isClientSide || isRemoved() || exploded || isInvulnerableTo(source)) return false;
        Entity attacker = source.getEntity();
        if (attacker != null && attacker.getUUID().equals(getOwnerId())) return false; // свой дрон не сбиваем
        detonate(); // сбитый дрон взрывается
        return true;
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        if (!this.level().isClientSide) {
            UUID ownerId = getOwnerId();
            if (isControlled()) {
                ServerPlayer pilot = ownerId != null && this.level().getPlayerByUUID(ownerId) instanceof ServerPlayer sp ? sp : null;
                endControl(pilot, END_DESTROYED);
            }
            if (ownerId != null) BY_OWNER.remove(ownerId, this);
        }
        super.remove(reason);
    }

    // ------------------------------------------------------------------ прочее

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (this.level().isClientSide && DATA_CONTROLLED.equals(key) && isControlled()) {
            DroneSoundInstance.start(this); // гул моторов, пока дроном управляют
        }
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 128.0 * 128.0;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        UUID id = getOwnerId();
        if (id != null) tag.putUUID("Owner", id);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("Owner")) {
            this.entityData.set(DATA_OWNER, Optional.of(tag.getUUID("Owner")));
        }
    }
}
