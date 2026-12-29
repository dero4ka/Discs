package net.throwndiscs.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.throwndiscs.ThrownDiscs;
import net.throwndiscs.item.KingStaffItem;
import net.throwndiscs.network.CataclysmPayload;
import net.throwndiscs.network.StaffAbilityPayload;
import net.throwndiscs.staff.ClientCataclysmState;
import net.throwndiscs.staff.StaffCataclysm;
import org.joml.Matrix4f;

/** Клавиши и анимация "Раскола небес": чёрные жгуты, белые молнии, шар, столб света, разлом в небе. */
@EventBusSubscriber(modid = ThrownDiscs.MODID, value = Dist.CLIENT)
public class CataclysmClient {
    /** До обработки клавиш игрой: забираем нажатие средней кнопки, чтобы не сработал "выбор блока". */
    @SubscribeEvent
    public static void beforeTick(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            ClientCataclysmState.ACTIVE.clear();
            ClientCataclysmState.SKIES.clear();
            return;
        }
        long now = mc.level.getGameTime();
        ClientCataclysmState.ACTIVE.values().removeIf(c -> now - c.start() > StaffCataclysm.END);
        ClientCataclysmState.SKIES.removeIf(k -> k.level() != mc.level
                || now - k.start() > StaffCataclysm.END + ClientCataclysmState.SKY_AFTER);
        if (mc.screen != null || !(mc.player.getMainHandItem().getItem() instanceof KingStaffItem)) return;
        var block = KingStaffItem.getBlock(mc.player.getMainHandItem());
        boolean shift = mc.options.keyShift.isDown();
        if (!shift && !KingStaffItem.isCommandBlock(block)) return; // обычный выбор блока не трогаем
        boolean pressed = false;
        while (mc.options.keyPickItem.consumeClick()) pressed = true;
        if (!pressed) return;
        if (!shift) {
            PacketDistributor.sendToServer(new StaffAbilityPayload(0));
        } else if (StaffCataclysm.radius(block) > 0) {
            PacketDistributor.sendToServer(
                    new CataclysmPayload(mc.player.getId(), 0, true, 0, BlockPos.ZERO));
        } else {
            mc.player.displayClientMessage(net.minecraft.network.chat.Component
                    .translatable("message.throwndiscs.staff.cataclysm_need_block"), true);
        }
    }

    private static float age(ClientCataclysmState.Cast c, float pt) {
        return Minecraft.getInstance().level.getGameTime() - c.start() + pt;
    }

    /** Белая вспышка на взрыве и в финале (только у самого короля). */
    @SubscribeEvent
    public static void flash(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        ClientCataclysmState.Cast c = ClientCataclysmState.ACTIVE.get(mc.player.getId());
        if (c == null) return;
        float t = age(c, event.getPartialTick().getGameTimeDeltaPartialTick(false));
        float a = Math.max(pulse(t, StaffCataclysm.BURST), pulse(t, StaffCataclysm.FINALE));
        if (a > 0.02F) {
            event.getGuiGraphics().fill(0, 0, event.getGuiGraphics().guiWidth(), event.getGuiGraphics().guiHeight(),
                    ((int) (a * 190) << 24) | 0xFFFFFF);
        }
    }

    private static float pulse(float t, int at) {
        return t < at ? 0 : Math.max(0, 1 - (t - at) / 12F);
    }

    /** Тряска камеры для всех, кто рядом. */
    @SubscribeEvent
    public static void shake(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        float pt = (float) event.getPartialTick();
        float power = 0;
        for (Map.Entry<Integer, ClientCataclysmState.Cast> e : ClientCataclysmState.ACTIVE.entrySet()) {
            var caster = mc.level.getEntity(e.getKey());
            if (caster == null || caster.distanceTo(mc.player) > 128) continue;
            float t = age(e.getValue(), pt);
            float p = t < StaffCataclysm.BURST ? 0.3F * t / StaffCataclysm.BURST
                    : t < StaffCataclysm.PILLAR ? 1.5F : t < StaffCataclysm.FINALE ? 0.6F
                    : 1.5F * Math.max(0, 1 - (t - StaffCataclysm.FINALE) / 25F);
            power = Math.max(power, p);
        }
        if (power <= 0) return;
        float time = mc.level.getGameTime() + pt;
        event.setRoll(event.getRoll() + Mth.sin(time * 2.3F) * power);
        event.setPitch(event.getPitch() + Mth.sin(time * 3.1F) * power * 0.6F);
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || (ClientCataclysmState.ACTIVE.isEmpty() && ClientCataclysmState.SKIES.isEmpty())) return;
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = event.getCamera().getPosition();
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f m = ps.last().pose();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        // сначала обычная прозрачность (тёмный фон, облака, чёрное), потом белое свечение (сложение)
        for (int solid = 1; solid >= 0; solid--) {
            RenderType type = solid == 1 ? RenderType.debugQuads() : RenderType.lightning();
            VertexConsumer vc = buffers.getBuffer(type);
            Painter paint = new Painter(vc, m, cam);
            for (ClientCataclysmState.Sky k : ClientCataclysmState.SKIES) {
                float t = mc.level.getGameTime() - k.start() + pt;
                if (t >= StaffCataclysm.PILLAR) paint.sky(k, t, solid == 1);
            }
            for (Map.Entry<Integer, ClientCataclysmState.Cast> e : ClientCataclysmState.ACTIVE.entrySet()) {
                if (!(mc.level.getEntity(e.getKey()) instanceof Player p)) continue;
                float t = age(e.getValue(), pt);
                Vec3 feet = p.getPosition(pt);
                if (solid == 1) {
                    paint.black(feet, e.getValue().yaw(), t);
                    CataclysmDetails.black(paint, feet, t);
                } else {
                    paint.white(feet, e.getValue().yaw(), t);
                    CataclysmDetails.white(paint, feet, e.getValue().yaw(), t);
                }
            }
            buffers.endBatch(type);
        }
        ps.popPose();
    }

    record Painter(VertexConsumer vc, Matrix4f m, Vec3 cam) {
        /** Жгуты из земли и чёрное ядро столба с осколками. */
        void black(Vec3 feet, float yaw, float t) {
            Vec3 orb = feet.add(0, 2.9, 0);
            Random r = new Random(1000 + (long) (t / 3));
            if (t < StaffCataclysm.PILLAR) {
                float grow = Math.min(1, t / StaffCataclysm.BURST);
                for (int i = 0; i < 9; i++) {
                    double a = i * Math.PI * 2 / 9 + r.nextDouble() * 0.4;
                    Vec3 from = feet.add(Math.cos(a) * 7 * grow, 0.05, Math.sin(a) * 7 * grow);
                    bolt(from, orb.add(0, 3 * grow, 0), 1.6, 0.09F, r, 0, 235);
                }
            } else if (t < StaffCataclysm.END - 10) {
                Vec3 dir = StaffCataclysm.beamDir(yaw, t);
                bolt(orb, orb.add(dir.scale(StaffCataclysm.BEAM_LENGTH)), 0.5, 0.22F, r, 0, 230);
                for (int i = 0; i < 24; i++) { // осколки, летящие вверх вдоль луча
                    double s = (i * 2.1 + t * 0.9) % StaffCataclysm.BEAM_LENGTH;
                    Vec3 at = orb.add(dir.scale(s)).add(r.nextDouble() * 3 - 1.5, r.nextDouble(), r.nextDouble() * 3 - 1.5);
                    prism(at, at.add(0, 0.35, 0), 0.14F, 0, 210);
                }
            }
        }

        void white(Vec3 feet, float yaw, float t) {
            Vec3 orb = feet.add(0, 2.9, 0);
            Random r = new Random((long) (t / 2));
            float fade = Mth.clamp((StaffCataclysm.END - t) / 15F, 0, 1);

            // молнии по земле
            if (t < StaffCataclysm.PILLAR + 8) {
                float reach = t < StaffCataclysm.BURST ? 2 + 4 * t / StaffCataclysm.BURST : 14;
                for (int i = 0; i < 11; i++) {
                    double a = i * Math.PI * 2 / 11 + r.nextDouble() * 0.5;
                    Vec3 end = feet.add(Math.cos(a) * reach, 0.1, Math.sin(a) * reach);
                    bolt(feet.add(0, 1.2, 0), end, 0.9, 0.05F, r, 255, 230);
                }
            }

            // шар на конце посоха и горизонтальный блик
            float size = (t < StaffCataclysm.BURST ? 0.1F + 0.5F * t / StaffCataclysm.BURST : 0.9F) * fade;
            if (size > 0.01F) {
                ball(orb, size * 0.5F, 255);
                ball(orb, size, 110);
                ball(orb, size * 1.8F, 40);
                Vec3 side = cam.subtract(orb).cross(new Vec3(0, 1, 0)).normalize().scale(size * 9);
                prism(orb.subtract(side), orb.add(side), size * 0.07F, 255, 150);
            }

            // столб света
            if (t >= StaffCataclysm.BURST) {
                Vec3 end = orb.add(StaffCataclysm.beamDir(yaw, t)
                        .scale(StaffCataclysm.BEAM_LENGTH * Math.min(1, (t - StaffCataclysm.BURST) / 10F)));
                float w = fade * (1 + 0.15F * Mth.sin(t * 1.7F));
                if (w > 0.01F) {
                    prism(orb, end, 0.25F * w, 255, 200);
                    prism(orb, end, 0.7F * w, 255, 80);
                    prism(orb, end, 1.6F * w, 255, 30);
                }
            }

            // ударные волны: взрыв и финал
            wave(feet.add(0, 0.3, 0), t - StaffCataclysm.BURST, t);
            wave(orb, t - StaffCataclysm.FINALE, t);
        }

        /** Небо: тёмный багровый фон, слои облаков, разломы, молнии, искры и летящие обломки. */
        void sky(ClientCataclysmState.Sky k, float t, boolean solid) {
            float open = Mth.clamp((t - StaffCataclysm.PILLAR) / (StaffCataclysm.FINALE - StaffCataclysm.PILLAR), 0, 1);
            float fade = Mth.clamp((StaffCataclysm.END + ClientCataclysmState.SKY_AFTER - t) / 60F, 0, 1);
            double radius = 8 + (k.radius() - 8) * open;
            Vec3 c = Vec3.atBottomCenterOf(k.anchor()).add(0, 34, 0);
            Random r = new Random(k.start());
            if (solid) { // порядок сверху вниз: так правильно видно с земли
                disc(c.add(0, 14, 0), radius * 1.35, 70, 14, 10, (int) (215 * fade));
                disc(c.add(0, 11, 0), radius * 0.95, 190, 70, 30, (int) (150 * fade));
            }
            // облачная полоса из множества мягких клубов
            int puffs = 90 + k.radius() * 2;
            for (int i = 0; i < puffs; i++) {
                double a = r.nextDouble() * Math.PI * 2;
                double d = Math.sqrt(r.nextDouble()) * k.radius();
                double size = 4 + r.nextDouble() * k.radius() * 0.13;
                double lift = 7 - 7.0 * i / puffs + Math.sin(t * 0.04 + i) * 0.7;
                if (d > radius) continue;
                Vec3 at = c.add(Math.cos(a) * d + Math.sin(t * 0.015 + i) * 1.5, lift, Math.sin(a) * d);
                if (solid) disc(at, size, 255, 236, 220, (int) (170 * fade));
                else if (i % 3 == 0) disc(at.add(0, -0.3, 0), size * 1.5, 255, 190, 140, (int) (55 * fade));
            }
            // чёрные трещины и белые молнии от центра к краям
            Random jag = new Random(k.start() + (long) (t / (solid ? 20 : 3)));
            int rays = solid ? 9 : 14;
            for (int i = 0; i < rays; i++) {
                double a = i * Math.PI * 2 / rays + jag.nextDouble() * 0.5;
                Vec3 end = c.add(Math.cos(a) * radius * 1.2, -2 + jag.nextDouble() * 4, Math.sin(a) * radius * 1.2);
                bolt(c, end, radius * 0.18, solid ? 0.35F : 0.18F, jag, solid ? 0 : 255, (int) ((solid ? 220 : 230) * fade));
            }
            // обломки и искры
            int bits = solid ? 120 : 350;
            Random dust = new Random(k.start() + 7);
            for (int i = 0; i < bits; i++) {
                double a = dust.nextDouble() * Math.PI * 2;
                double d = Math.sqrt(dust.nextDouble()) * radius * 1.15;
                double h = (dust.nextDouble() * 30 + t * (solid ? 0.08 : -0.12)) % 30;
                if (h < 0) h += 30;
                Vec3 at = c.add(Math.cos(a) * d, h - 22, Math.sin(a) * d);
                if (solid) prism(at, at.add(0, 0.7, 0), 0.35F, 45, (int) (230 * fade));
                else prism(at, at.add(0, 0.3, 0), 0.07F, 255, (int) (220 * fade));
            }
            if (!solid) {
                disc(c.add(0, -1, 0), radius * 0.45, 255, 245, 235, (int) (190 * fade));
                ring(c, radius * 0.93, radius, t, (int) (140 * fade));
                ring(c.add(0, 2, 0), radius * 1.05, radius * 1.18, -t, (int) (80 * fade));
                wave(c, t - StaffCataclysm.FINALE, t);
            }
        }

        /** Мягкий диск: плотный в центре, прозрачный по краю. */
        void disc(Vec3 c, double radius, int red, int green, int blue, int alpha) {
            int n = 14;
            for (int i = 0; i < n; i++) {
                double a = i * Math.PI * 2 / n, b = (i + 1) * Math.PI * 2 / n;
                Vec3 p = c.add(Math.cos(a) * radius, 0, Math.sin(a) * radius);
                Vec3 q = c.add(Math.cos(b) * radius, 0, Math.sin(b) * radius);
                vertex(c, red, green, blue, alpha);
                vertex(p, red, green, blue, 0);
                vertex(q, red, green, blue, 0);
                vertex(c, red, green, blue, alpha);
                vertex(c, red, green, blue, alpha); // обратная сторона
                vertex(q, red, green, blue, 0);
                vertex(p, red, green, blue, 0);
                vertex(c, red, green, blue, alpha);
            }
        }

        void vertex(Vec3 p, int red, int green, int blue, int alpha) {
            vc.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(red, green, blue, alpha);
        }

        void wave(Vec3 at, float dt, float t) {
            if (dt < 0 || dt > 20) return;
            double r = 1 + dt * 1.2;
            ring(at, r - 1.2, r, t * 0.2F, (int) (200 * (1 - dt / 20)));
        }

        /** Плоское рваное кольцо. */
        void ring(Vec3 c, double inner, double outer, float time, int alpha) {
            int n = 64;
            for (int i = 0; i < n; i++) {
                double a = i * Math.PI * 2 / n, b = (i + 1) * Math.PI * 2 / n;
                quad(point(c, inner, a, time), point(c, outer, a, time),
                        point(c, outer, b, time), point(c, inner, b, time), 255, alpha);
            }
        }

        static Vec3 point(Vec3 c, double r, double a, float time) {
            double k = 1 + 0.12 * Math.sin(a * 7 + time * 0.3) + 0.08 * Math.sin(a * 13 - time * 0.5);
            return c.add(Math.cos(a) * r * k, 0, Math.sin(a) * r * k);
        }

        void bolt(Vec3 a, Vec3 b, double jitter, float width, Random r, int shade, int alpha) {
            Vec3 prev = a;
            for (int i = 1; i <= 8; i++) {
                Vec3 next = a.lerp(b, i / 8.0);
                if (i < 8) next = next.add((r.nextDouble() - 0.5) * jitter, (r.nextDouble() - 0.5) * jitter * 0.6,
                        (r.nextDouble() - 0.5) * jitter);
                prism(prev, next, width, shade, alpha);
                prev = next;
            }
        }

        /** Октаэдр вместо сферы. */
        void ball(Vec3 c, float r, int alpha) {
            Vec3[] side = {c.add(r, 0, 0), c.add(0, 0, r), c.add(-r, 0, 0), c.add(0, 0, -r)};
            for (int i = 0; i < 4; i++) {
                Vec3 p = side[i], q = side[(i + 1) % 4];
                quad(c.add(0, r, 0), p, q, c.add(0, r, 0), 255, alpha);
                quad(c.add(0, -r, 0), q, p, c.add(0, -r, 0), 255, alpha);
            }
        }

        void prism(Vec3 a, Vec3 b, float r, int shade, int alpha) {
            Vec3 dir = b.subtract(a).normalize();
            Vec3 u = dir.cross(Math.abs(dir.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize().scale(r);
            Vec3 v = dir.cross(u).normalize().scale(r);
            Vec3[] o = {u, v, u.scale(-1), v.scale(-1)};
            for (int i = 0; i < 4; i++) {
                Vec3 p = o[i], q = o[(i + 1) % 4];
                quad(a.add(p), a.add(q), b.add(q), b.add(p), shade, alpha);
            }
        }

        /** Грань с двух сторон. */
        void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int shade, int alpha) {
            for (Vec3 p : new Vec3[] {a, b, c, d, d, c, b, a}) {
                vc.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(shade, shade, shade, alpha);
            }
        }
    }
}
