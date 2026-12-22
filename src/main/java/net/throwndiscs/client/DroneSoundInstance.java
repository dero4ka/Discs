package net.throwndiscs.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.throwndiscs.entity.DroneEntity;

/** Гул моторов дрона: зацикленный звук, тон и громкость растут со скоростью. Играет, пока дроном управляют. */
public class DroneSoundInstance extends AbstractTickableSoundInstance {
    private final DroneEntity drone;

    public DroneSoundInstance(DroneEntity drone) {
        super(SoundEvents.BEE_LOOP, SoundSource.NEUTRAL, RandomSource.create());
        this.drone = drone;
        this.looping = true;
        this.delay = 0;
        this.volume = 0.6F;
        this.pitch = drone.getDroneType().soundPitch;
        this.x = drone.getX();
        this.y = drone.getY();
        this.z = drone.getZ();
    }

    public static void start(DroneEntity drone) {
        Minecraft.getInstance().getSoundManager().play(new DroneSoundInstance(drone));
    }

    @Override
    public void tick() {
        if (drone.isRemoved() || !drone.isControlled()) {
            stop();
            return;
        }
        this.x = drone.getX();
        this.y = drone.getY();
        this.z = drone.getZ();
        float speed = (float) Math.min(1.0, drone.getDeltaMovement().length() / drone.getDroneType().maxSpeed);
        this.volume = 0.55F + 0.45F * speed;
        this.pitch = drone.getDroneType().soundPitch + 0.8F * speed;
    }
}
