package net.throwndiscs.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.throwndiscs.ThrownDiscs;
import net.throwndiscs.network.StaffBeamInputPayload;
import net.throwndiscs.staff.ClientBeamState;
import net.throwndiscs.staff.StaffBeam;
import org.joml.Matrix4f;

@EventBusSubscriber(modid = ThrownDiscs.MODID, value = Dist.CLIENT)
public class StaffBeamClient {
    /** ЛКМ с таким посохом не бьёт и не ломает блоки. */
    @SubscribeEvent
    public static void onAttackKey(InputEvent.InteractionKeyMappingTriggered event) {
        Player p = Minecraft.getInstance().player;
        if (event.isAttack() && p != null && StaffBeam.canFire(p)) {
            event.setCanceled(true);
            event.setSwingHand(false);
            if (Minecraft.getInstance().options.keyShift.isDown()) {
                PacketDistributor.sendToServer(new net.throwndiscs.network.StaffAbilityPayload(1));
            }
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            ClientBeamState.ACTIVE.clear();
            return;
        }
        if (mc.player != null && mc.screen == null && mc.options.keyAttack.isDown()
                && !mc.options.keyShift.isDown() && StaffBeam.canFire(mc.player)) {
            PacketDistributor.sendToServer(new StaffBeamInputPayload());
        }
        ClientBeamState.ACTIVE.values().removeIf(until -> until < mc.level.getGameTime());
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || ClientBeamState.ACTIVE.isEmpty()) return;

        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = event.getCamera().getPosition();
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(RenderType.lightning());
        Matrix4f m = ps.last().pose();

        for (int id : ClientBeamState.ACTIVE.keySet()) {
            if (!(mc.level.getEntity(id) instanceof Player p)) continue;
            Vec3 eye = p.getEyePosition(pt);
            Vec3 look = p.getViewVector(pt);
            Vec3 right = Vec3.directionFromRotation(0, p.getViewYRot(pt) + 90);
            double side = p.getMainArm() == HumanoidArm.RIGHT ? 0.35 : -0.35;
            Vec3 from = eye.add(right.scale(side)).add(look.scale(0.6)).add(0, -0.25, 0);

            Vec3 to = StaffBeam.blockEnd(p, eye, look);
            EntityHitResult hit = StaffBeam.entityHit(p, eye, to);
            if (hit != null) {
                // точка на луче взгляда на расстоянии до цели
                to = eye.add(look.scale(eye.distanceTo(hit.getEntity().getBoundingBox().getCenter())));
            }

            float pulse = 1.0F + 0.15F * (float) Math.sin((mc.level.getGameTime() + pt) * 1.6);
            prism(vc, m, from, to, 0.04F * pulse, 255);  // яркое ядро
            prism(vc, m, from, to, 0.10F * pulse, 90);   // свечение
            prism(vc, m, from, to, 0.18F * pulse, 35);
        }
        buffers.endBatch(RenderType.lightning());
        ps.popPose();
    }

    private static void prism(VertexConsumer vc, Matrix4f m, Vec3 a, Vec3 b, float r, int alpha) {
        Vec3 dir = b.subtract(a).normalize();
        Vec3 u = dir.cross(Math.abs(dir.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize().scale(r);
        Vec3 v = dir.cross(u).normalize().scale(r);
        Vec3[] o = {u, v, u.scale(-1), v.scale(-1)};
        for (int i = 0; i < 4; i++) {
            Vec3 p = o[i], q = o[(i + 1) % 4];
            Vec3[] quad = {a.add(p), a.add(q), b.add(q), b.add(p)};
            for (int k = 0; k < 4; k++) vertex(vc, m, quad[k], alpha);
            for (int k = 3; k >= 0; k--) vertex(vc, m, quad[k], alpha); // обратная сторона
        }
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Vec3 p, int alpha) {
        vc.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(255, 255, 255, alpha);
    }
}
