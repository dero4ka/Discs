package net.throwndiscs.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.throwndiscs.ThrownDiscs;
import net.throwndiscs.entity.DroneEntity;
import net.throwndiscs.network.DroneInputPayload;
import net.throwndiscs.network.DroneStatePayload;

/**
 * Клиентская часть пилотирования дрона (режим "очки FPV").
 * Пока режим включён: камера - это дрон (Minecraft.setCameraEntity), тело игрока стоит на месте
 * (его ввод обнуляется и уходит дрону пакетом), ЛКМ - подрыв, X - выход, скрыт обычный HUD и рука,
 * поверх рисуется экран дрона (DroneOsd), у камеры широкий угол и лёгкая тряска.
 */
@EventBusSubscriber(modid = ThrownDiscs.MODID, value = Dist.CLIENT)
public class DroneFpv {
    public static final KeyMapping EXIT_KEY =
            new KeyMapping("key.throwndiscs.drone_exit", InputConstants.KEY_X, "key.categories.throwndiscs");

    private static final ResourceLocation ANALOG_SHADER = ResourceLocation.withDefaultNamespace("shaders/post/deconverge.json");
    private static final double FPV_FOV = 105.0;
    private static final Set<String> HIDDEN_LAYERS = Set.of("crosshair", "hotbar", "player_health", "armor_level",
            "food_level", "air_level", "experience_bar", "experience_level", "selected_item_name", "vehicle_health",
            "jump_meter", "effects", "spectator_tooltip");

    // ---- состояние (читает DroneOsd)
    public static boolean active;
    public static int ticksLeft;
    public static int ticksTotal = 1;
    public static int ticksSinceStart;
    public static double flown;

    private static int droneId;
    private static int missingTicks;
    private static Vec3 lastPos;
    private static CameraType previousCamera;
    private static boolean pendingDetonate, pendingExit;

    /** Пакет от сервера: управление началось или закончилось. */
    public static void onState(DroneStatePayload p) {
        if (p.active()) {
            start(p.droneId(), p.flightTicks());
        } else {
            stop();
        }
    }

    private static void start(int id, int flightTicks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        active = true;
        droneId = id;
        ticksLeft = ticksTotal = Math.max(1, flightTicks);
        ticksSinceStart = 0;
        flown = 0.0;
        missingTicks = 0;
        lastPos = null;
        pendingDetonate = false;
        pendingExit = false;
        previousCamera = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        bindCamera(mc);
    }

    public static void stop() {
        if (!active) return;
        active = false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.setCameraEntity(mc.player); // заодно выключает пост-эффект
        }
        if (previousCamera != null) {
            mc.options.setCameraType(previousCamera);
        }
        lastPos = null;
    }

    private static void bindCamera(Minecraft mc) {
        if (mc.level == null) return;
        Entity e = mc.level.getEntity(droneId);
        if (e == null) return;
        if (mc.getCameraEntity() != e) {
            mc.setCameraEntity(e);
            try { // эффект аналоговой картинки (расхождение цветов); если шейдера нет, просто без него
                mc.gameRenderer.loadEffect(ANALOG_SHADER);
            } catch (Throwable ignored) {
            }
        }
        if (lastPos == null) lastPos = e.position();
    }

    // ------------------------------------------------------------------ тик

    @SubscribeEvent
    public static void onClientTickPre(ClientTickEvent.Pre event) {
        if (!active) return;
        Minecraft mc = Minecraft.getInstance();
        // камера не у игрока, поэтому прицел смотрит от дрона: не даём ЛКМ/ПКМ ломать и ставить блоки
        mc.options.keyAttack.setDown(false);
        mc.options.keyUse.setDown(false);
    }

    @SubscribeEvent
    public static void onClientTickPost(ClientTickEvent.Post event) {
        if (!active) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !mc.player.isAlive()) {
            active = false;
            return;
        }
        Entity drone = mc.level.getEntity(droneId);
        if (drone == null || drone.isRemoved()) {
            if (++missingTicks > 60) stop();
            return;
        }
        missingTicks = 0;
        bindCamera(mc);
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        if (ticksLeft > 0) ticksLeft--;
        ticksSinceStart++;
        Vec3 p = drone.position();
        if (lastPos != null) flown += p.distanceTo(lastPos);
        lastPos = p;
        while (EXIT_KEY.consumeClick()) {
            pendingExit = true;
        }
    }

    @SubscribeEvent
    public static void onMovementInput(MovementInputUpdateEvent event) {
        if (!active) return;
        Input in = event.getInput();
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        float vertical = (in.jumping ? 1.0F : 0.0F) - (in.shiftKeyDown ? 1.0F : 0.0F);
        int flags = (pendingDetonate ? DroneInputPayload.FLAG_DETONATE : 0) | (pendingExit ? DroneInputPayload.FLAG_EXIT : 0);
        PacketDistributor.sendToServer(new DroneInputPayload(in.forwardImpulse, in.leftImpulse, vertical,
                player.getYRot(), player.getXRot(), (byte) flags));
        pendingDetonate = false;
        pendingExit = false;
        // тело пилота стоит на месте
        in.up = false;
        in.down = false;
        in.left = false;
        in.right = false;
        in.jumping = false;
        in.shiftKeyDown = false;
        in.forwardImpulse = 0.0F;
        in.leftImpulse = 0.0F;
    }

    @SubscribeEvent
    public static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        if (!active) return;
        if (event.isAttack()) {
            pendingDetonate = true; // ЛКМ - подрыв
        }
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    // ------------------------------------------------------------------ картинка

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        if (!active || mc.player == null || mc.level == null || !(mc.getCameraEntity() instanceof DroneEntity drone)) return;
        float pt = (float) event.getPartialTick();
        LocalPlayer p = mc.player;
        // курс и наклон камеры берём прямо с мыши, без задержки сети
        float yaw = Mth.rotLerp(pt, p.yRotO, p.getYRot());
        float pitch = Mth.lerp(pt, p.xRotO, p.getXRot());
        if (drone.getDroneType().isPlane()) { // у самолёта камера смотрит туда, куда он реально летит
            yaw = Mth.rotLerp(pt, drone.viewYawO, drone.viewYaw);
            pitch = Mth.lerp(pt, drone.viewPitchO, drone.viewPitch);
        }
        double t = mc.level.getGameTime() + pt;
        double speed = Mth.clamp(drone.getDeltaMovement().length() / drone.getDroneType().maxSpeed, 0.0, 1.0);
        float shake = (float) (0.05 + speed * 0.35); // вибрация моторов растёт со скоростью
        float jitterRoll = (float) (Math.sin(t * 2.3) * 0.5 + Math.sin(t * 5.1) * 0.3) * shake;
        float jitterPitch = (float) (Math.sin(t * 3.7) * 0.4 + Math.sin(t * 6.3) * 0.25) * shake;
        float bank = Mth.lerp(pt, drone.leanRollO, drone.leanRoll) * 0.8F;
        event.setYaw(yaw);
        event.setPitch(pitch + jitterPitch);
        event.setRoll(bank + jitterRoll);
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov event) {
        if (active && Minecraft.getInstance().getCameraEntity() instanceof DroneEntity) {
            event.setFOV(FPV_FOV);
        }
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (active) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onGuiLayerPre(RenderGuiLayerEvent.Pre event) {
        if (!active) return;
        ResourceLocation name = event.getName();
        if ("minecraft".equals(name.getNamespace()) && HIDDEN_LAYERS.contains(name.getPath())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        active = false;
        lastPos = null;
    }
}
