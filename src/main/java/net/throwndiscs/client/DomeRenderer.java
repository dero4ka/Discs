package net.throwndiscs.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.throwndiscs.ThrownDiscs;
import net.throwndiscs.dome.ClientDomeState;
import net.throwndiscs.dome.DomeEvents;

/**
 * Рисует синий купол вокруг каждого игрока с эффектом "Купол" (включая вас самих - изнутри).
 * Две полупрозрачные оболочки с гексагональной сеткой (свечение, как у заряженного крипера) медленно
 * плывут в разные стороны. Края светятся сильнее (эффект Френеля), при попадании по сфере бежит яркая
 * волна от точки удара. Появление - "выстрел" с отскоком, последние 3 секунды купол мерцает и затем схлопывается.
 */
@EventBusSubscriber(modid = ThrownDiscs.MODID, value = Dist.CLIENT)
public class DomeRenderer {
    private static final ResourceLocation HEX =
            ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "textures/misc/dome_hex.png");

    private static final int LAT = 28;
    private static final int LON = 56;
    private static final int GRID = (LAT + 1) * (LON + 1);

    // единичная сфера считается один раз
    private static final float[] NX = new float[GRID];
    private static final float[] NY = new float[GRID];
    private static final float[] NZ = new float[GRID];
    // цвета вершин, пересчитываются для каждого купола
    private static final int[] CR = new int[GRID];
    private static final int[] CG = new int[GRID];
    private static final int[] CB = new int[GRID];

    static {
        for (int i = 0; i <= LAT; i++) {
            double theta = Math.PI * i / LAT;
            for (int j = 0; j <= LON; j++) {
                double phi = Math.PI * 2.0 * j / LON;
                int idx = i * (LON + 1) + j;
                NX[idx] = (float) (Math.sin(theta) * Math.cos(phi));
                NY[idx] = (float) Math.cos(theta);
                NZ[idx] = (float) (Math.sin(theta) * Math.sin(phi));
            }
        }
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;

        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = event.getCamera().getPosition();
        long now = level.getGameTime();
        float time = now + pt;

        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType outer = null;
        RenderType inner = null;

        for (AbstractClientPlayer p : level.players()) {
            int left = ClientDomeState.remaining(p.getId(), now);
            if (left <= 0 || !p.isAlive()) continue;

            Vec3 pos = p.getPosition(pt);
            Vec3 c = pos.add(0.0, p.getBbHeight() * 0.5, 0.0);
            if (c.distanceToSqr(cam) > 96.0 * 96.0) continue;

            // --- жизненный цикл: появление, мерцание перед концом, схлопывание
            float age = DomeEvents.DURATION_TICKS - left + pt;
            float rem = left - pt;
            float scale = 1.0F;
            float intensity = 1.0F;
            if (age < 10.0F) {                                   // выстрел с отскоком (easeOutBack)
                float x = Math.max(0.0F, age) / 10.0F - 1.0F;
                scale = 1.0F + 2.70158F * x * x * x + 1.70158F * x * x;
                intensity = Math.min(1.0F, age / 3.0F) + 0.9F * (1.0F - Math.min(1.0F, age / 10.0F));
            }
            if (rem < 60.0F) {                                   // последние 3 секунды: всё чаще мигает
                intensity *= 0.55F + 0.45F * Mth.sin(rem * (0.7F + (60.0F - rem) * 0.03F));
            }
            if (rem < 8.0F) {                                    // схлопывание
                float k = Math.max(0.0F, rem / 8.0F);
                scale *= k;
                intensity *= 0.4F + 0.6F * k;
            }
            if (scale < 0.03F) continue;

            // --- общая вспышка от последнего попадания
            long last = ClientDomeState.lastHit(p.getId());
            if (last != Long.MIN_VALUE) {
                float since = (now - last) + pt;
                if (since < 6.0F) intensity *= 1.0F + 0.7F * (1.0F - since / 6.0F);
            }

            float radius = (float) DomeEvents.RADIUS * scale;
            computeColors(c, cam, radius, intensity, ClientDomeState.hits(p.getId()), now, pt, time);

            if (outer == null) {
                outer = RenderType.energySwirl(HEX, Mth.frac(time * 0.0045F), Mth.frac(time * 0.0100F));
                inner = RenderType.energySwirl(HEX, Mth.frac(-time * 0.0030F + 0.37F), Mth.frac(-time * 0.0075F + 0.21F));
            }

            PoseStack ps = event.getPoseStack();
            ps.pushPose();
            ps.translate(c.x - cam.x, c.y - cam.y, c.z - cam.z);
            PoseStack.Pose pose = ps.last();
            drawShell(buffers.getBuffer(outer), pose, radius, 20.0F, 6.0F, 1.0F);
            drawShell(buffers.getBuffer(inner), pose, radius * 1.018F, 14.0F, 4.0F, 0.35F);
            ps.popPose();
        }

        if (outer != null) {
            buffers.endBatch(outer);
            buffers.endBatch(inner);
        }
    }

    /** Цвет каждой вершины: тонкая синяя плёнка + сильное свечение по краю + волны от попаданий. */
    private static void computeColors(Vec3 c, Vec3 cam, float radius, float intensity,
                                      List<ClientDomeState.Hit> hits, long now, float pt, float time) {
        for (int idx = 0; idx < GRID; idx++) {
            float nx = NX[idx], ny = NY[idx], nz = NZ[idx];

            // френель: к краю силуэта купол ярче
            float vx = (float) (cam.x - (c.x + nx * radius));
            float vy = (float) (cam.y - (c.y + ny * radius));
            float vz = (float) (cam.z - (c.z + nz * radius));
            float vl = Mth.sqrt(vx * vx + vy * vy + vz * vz);
            float facing = vl < 1.0E-4F ? 0.0F : Math.abs((nx * vx + ny * vy + nz * vz) / vl);
            float rim = 1.0F - facing;
            rim *= rim;

            float pulse = 0.86F + 0.14F * Mth.sin(time * 0.17F + ny * 5.0F + nx * 2.0F);
            float base = (0.20F + 0.80F * rim) * pulse;

            float boost = 0.0F;
            for (ClientDomeState.Hit h : hits) {
                float t = ((now - h.startTick) + pt) / ClientDomeState.HIT_TICKS;
                if (t < 0.0F || t >= 1.0F) continue;
                float dot = Mth.clamp(nx * h.x + ny * h.y + nz * h.z, -1.0F, 1.0F);
                float ang = (float) Math.acos(dot);
                float front = t * 3.0F;                              // волна бежит по сфере (в радианах)
                float d = (ang - front) / 0.32F;
                float wave = (float) Math.exp(-d * d) * (1.0F - t);
                float e = ang / 0.6F;
                float core = (float) Math.exp(-e * e) * (1.0F - t) * (1.0F - t) * 1.6F;
                boost += wave * 1.5F + core;
            }

            float k = (base + boost * 0.9F) * intensity;
            float r = 0.20F * k + boost * 0.55F * intensity;
            float g = 0.58F * k + boost * 0.45F * intensity;
            float b = 1.00F * k + boost * 0.25F * intensity;
            CR[idx] = Mth.clamp((int) (r * 255.0F), 0, 255);
            CG[idx] = Mth.clamp((int) (g * 255.0F), 0, 255);
            CB[idx] = Mth.clamp((int) (b * 255.0F), 0, 255);
        }
    }

    private static void drawShell(VertexConsumer vc, PoseStack.Pose pose, float radius,
                                  float tilesU, float tilesV, float gain) {
        for (int i = 0; i < LAT; i++) {
            for (int j = 0; j < LON; j++) {
                int a = i * (LON + 1) + j;
                int b = a + 1;
                int cIdx = a + LON + 2;
                int d = a + LON + 1;
                vertex(vc, pose, radius, a, j, i, tilesU, tilesV, gain);
                vertex(vc, pose, radius, b, j + 1, i, tilesU, tilesV, gain);
                vertex(vc, pose, radius, cIdx, j + 1, i + 1, tilesU, tilesV, gain);
                vertex(vc, pose, radius, d, j, i + 1, tilesU, tilesV, gain);
            }
        }
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, float radius, int idx,
                               int j, int i, float tilesU, float tilesV, float gain) {
        float nx = NX[idx], ny = NY[idx], nz = NZ[idx];
        vc.addVertex(pose.pose(), nx * radius, ny * radius, nz * radius)
                .setColor((int) (CR[idx] * gain), (int) (CG[idx] * gain), (int) (CB[idx] * gain), 255)
                .setUv(j / (float) LON * tilesU, i / (float) LAT * tilesV)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, nx, ny, nz);
    }
}
