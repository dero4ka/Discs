package net.throwndiscs.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.throwndiscs.ThrownDiscs;
import org.joml.Matrix4f;

/** Небо раскола: объёмный шейдер и парящие осколки свода. */
@EventBusSubscriber(modid = ThrownDiscs.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class SkyRift {
    private static ShaderInstance shader;
    private static DynamicTexture[] textures;
    private static final Map<Long, List<double[]>> SHARDS = new HashMap<>();

    @SubscribeEvent
    public static void shaders(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(),
                ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "sky_rift"), DefaultVertexFormat.POSITION),
                s -> shader = s);
        buildMaps(); // эрозия считается один раз, пока виден экран загрузки
    }

    private static void buildMaps() {
        if (textures != null) return;
        SkyMaps maps = new SkyMaps(1234L);
        textures = new DynamicTexture[] {upload(maps.data), upload(maps.noise), upload(maps.splat)};
    }

    private static DynamicTexture upload(int[] pixels) {
        NativeImage image = new NativeImage(SkyMaps.N, SkyMaps.N, false);
        for (int i = 0; i < pixels.length; i++) image.setPixelRGBA(i % SkyMaps.N, i / SkyMaps.N, pixels[i]);
        DynamicTexture texture = new DynamicTexture(image);
        texture.setFilter(true, false);
        return texture;
    }

    static void draw(Matrix4f m, Vec3 cam, Vec3 center, float radius, float seconds, float fade) {
        if (shader == null || fade <= 0) return;
        buildMaps();
        Vec3 rel = cam.subtract(center);
        shader.safeGetUniform("CamRel").set((float) rel.x, (float) rel.y, (float) rel.z);
        // число шагов по облакам зависит от настройки "Графика"
        float steps = switch (Minecraft.getInstance().options.graphicsMode().get()) {
            case FAST -> 16;
            case FANCY -> 28;
            case FABULOUS -> 40;
        };
        shader.safeGetUniform("Params").set(seconds, radius, fade, steps);
        for (int i = 0; i < 3; i++) RenderSystem.setShaderTexture(i, textures[i].getId());
        RenderSystem.setShader(() -> shader);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        // плоскость на ближней к камере стороне облачного слоя; сами облака считает шейдер
        double y = center.y + (rel.y < -6 ? -6 : rel.y > 14 ? 14 : rel.y + 0.5);
        float s = radius * 1.8F;
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        float x0 = (float) center.x - s, x1 = (float) center.x + s;
        float z0 = (float) center.z - s, z1 = (float) center.z + s;
        buffer.addVertex(m, x0, (float) y, z0);
        buffer.addVertex(m, x1, (float) y, z0);
        buffer.addVertex(m, x1, (float) y, z1);
        buffer.addVertex(m, x0, (float) y, z1);
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    /** Shape grammar (split): Плита -> две половины с зазором -> ... -> Осколок или пустота. */
    private static void split(Random r, List<double[]> out, double x, double z, double w, double d, int depth) {
        if (depth == 0 || Math.max(w, d) < 2.5) {
            if (r.nextFloat() < 0.6F) {
                out.add(new double[] {x, r.nextDouble() * 9 - 7, z, w * 0.5, 0.4 + r.nextDouble(), d * 0.5,
                        r.nextDouble() * 6.28});
            }
            return;
        }
        double k = 0.35 + r.nextDouble() * 0.3;
        if (w > d) {
            split(r, out, x - w * (1 - k) / 2 - 0.3, z, w * k, d, depth - 1);
            split(r, out, x + w * k / 2 + 0.3, z, w * (1 - k), d, depth - 1);
        } else {
            split(r, out, x, z - d * (1 - k) / 2 - 0.3, w, d * k, depth - 1);
            split(r, out, x, z + d * k / 2 + 0.3, w, d * (1 - k), depth - 1);
        }
    }

    static void shards(CataclysmClient.Painter paint, Vec3 center, long seed, int radius, double open,
                       float t, float fade) {
        if (SHARDS.size() > 8) SHARDS.clear();
        List<double[]> list = SHARDS.computeIfAbsent(seed * 31 + radius, key -> {
            Random r = new Random(key);
            List<double[]> out = new ArrayList<>();
            for (int i = 0; i < 9; i++) {
                double a = i * Math.PI * 2 / 9 + r.nextDouble() * 0.5;
                double dist = radius * (0.55 + r.nextDouble() * 0.45);
                split(r, out, Math.cos(a) * dist, Math.sin(a) * dist, 6 + radius * 0.1, 5 + radius * 0.08, 3);
            }
            return out;
        });
        int alpha = (int) (255 * fade);
        for (double[] b : list) {
            double dist = Math.hypot(b[0], b[2]);
            if (dist > open) continue;
            double drift = 1 + (open - dist) / radius * 0.12 + t * 0.0001;
            Vec3 c = center.add(b[0] * drift, b[1] + Math.sin(t * 0.03 + b[6]) * 0.8, b[2] * drift);
            Vec3 u = new Vec3(Math.cos(b[6] + t * 0.004), Math.sin(b[6]) * 0.3, Math.sin(b[6] + t * 0.004))
                    .normalize();
            Vec3 v = u.cross(new Vec3(0, 1, 0)).normalize();
            Vec3 h = v.cross(u).normalize().scale(b[4]);
            u = u.scale(b[3]);
            v = v.scale(b[5]);
            int lit = (int) (190 * Math.max(0, 1 - dist / (radius * 1.2))) + 25; // низ подсвечен разломом
            Vec3 a0 = c.subtract(u).subtract(v), a1 = c.add(u).subtract(v), a2 = c.add(u).add(v), a3 = c.subtract(u).add(v);
            paint.face(a0.subtract(h), a1.subtract(h), a2.subtract(h), a3.subtract(h), lit, lit * 45 / 100, lit / 3, alpha);
            paint.face(a0.add(h), a1.add(h), a2.add(h), a3.add(h), 30, 8, 10, alpha);
            Vec3[] ring = {a0, a1, a2, a3};
            for (int i = 0; i < 4; i++) {
                Vec3 p = ring[i], q = ring[(i + 1) % 4];
                int side = 30 + lit / (3 + i);
                paint.face(p.subtract(h), q.subtract(h), q.add(h), p.add(h), side, side / 3, side / 4, alpha);
            }
        }
    }
}
