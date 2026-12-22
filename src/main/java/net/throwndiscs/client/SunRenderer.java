package net.throwndiscs.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.throwndiscs.ThrownDiscs;
import net.throwndiscs.network.SunFxPayload;
import net.throwndiscs.sun.ClientSunState;
import net.throwndiscs.sun.SunAbilities;
import org.joml.Matrix4f;

/** Объёмные эффекты Благословения Солнца: светящаяся геометрия с аддитивным смешиванием. */
@EventBusSubscriber(modid = ThrownDiscs.MODID, value = Dist.CLIENT)
public class SunRenderer {
    private static final int GOLD = 0xFFC21E;
    private static final int ORANGE = 0xFF6A00;
    private static final int LIGHT = 0xFFF3B0;
    private static final Vec3 UP = new Vec3(0, 1, 0);

    private static final ResourceLocation FEATHER =
            ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "textures/misc/sun_feather.png");
    private static final ResourceLocation GOLD_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "textures/misc/sun_gold.png");

    private static VertexConsumer vc;
    private static PoseStack.Pose entry;
    private static Matrix4f mat;
    private static Vec3 cam;

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        long now = level.getGameTime();
        List<ClientSunState.Fx> list = ClientSunState.active(now);
        if (list.isEmpty()) return;

        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        cam = event.getCamera().getPosition();
        mat = event.getPoseStack().last().pose();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        entry = event.getPoseStack().last();

        // сначала непрозрачные перья и золото (по текстуре), потом свечение поверх
        for (int kind = 0; kind < 2; kind++) {
            RenderType type = RenderType.entityTranslucentEmissive(kind == 0 ? FEATHER : GOLD_TEXTURE);
            vc = buffers.getBuffer(type);
            for (ClientSunState.Fx fx : list) {
                SunFxPayload d = fx.data();
                if (d.kind() != SunAbilities.CROWN) continue;
                if (level.getEntity(d.entityId()) instanceof LivingEntity le && le.isAlive()
                        && !(le == mc.player && mc.options.getCameraType().isFirstPerson())) {
                    regalia(le, pt, now - fx.start() + pt, d.duration(), kind);
                }
            }
            buffers.endBatch(type);
        }
        vc = buffers.getBuffer(RenderType.lightning());

        for (ClientSunState.Fx fx : list) {
            SunFxPayload d = fx.data();
            float age = now - fx.start() + pt;
            Vec3 a = new Vec3(d.x(), d.y(), d.z());
            switch (d.kind()) {
                case SunAbilities.BEAM -> blades(a, new Vec3(d.x2(), d.y2(), d.z2()), age);
                case SunAbilities.FLARE -> pillars(a, age, d.duration());
                case SunAbilities.STARFALL -> judgment(a, age);
                case SunAbilities.CROWN -> {
                    Entity e = level.getEntity(d.entityId());
                    if (e instanceof LivingEntity le && le.isAlive()) {
                        boolean self = e == mc.player && mc.options.getCameraType().isFirstPerson();
                        crown(le, pt, age, d.duration(), self);
                    }
                }
                default -> { }
            }
        }
        buffers.endBatch(RenderType.lightning());
    }

    // ------------------------------------------------------------------ сцены

    private static final Vec3 X = new Vec3(1, 0, 0);
    private static final Vec3 Z = new Vec3(0, 0, 1);

    /** Пять клинков: проявляются веером за спиной, затем по очереди летят в цель и вспыхивают. */
    private static void blades(Vec3 eye, Vec3 target, float age) {
        Vec3 dir = target.subtract(eye);
        if (dir.lengthSqr() < 0.01) return;
        dir = dir.normalize();
        Vec3 side = dir.cross(UP);
        side = side.lengthSqr() < 1.0E-4 ? X : side.normalize();
        Vec3 up = side.cross(dir).normalize();
        for (int i = 0; i < SunAbilities.BLADES; i++) {
            double ang = Math.PI * (i + 0.5) / SunAbilities.BLADES;
            Vec3 home = eye.add(side.scale(Math.cos(ang) * 1.7)).add(up.scale(Math.sin(ang) * 1.3 - 0.1))
                    .subtract(dir.scale(0.6));
            Vec3 aim = target.subtract(home).normalize();
            float start = SunAbilities.BLADE_FIRST + SunAbilities.BLADE_STEP * i;
            float fly = (age - start) / SunAbilities.BLADE_FLIGHT;
            if (fly < 1.0F) {
                float appear = Mth.clamp((age - i) / 5.0F, 0.0F, 1.0F);
                float k = Math.max(0.0F, fly);
                Vec3 p = home.lerp(target, k * k);
                blade(p, aim, appear);
                goldRing3(p.subtract(aim.scale(0.45)), aim, 0.22F * appear, appear * 0.6F);
                if (fly > 0.0F) spike(p.subtract(aim.scale(0.5)), home.lerp(p, 0.3), 0.12F, ORANGE, 0.7F);
            } else {
                float t = (age - start - SunAbilities.BLADE_FLIGHT) / 8.0F;
                if (t >= 1.0F) continue;
                float fade = 1.0F - t;
                shardBurst(target, 0.35F + t * 1.1F, age + i * 0.7F, fade, 12);
                rays(target, 9, 0.2F + t, 0.8F + t * 2.0F, i * 1.3F, GOLD, fade);
                goldRing3(target, aim, 0.4F + t * 2.0F, fade);
            }
        }
    }

    /** Клинок света: остриё, перекрестие и рукоять. */
    private static void blade(Vec3 c, Vec3 dir, float alpha) {
        Vec3 u = dir.cross(Math.abs(dir.y) < 0.9 ? UP : X).normalize();
        Vec3 v = dir.cross(u);
        Vec3 tip = c.add(dir.scale(0.9));
        Vec3 guard = c.subtract(dir.scale(0.25));
        for (Vec3 n : new Vec3[] {u, v}) {
            quad(guard.add(n.scale(0.11)), c.add(n.scale(0.09)), tip, c, LIGHT, alpha * 0.8F);
            quad(guard.subtract(n.scale(0.11)), c.subtract(n.scale(0.09)), tip, c, LIGHT, alpha * 0.8F);
        }
        tube(guard, tip, 0.025F, 0xFFFFFF, alpha);
        tube(guard.subtract(u.scale(0.3)), guard.add(u.scale(0.3)), 0.04F, GOLD, alpha);
        tube(guard.subtract(dir.scale(0.35)), guard, 0.035F, ORANGE, alpha);
    }

    /** Кольцо поперёк направления dir. */
    private static void goldRing3(Vec3 c, Vec3 dir, float r, float alpha) {
        Vec3 u = dir.cross(Math.abs(dir.y) < 0.9 ? UP : X).normalize();
        ring(c, u, dir.cross(u), r * 0.86F, r, GOLD, alpha);
    }

    /** Солнечная печать на земле: кольца, восьмиконечная звезда из линий и лучи, всё вращается. */
    private static void sigil(Vec3 c, float r, float spin, float alpha) {
        if (r < 0.1F) return;
        ring(c, X, Z, r * 0.96F, r, LIGHT, alpha);
        ring(c, X, Z, r * 0.84F, r * 0.87F, GOLD, alpha * 0.8F);
        ring(c, X, Z, r * 0.36F, r * 0.40F, GOLD, alpha);
        ring(c, X, Z, r * 0.16F, r * 0.18F, LIGHT, alpha);
        for (int i = 0; i < 8; i++) {
            Vec3 a = onCircle(c, X, Z, r * 0.84, spin + Math.PI * 2 * i / 8);
            Vec3 b = onCircle(c, X, Z, r * 0.84, spin + Math.PI * 2 * (i + 3) / 8);
            Vec3 w = b.subtract(a).cross(UP).normalize().scale(r * 0.008);
            quad(a.add(w), b.add(w), b.subtract(w), a.subtract(w), GOLD, alpha * 0.7F);
        }
        for (int i = 0; i < 24; i++) {
            double ang = -spin * 1.5 + Math.PI * 2 * i / 24;
            Vec3 base = onCircle(c, X, Z, r * 0.42, ang);
            Vec3 tip = onCircle(c, X, Z, r * (i % 2 == 0 ? 0.76 : 0.60), ang);
            Vec3 w = tip.subtract(base).cross(UP).normalize().scale(r * 0.022);
            quad(base.add(w), tip, tip, base.subtract(w), ORANGE, alpha * 0.8F);
        }
    }

    /** Столп света: яркая сердцевина, два мягких слоя и кольца, бегущие вверх. */
    private static void column(Vec3 base, double height, float r, float age, float alpha) {
        Vec3 top = base.add(0, height, 0);
        tube(base, top, r * 0.3F, 0xFFFFFF, alpha * 0.8F);
        tube(base, top, r * 0.65F, LIGHT, alpha * 0.35F);
        tube(base, top, r, ORANGE, alpha * 0.22F);
        for (double y = (age * 0.6) % 3.0; y < Math.min(height, 15.0); y += 3.0) {
            ring(base.add(0, y, 0), X, Z, r * 1.15F, r * 1.35F, GOLD, alpha * (float) (1.0 - y / 15.0));
        }
    }

    private static void pillars(Vec3 pos, float age, int duration) {
        Vec3 c = pos.add(0, 0.1, 0);
        float radius = (float) SunAbilities.PILLAR_RADIUS;
        float open = Mth.clamp(age / SunAbilities.PILLAR_DELAY, 0.0F, 1.0F);
        float fade = Mth.clamp((duration - age) / 14.0F, 0.0F, 1.0F);
        sigil(c, radius * (1.0F - (1.0F - open) * (1.0F - open)), age * 0.04F, fade * 0.8F);
        if (age < SunAbilities.PILLAR_DELAY) return;
        float since = age - SunAbilities.PILLAR_DELAY;
        float rise = Mth.clamp(since / 4.0F, 0.0F, 1.0F);
        for (int i = 0; i < 8; i++) {
            Vec3 p = onCircle(c, X, Z, radius * 0.84, age * 0.04 + Math.PI * 2 * i / 8);
            column(p, 9.0 * rise, 0.7F * fade, age + i, fade);
        }
        if (since < 10.0F) {
            float t = since / 10.0F;
            ring(c.add(0, 0.3, 0), X, Z, radius * 1.2F * t - 0.7F, radius * 1.2F * t, LIGHT, 1.0F - t);
            shardBurst(c, radius * 0.58F * t, since, 1.0F - t, 20);
        }
    }

    /** Суд Солнца: печать и кольца в небе, сходящиеся нити света, затем огромный столп и ударная волна. */
    private static void judgment(Vec3 target, float age) {
        Vec3 c = target.add(0, 0.12, 0);
        float radius = (float) SunAbilities.JUDGE_RADIUS;
        float charge = SunAbilities.JUDGE_CHARGE;
        float end = charge + SunAbilities.JUDGE_BEAM;
        if (age < charge) {
            float t = age / charge;
            float open = Math.min(1.0F, t * 2.5F);
            sigil(c, radius * open, age * 0.03F, 0.85F);
            for (int i = 0; i < 3; i++) {                      // три печати поднимаются в небо
                float k = Mth.clamp(t * 3.0F - i, 0.0F, 1.0F);
                sigil(c.add(0, 9 + i * 7, 0), (radius * (1.1F - i * 0.28F)) * k, -age * 0.05F * (i + 1), k * 0.7F);
            }
            for (int i = 0; i < 8; i++) {                      // нити света сходятся в центр
                Vec3 from = onCircle(c, X, Z, radius * (1.0F - t), age * 0.12 + Math.PI * 2 * i / 8);
                tube(from, c.add(0, 23, 0), 0.03F + 0.05F * t, LIGHT, 0.35F + 0.5F * t);
            }
            sphere(c.add(0, 23, 0), 0.3F + 1.6F * t, LIGHT, 0.6F);
            rays(c.add(0, 23, 0), 20, 1.0F * t, 2.0F + 4.0F * t, age * 0.08F, GOLD, t * 0.8F);
        } else if (age < end) {
            float since = age - charge;
            float open = Mth.clamp(since / 4.0F, 0.0F, 1.0F);
            float pulse = 1.0F + 0.08F * Mth.sin(age * 1.4F);
            sigil(c, radius, age * 0.08F, 1.0F);
            column(c, 60.0, radius * 0.6F * open * pulse, age * 2.0F, 1.0F);
            float t = (since % 10.0F) / 10.0F;
            ring(c.add(0, 0.2, 0), X, Z, radius * 1.4F * t - 0.5F, radius * 1.4F * t, GOLD, 1.0F - t);
            for (int i = 0; i < 14; i++) {                     // искры-осколки взмывают вокруг столпа
                float k = (age * 0.05F + i * 0.618F) % 1.0F;
                Vec3 p = onCircle(c.add(0, k * 9.0, 0), X, Z, radius * (0.65 + 0.3 * k), i * 2.4 + age * 0.1);
                spike(p, p.add(0, 0.9, 0), 0.09F, LIGHT, 1.0F - k);
            }
        } else {
            float t = Mth.clamp((age - end) / 16.0F, 0.0F, 1.0F);
            float fade = 1.0F - t;
            float ease = 1.0F - fade * fade * fade;
            sigil(c, radius * (1.0F + ease * 0.5F), age * 0.08F, fade);
            column(c, 60.0, radius * 0.6F * fade * fade, age, fade);
            // Вместо гладкой двойной сферы — рваные раскалённые осколки ударной волны.
            shardBurst(c, (float) SunAbilities.PILLAR_RADIUS * (0.75F + ease * 0.75F), age, fade, 44);
            rays(c, 24, radius * 0.35F, radius * (0.8F + ease * 0.9F), age * 0.11F, GOLD, fade * 0.78F);
            ring(c.add(0, 0.3, 0), X, Z, radius * 2.4F * ease - 1.2F, radius * 2.4F * ease, LIGHT, fade);
        }
    }

    /** Орбитальные сферы, солнечные частицы и свечение - аддитивный проход. Крылья и венец рисует regalia(). */
    private static void crown(LivingEntity le, float pt, float age, int duration, boolean firstPerson) {
        float alpha = fadeInOut(age, duration);
        Vec3 pos = le.getPosition(pt);
        Vec3 x = new Vec3(1, 0, 0);
        Vec3 z = new Vec3(0, 0, 1);
        for (int i = 0; i < 6; i++) {
            double ang = age * 0.12 + Math.PI * 2 * i / 6;
            double h = 0.7 + Math.sin(age * 0.15 + i) * 0.25;
            Vec3 p = pos.add(Math.cos(ang) * 1.7, h, Math.sin(ang) * 1.7);
            sphere(p, 0.07F, 0xFFFFFF, alpha);
            sphere(p, 0.16F, GOLD, alpha * 0.5F);
            Vec3 tail = pos.add(Math.cos(ang - 0.5) * 1.7, h, Math.sin(ang - 0.5) * 1.7);
            spike(p, tail, 0.09F, ORANGE, alpha * 0.7F);
        }
        ring(pos.add(0, 0.08, 0), x, z, 1.55F, 1.68F, ORANGE, alpha * 0.4F);
        if (firstPerson) return;                        // венец и крылья не должны лезть в камеру

        Frame f = Frame.of(le, pt);
        Vec3 halo = haloCenter(le, pos, f);
        glow(halo, f.right, UP, 1.35F + Mth.sin(age * 0.1F) * 0.08F, GOLD, alpha * 0.22F);
        // искры света осыпаются с крыльев
        float open = unfurl(age);
        for (int i = 0; i < 18; i++) {
            float t = (age * 0.018F + i * 0.618F) % 1.0F;
            int side = i % 2 == 0 ? 1 : -1;
            double out = (0.5 + (i * 0.37) % 1.6) * open * WING_SCALE;
            Vec3 p = f.at(wingOrigin(le, pos, f), side, out, 0.15 - t * 0.9, 0.2 + out * 0.15);
            float size = 0.028F * (1.0F - t);
            quad(p.add(0, size * 2, 0), p.add(f.right.scale(size)), p.add(0, -size * 2, 0),
                    p.add(f.right.scale(-size)), LIGHT, alpha * (1.0F - t));
        }
    }

    // ------------------------------------------------------------------ крылья и венец (текстуры)

    private record Frame(Vec3 forward, Vec3 right) {
        static Frame of(LivingEntity le, float pt) {
            float yaw = Mth.lerp(pt, le.yBodyRotO, le.yBodyRot) * Mth.DEG_TO_RAD;
            Vec3 forward = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
            return new Frame(forward, new Vec3(-forward.z, 0, forward.x));
        }

        /** Точка относительно origin: в сторону (side = -1/1), вверх, назад. */
        Vec3 at(Vec3 origin, int side, double out, double up, double back) {
            return origin.add(right.scale(side * out)).add(0, up, 0).subtract(forward.scale(back));
        }
    }

    private static float fadeInOut(float age, int duration) {
        return Math.min(1.0F, age / 10.0F) * Mth.clamp((duration - age) / 30.0F, 0.0F, 1.0F);
    }

    private static float unfurl(float age) {
        float k = 1.0F - Mth.clamp(age / 18.0F, 0.0F, 1.0F);
        return 1.0F - k * k * k;
    }

    private static Vec3 wingOrigin(LivingEntity le, Vec3 pos, Frame f) {
        return pos.add(0, le.getBbHeight() * 0.72, 0).subtract(f.forward.scale(0.2));
    }

    private static Vec3 haloCenter(LivingEntity le, Vec3 pos, Frame f) {
        return pos.add(0, le.getBbHeight() - 0.22, 0).subtract(f.forward.scale(0.38));
    }

    /** kind 0 - перья, kind 1 - золото венца и нимба. */
    private static void regalia(LivingEntity le, float pt, float age, int duration, int kind) {
        float alpha = fadeInOut(age, duration);
        Vec3 pos = le.getPosition(pt);
        Frame f = Frame.of(le, pt);
        if (kind == 0) {
            wing(wingOrigin(le, pos, f), f, -1, age, alpha);
            wing(wingOrigin(le, pos, f), f, 1, age, alpha);
        } else {
            halo(haloCenter(le, pos, f), f, age, alpha);
            diadem(pos.add(0, le.getBbHeight() + 0.04, 0), age, alpha);
        }
    }

    /** Общий размер крыльев. */
    private static final double WING_SCALE = 0.55;

    // опорные точки крыла: плечо, локоть, запястье, кончик (в сторону, вверх, назад)
    private static final Vec3[] ARM = {
            new Vec3(0.12, 0.00, 0.00), new Vec3(0.62, 0.40, 0.16),
            new Vec3(1.20, 0.74, 0.14), new Vec3(1.85, 0.66, 0.26)};

    private static Vec3 arm(double t) {
        int i = t < 1.0 / 3 ? 0 : t < 2.0 / 3 ? 1 : 2;
        return ARM[i].lerp(ARM[i + 1], t * 3 - i);
    }

    private static void wing(Vec3 origin, Frame f, int side, float age, float alpha) {
        float open = unfurl(age);
        // маховые перья: от запястья к кончику
        for (int i = 0; i < 11; i++) {
            double t = i / 10.0;
            feather(origin, f, side, age, ARM[2].lerp(ARM[3], t), Mth.lerp((float) Math.pow(t, 1.3), -78, 12),
                    1.10 + 0.35 * Math.sin(t * Math.PI * 0.8), 0.27, 0.0, 0xFFF6D6, 0xFF8014, 0.10, open, alpha);
        }
        // второстепенные: вдоль плеча и предплечья
        for (int i = 0; i < 12; i++) {
            double t = (i + 0.5) / 12;
            Vec3 root = t < 0.5 ? ARM[0].lerp(ARM[1], t * 2) : ARM[1].lerp(ARM[2], t * 2 - 1);
            feather(origin, f, side, age, root, Mth.lerp((float) t, -100, -74), Mth.lerp((float) t, 0.70F, 1.18F),
                    0.27, 0.025, 0xFFF6D6, 0xFFBE37, 0.08, open, alpha);
        }
        // кроющие перья в два ряда
        for (int layer = 0; layer < 2; layer++) {
            for (int i = 0; i < 16; i++) {
                double t = (i + 0.3 * layer) / 16;
                double len = (layer == 0 ? 0.60 : 0.34) * (0.8 + 0.3 * Math.sin(t * Math.PI));
                feather(origin, f, side, age, arm(t).add(0, 0.03 * layer, 0), Mth.lerp((float) (t * t), -104, -20),
                        len, layer == 0 ? 0.23 : 0.19, layer == 0 ? 0.055 : 0.085,
                        0xFFFDF0, layer == 0 ? 0xFFBE37 : 0xFFF6D6, 0.04, open, alpha);
            }
        }
    }

    /** Одно перо: изогнутая лента из 4 сегментов, цвет перетекает от корня к кончику. */
    private static void feather(Vec3 origin, Frame f, int side, float age, Vec3 root, double degrees,
                                double length, double width, double back, int rootColor, int tipColor,
                                double droop, float open, float alpha) {
        double rad = Math.toRadians(degrees);
        Vec3 dir = new Vec3(Math.cos(rad), Math.sin(rad), 0.10).normalize();
        Vec3 across = dir.cross(new Vec3(0, 0, 1)).normalize().scale(width / 2);
        length *= 0.3 + 0.7 * open;
        Vec3 prevA = null;
        Vec3 prevB = null;
        int prevColor = 0;
        float prevV = 0;
        for (int k = 0; k <= 4; k++) {
            double s = k / 4.0;
            Vec3 p = new Vec3(root.x * open, root.y, root.z + back)
                    .add(dir.scale(length * s)).add(0, -droop * s * s, droop * s * s);
            Vec3 a = wingPoint(origin, f, side, age, p.subtract(across));
            Vec3 b = wingPoint(origin, f, side, age, p.add(across));
            int color = mix(rootColor, tipColor, Mth.clamp((float) ((s - 0.25) / 0.75), 0.0F, 1.0F));
            float v = (float) (1.0 - s);
            if (prevA != null) {
                textured(prevA, 0, prevV, prevColor, alpha);
                textured(prevB, 1, prevV, prevColor, alpha);
                textured(b, 1, v, color, alpha);
                textured(a, 0, v, color, alpha);
            }
            prevA = a;
            prevB = b;
            prevColor = color;
            prevV = v;
        }
    }

    /** Взмах: крыло качается вверх-вниз и чуть складывается назад. */
    private static Vec3 wingPoint(Vec3 origin, Frame f, int side, float age, Vec3 p) {
        double phi = Math.sin(age * 0.09) * 0.14 * Mth.clamp((float) p.x, 0.0F, 1.5F);
        double out = p.x * Math.cos(phi) - p.y * Math.sin(phi);
        double up = p.x * Math.sin(phi) + p.y * Math.cos(phi);
        double sweep = p.z + Math.abs(p.x) * (0.16 + 0.08 * Math.cos(age * 0.09));
        return f.at(origin, side, out * WING_SCALE, up * WING_SCALE, sweep * WING_SCALE);
    }

    /** Солнечный нимб за головой: два золотых кольца и 24 луча, длинные и короткие по очереди. */
    private static void halo(Vec3 c, Frame f, float age, float alpha) {
        goldRing(c, f.right, UP, 0.50F, 0.55F, 0xFFD85A, alpha);
        goldRing(c, f.right, UP, 0.63F, 0.66F, 0xFFF0B0, alpha);
        for (int i = 0; i < 24; i++) {
            double ang = age * 0.015 + Math.PI * 2 * i / 24;
            double len = i % 2 == 0 ? 1.12 : 0.88;
            double half = i % 2 == 0 ? 0.055 : 0.045;
            Vec3 l = onCircle(c, f.right, UP, 0.65, ang - half);
            Vec3 r = onCircle(c, f.right, UP, 0.65, ang + half);
            Vec3 tip = onCircle(c, f.right, UP, len, ang);
            textured(l, 0, 1, 0xFFE27A, alpha);
            textured(r, 1, 1, 0xFFE27A, alpha);
            textured(tip, 0.5F, 0, 0xFF8A1E, alpha);
            textured(tip, 0.5F, 0, 0xFF8A1E, alpha);
        }
    }

    /** Венец на голове: обруч, 12 зубцов и самоцветы. */
    private static void diadem(Vec3 base, float age, float alpha) {
        Vec3 x = new Vec3(1, 0, 0);
        Vec3 z = new Vec3(0, 0, 1);
        double spin = age * 0.02;
        int n = 24;
        for (int k = 0; k < n; k++) {
            double a0 = spin + Math.PI * 2 * k / n;
            double a1 = spin + Math.PI * 2 * (k + 1) / n;
            band(base, a0, a1, 0.34, 0.0, 0.11, 0xF2B632, alpha);
            band(base, a0, a1, 0.352, -0.008, 0.016, 0xFFF0B0, alpha);
            band(base, a0, a1, 0.352, 0.098, 0.122, 0xFFF0B0, alpha);
        }
        for (int i = 0; i < 12; i++) {
            double ang = spin + Math.PI * 2 * (i + 0.5) / 12;
            double h = i % 2 == 0 ? 0.34 : 0.21;
            Vec3 l = onCircle(base.add(0, 0.11, 0), x, z, 0.34, ang - 0.17);
            Vec3 r = onCircle(base.add(0, 0.11, 0), x, z, 0.34, ang + 0.17);
            Vec3 tip = onCircle(base.add(0, h, 0), x, z, 0.41, ang);
            textured(l, 0, 1, 0xF2B632, alpha);
            textured(r, 1, 1, 0xF2B632, alpha);
            textured(tip, 0.5F, 0, 0xFFF4C0, alpha);
            textured(tip, 0.5F, 0, 0xFFF4C0, alpha);
            // самоцвет под зубцом и жемчужина на кончике высокого зубца
            gem(onCircle(base.add(0, 0.055, 0), x, z, 0.362, ang), ang, 0.030F,
                    i % 2 == 0 ? 0xE0241C : 0xFF8A1E, alpha);
            if (i % 2 == 0) gem(tip, ang, 0.028F, 0xFFFFFF, alpha);
        }
    }

    private static void band(Vec3 base, double a0, double a1, double r, double y0, double y1, int rgb, float alpha) {
        Vec3 x = new Vec3(1, 0, 0);
        Vec3 z = new Vec3(0, 0, 1);
        float u0 = (float) (a0 / Math.PI * 2);
        float u1 = (float) (a1 / Math.PI * 2);
        u1 -= Mth.floor(u0);
        u0 -= Mth.floor(u0);
        textured(onCircle(base.add(0, y0, 0), x, z, r, a0), u0, 1, rgb, alpha);
        textured(onCircle(base.add(0, y0, 0), x, z, r, a1), u1, 1, rgb, alpha);
        textured(onCircle(base.add(0, y1, 0), x, z, r, a1), u1, 0, rgb, alpha);
        textured(onCircle(base.add(0, y1, 0), x, z, r, a0), u0, 0, rgb, alpha);
    }

    private static void gem(Vec3 c, double ang, float size, int rgb, float alpha) {
        Vec3 side = new Vec3(-Math.sin(ang), 0, Math.cos(ang)).scale(size);
        textured(c.add(0, size * 1.3, 0), 0.3F, 0.1F, rgb, alpha);
        textured(c.add(side), 0.4F, 0.1F, rgb, alpha);
        textured(c.add(0, -size * 1.3, 0), 0.4F, 0.2F, rgb, alpha);
        textured(c.subtract(side), 0.3F, 0.2F, rgb, alpha);
    }

    private static void goldRing(Vec3 c, Vec3 u, Vec3 v, float inner, float outer, int rgb, float alpha) {
        int n = 48;
        for (int k = 0; k < n; k++) {
            double a0 = Math.PI * 2 * k / n;
            double a1 = Math.PI * 2 * (k + 1) / n;
            float t0 = (k % 8) / 8.0F;
            float t1 = t0 + 0.125F;
            textured(onCircle(c, u, v, inner, a0), t0, 1, rgb, alpha);
            textured(onCircle(c, u, v, outer, a0), t0, 0, rgb, alpha);
            textured(onCircle(c, u, v, outer, a1), t1, 0, rgb, alpha);
            textured(onCircle(c, u, v, inner, a1), t1, 1, rgb, alpha);
        }
    }

    private static Vec3 onCircle(Vec3 c, Vec3 u, Vec3 v, double r, double ang) {
        return c.add(u.scale(Math.cos(ang) * r)).add(v.scale(Math.sin(ang) * r));
    }

    private static int mix(int a, int b, float t) {
        int r = (int) Mth.lerp(t, (a >> 16) & 255, (b >> 16) & 255);
        int g = (int) Mth.lerp(t, (a >> 8) & 255, (b >> 8) & 255);
        int bl = (int) Mth.lerp(t, a & 255, b & 255);
        return (r << 16) | (g << 8) | bl;
    }

    private static void textured(Vec3 p, float u, float v, int rgb, float alpha) {
        vc.addVertex(mat, (float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z))
                .setColor((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, Mth.clamp((int) (alpha * 255), 0, 255))
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(entry, 0.0F, 1.0F, 0.0F);
    }

    /** Мягкое круглое сияние: яркий центр, прозрачный край. */
    private static void glow(Vec3 c, Vec3 u, Vec3 v, float r, int rgb, float alpha) {
        int n = 32;
        for (int k = 0; k < n; k++) {
            Vec3 a = onCircle(c, u, v, r, Math.PI * 2 * k / n);
            Vec3 b = onCircle(c, u, v, r, Math.PI * 2 * (k + 1) / n);
            vertex(c, rgb, alpha); vertex(a, rgb, 0); vertex(b, rgb, 0); vertex(c, rgb, alpha);
            vertex(c, rgb, alpha); vertex(b, rgb, 0); vertex(a, rgb, 0); vertex(c, rgb, alpha);
        }
    }

    // ------------------------------------------------------------------ фигуры

    private static void vertex(Vec3 p, int rgb, float alpha) {
        vc.addVertex(mat, (float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z))
                .setColor((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, Mth.clamp((int) (alpha * 255), 0, 255));
    }

    /** Четырёхугольник, видимый с обеих сторон. */
    private static void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int rgb, float alpha) {
        vertex(a, rgb, alpha); vertex(b, rgb, alpha); vertex(c, rgb, alpha); vertex(d, rgb, alpha);
        vertex(d, rgb, alpha); vertex(c, rgb, alpha); vertex(b, rgb, alpha); vertex(a, rgb, alpha);
    }

    private static Vec3 onSphere(Vec3 c, float r, double theta, double phi) {
        return c.add(r * Math.sin(theta) * Math.cos(phi), r * Math.cos(theta), r * Math.sin(theta) * Math.sin(phi));
    }

    private static void sphere(Vec3 c, float r, int rgb, float alpha) {
        int lat = 12;
        int lon = 24;
        for (int i = 0; i < lat; i++) {
            double t0 = Math.PI * i / lat;
            double t1 = Math.PI * (i + 1) / lat;
            for (int j = 0; j < lon; j++) {
                double p0 = Math.PI * 2 * j / lon;
                double p1 = Math.PI * 2 * (j + 1) / lon;
                quad(onSphere(c, r, t0, p0), onSphere(c, r, t0, p1), onSphere(c, r, t1, p1), onSphere(c, r, t1, p0),
                        rgb, alpha);
            }
        }
    }

    private static void ring(Vec3 c, Vec3 u, Vec3 v, float inner, float outer, int rgb, float alpha) {
        int n = 48;
        inner = Math.max(0.0F, inner);
        for (int k = 0; k < n; k++) {
            double a0 = Math.PI * 2 * k / n;
            double a1 = Math.PI * 2 * (k + 1) / n;
            Vec3 d0 = u.scale(Math.cos(a0)).add(v.scale(Math.sin(a0)));
            Vec3 d1 = u.scale(Math.cos(a1)).add(v.scale(Math.sin(a1)));
            quad(c.add(d0.scale(inner)), c.add(d0.scale(outer)), c.add(d1.scale(outer)), c.add(d1.scale(inner)),
                    rgb, alpha);
        }
    }

    private static void tube(Vec3 a, Vec3 b, float r, int rgb, float alpha) {
        Vec3 dir = b.subtract(a);
        if (dir.lengthSqr() < 1.0E-4 || r <= 0.0F) return;
        dir = dir.normalize();
        Vec3 u = dir.cross(Math.abs(dir.y) < 0.9 ? UP : new Vec3(1, 0, 0)).normalize();
        Vec3 v = dir.cross(u);
        int n = 10;
        for (int k = 0; k < n; k++) {
            double a0 = Math.PI * 2 * k / n;
            double a1 = Math.PI * 2 * (k + 1) / n;
            Vec3 o0 = u.scale(Math.cos(a0) * r).add(v.scale(Math.sin(a0) * r));
            Vec3 o1 = u.scale(Math.cos(a1) * r).add(v.scale(Math.sin(a1) * r));
            quad(a.add(o0), a.add(o1), b.add(o1), b.add(o0), rgb, alpha);
        }
    }

    /** Острый луч: широкий у основания, сходится в точку; две перпендикулярные плоскости. */
    private static void spike(Vec3 base, Vec3 tip, float width, int rgb, float alpha) {
        Vec3 dir = tip.subtract(base);
        if (dir.lengthSqr() < 1.0E-4) return;
        dir = dir.normalize();
        Vec3 u = dir.cross(Math.abs(dir.y) < 0.9 ? UP : new Vec3(1, 0, 0)).normalize().scale(width);
        Vec3 v = dir.cross(u);
        quad(base.add(u), tip, tip, base.subtract(u), rgb, alpha);
        quad(base.add(v), tip, tip, base.subtract(v), rgb, alpha);
    }

    /**
     * Неровная вспышка из отдельных раскалённых осколков.
     * Намеренно не строится как гладкая сфера: длина, высота и ширина лучей различаются.
     */
    private static void shardBurst(Vec3 c, float radius, float age, float alpha, int count) {
        if (radius <= 0.02F || alpha <= 0.01F) return;
        for (int i = 0; i < count; i++) {
            double seed = i * 2.399963229728653;
            double angle = seed + age * 0.018F;
            double vertical = ((i * 37) % 11 - 5) / 10.0;
            double irregular = 0.62 + ((i * 17) % 13) / 22.0;
            Vec3 dir = new Vec3(Math.cos(angle), vertical, Math.sin(angle)).normalize();
            double start = radius * (0.12 + ((i * 7) % 5) * 0.035);
            double end = radius * irregular;
            Vec3 a = c.add(dir.scale(start));
            Vec3 b = c.add(dir.scale(end)).add(0, ((i % 3) - 1) * radius * 0.10, 0);
            int color = i % 7 == 0 ? 0xFFFFFF : (i % 2 == 0 ? GOLD : ORANGE);
            float width = 0.035F + (i % 4) * 0.018F;
            spike(a, b, width, color, alpha * (0.52F + (i % 5) * 0.09F));
            if (i % 4 == 0) {
                Vec3 fork = a.lerp(b, 0.55).add(-dir.z * radius * 0.08, radius * 0.04, dir.x * radius * 0.08);
                spike(fork, b.add(-dir.z * radius * 0.16, radius * 0.06, dir.x * radius * 0.16),
                        width * 0.48F, LIGHT, alpha * 0.5F);
            }
        }
    }

    private static void rays(Vec3 c, int count, float from, float to, float spin, int rgb, float alpha) {
        for (int i = 0; i < count; i++) {
            double y = 1.0 - 2.0 * (i + 0.5) / count;            // равномерно по сфере
            double s = Math.sqrt(1.0 - y * y);
            double phi = i * 2.399963 + spin;
            Vec3 d = new Vec3(Math.cos(phi) * s, y, Math.sin(phi) * s);
            spike(c.add(d.scale(from)), c.add(d.scale(to)), Math.max(0.05F, from * 0.12F), rgb, alpha);
        }
    }
}
