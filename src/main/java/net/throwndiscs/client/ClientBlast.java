package net.throwndiscs.client;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.throwndiscs.ThrownDiscs;
import net.throwndiscs.network.DroneBlastPayload;

/** Тряска камеры от взрыва дрона: сильнее рядом, затухает за ~1.2 с, работает и из камеры дрона. */
@EventBusSubscriber(modid = ThrownDiscs.MODID, value = Dist.CLIENT)
public class ClientBlast {
    private static final double DURATION = 24.0;
    private static final double RANGE = 64.0;

    private static boolean active;
    private static Vec3 pos = Vec3.ZERO;
    private static float power;
    private static long start;

    public static void add(DroneBlastPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        pos = new Vec3(p.x(), p.y(), p.z());
        power = p.power();
        start = mc.level.getGameTime();
        active = true;
    }

    // LOW: срабатывает после DroneFpv и прибавляет тряску к уже выставленным углам
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (!active) return;
        Minecraft mc = Minecraft.getInstance();
        Entity cam = mc.getCameraEntity();
        if (mc.level == null || cam == null) return;
        double age = (mc.level.getGameTime() - start) + event.getPartialTick();
        if (age > DURATION) {
            active = false;
            return;
        }
        double near = Math.pow(Mth.clamp(1.0 - cam.position().distanceTo(pos) / RANGE, 0.0, 1.0), 1.4);
        double decay = 1.0 - age / DURATION;
        double amp = power * near * decay * decay * 3.5; // градусы
        event.setYaw(event.getYaw() + (float) (Math.sin(age * 3.9) * amp * 0.6));
        event.setPitch(event.getPitch() + (float) (Math.sin(age * 5.3 + 1.0) * amp));
        event.setRoll(event.getRoll() + (float) (Math.sin(age * 4.7 + 2.0) * amp * 0.8));
    }
}
