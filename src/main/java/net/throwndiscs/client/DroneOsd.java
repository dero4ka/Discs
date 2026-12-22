package net.throwndiscs.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.throwndiscs.ThrownDiscs;
import net.throwndiscs.entity.DroneEntity;

/**
 * Экран FPV-дрона: аналоговая картинка (строки развёртки, снег, виньетка, помехи при слабом сигнале)
 * и телеметрия в стиле Betaflight/INAV OSD: курс сверху, шкалы скорости и высоты по бокам, прицел,
 * батарея слева внизу, режим и дистанция внизу по центру, вертикальная скорость и таймер справа внизу.
 */
public class DroneOsd {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "drone_osd");
    private static final int WHITE = 0xFFFFFFFF;
    private static final int BLACK = 0xFF000000;
    private static final float TEXT = 1.5F;

    public static void render(GuiGraphics g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (!DroneFpv.active || mc.level == null || mc.player == null) return;
        if (!(mc.getCameraEntity() instanceof DroneEntity drone)) return;

        float pt = dt.getGameTimeDeltaPartialTick(false);
        int w = g.guiWidth();
        int h = g.guiHeight();
        ThreadLocalRandom rnd = ThreadLocalRandom.current();

        // ---- телеметрия
        Vec3 vel = drone.getDeltaMovement();
        double distance = drone.distanceTo(mc.player);
        double ratio = Mth.clamp(distance / DroneEntity.MAX_RANGE, 0.0, 1.5);
        double kmh = vel.length() * 20.0 * 3.6;
        double speedFrac = Mth.clamp(vel.length() / drone.getDroneType().maxSpeed, 0.0, 1.0);
        float battery = Mth.clamp(DroneFpv.ticksLeft / (float) DroneFpv.ticksTotal, 0.0F, 1.0F);
        double cell = 3.3 + 0.9 * battery;
        int signal = ratio < 0.45 ? 4 : ratio < 0.65 ? 3 : ratio < 0.8 ? 2 : ratio < 0.92 ? 1 : 0;
        boolean blink = (mc.level.getGameTime() / 5) % 2 == 0;
        float yaw = Mth.rotLerp(pt, mc.player.yRotO, mc.player.getYRot());
        double heading = Mth.positiveModulo(yaw + 180.0, 360.0);

        // помехи растут с расстоянием и при почти севшей батарее
        float noise = (float) Mth.clamp((ratio - 0.45) * 1.8, 0.0, 1.0);
        if (DroneFpv.ticksLeft < 200 && blink) noise = Math.max(noise, 0.35F);
        analogLook(g, w, h, noise, mc.level.getGameTime(), rnd);

        // ---- OSD в "дизайн-пространстве" высотой 300
        float k = h / 300.0F;
        int W = Math.round(w / k);
        int H = 300;
        int cx = W / 2;
        int cy = H / 2;
        int mx = 14;
        Font font = mc.font;
        PoseStack ps = g.pose();
        ps.pushPose();
        ps.scale(k, k, 1.0F);

        // сверху слева: пройденный путь и напряжение ячейки
        String flown = DroneFpv.flown < 1000.0 ? ((int) DroneFpv.flown) + " M"
                : String.format(Locale.ROOT, "%.1f KM", DroneFpv.flown / 1000.0);
        text(g, font, flown, mx, 12, TEXT);
        text(g, font, String.format(Locale.ROOT, "%.1fV", cell), mx, 30, TEXT);
        text(g, font, Component.translatable(drone.getDroneType().nameKey()).getString().toUpperCase(Locale.ROOT), mx, 48, 1.0F);
        if (drone.getDroneType().isPlane()) {
            double span = drone.getDroneType().maxSpeed - drone.getDroneType().minSpeed;
            int thr = (int) Math.round(Mth.clamp((vel.length() - drone.getDroneType().minSpeed) / span, 0.0, 1.0) * 100.0);
            text(g, font, "THR " + thr + "%", mx, 60, 1.0F);
        }

        // сверху по центру: компас
        float ppd = 4.5F;
        int half = Math.max(12, Math.min(50, (int) ((W / 2.0F - 170.0F) / ppd)));
        int tapeY = 34;
        triDown(g, cx, 6, 5);
        for (int deg = (int) Math.floor(heading - half); deg <= (int) Math.ceil(heading + half); deg++) {
            if (deg % 5 != 0) continue;
            int x = cx + Math.round((float) ((deg - heading) * ppd));
            int len = deg % 15 == 0 ? 7 : 4;
            vline(g, x, tapeY - len, tapeY);
            int d = Math.floorMod(deg, 360);
            String label = d == 0 ? "N" : d == 90 ? "E" : d == 180 ? "S" : d == 270 ? "W" : null;
            if (label != null) textC(g, font, label, x, tapeY - 20, TEXT);
        }
        textC(g, font, String.format(Locale.ROOT, "%03d", (int) heading % 360), cx, tapeY + 6, TEXT);

        // сверху справа: спутник, уровень сигнала, тангаж и крен
        int sx = W - mx - 58;
        satellite(g, sx, 10);
        for (int i = 0; i < 4; i++) {
            int bh = 4 + i * 3;
            int bx = sx + 24 + i * 6;
            g.fill(bx - 1, 24 - bh - 1, bx + 5, 25, BLACK);
            g.fill(bx, 24 - bh, bx + 4, 24, i < signal ? WHITE : 0x66FFFFFF);
        }
        int pitchDeg = Math.round(-drone.leanPitch);
        int rollDeg = Math.round(drone.leanRoll);
        textR(g, font, String.format(Locale.ROOT, "%+d P", pitchDeg), W - mx, 34, TEXT);
        textR(g, font, String.format(Locale.ROOT, "%+d R", rollDeg), W - mx, 52, TEXT);

        // шкала скорости слева
        int lx = Math.round(W * 0.21F);
        vline(g, lx, cy - 72, cy + 72);
        for (int v = (int) (Math.floor(kmh / 5.0) * 5) - 35; v <= kmh + 35; v += 5) {
            if (v < 0) continue;
            int y = cy - Math.round((float) ((v - kmh) * 2.0));
            if (Math.abs(y - cy) > 72) continue;
            hline(g, lx, lx + (v % 10 == 0 ? 9 : 5), y);
        }
        textR(g, font, String.format(Locale.ROOT, "%03d", (int) kmh), lx - 20, cy - 6, TEXT);
        triRight(g, lx - 15, cy, 5);
        textR(g, font, "KM/H", lx - 20, cy + 12, 0.9F);

        // шкала высоты справа
        int rx = Math.round(W * 0.79F);
        double alt = drone.getY();
        vline(g, rx, cy - 72, cy + 72);
        for (int v = (int) (Math.floor(alt / 2.0) * 2) - 20; v <= alt + 20; v += 2) {
            int y = cy - Math.round((float) ((v - alt) * 3.5));
            if (Math.abs(y - cy) > 72) continue;
            hline(g, rx - (v % 10 == 0 ? 9 : 5), rx, y);
        }
        triLeft(g, rx + 15, cy, 5);
        text(g, font, String.format(Locale.ROOT, "%04d", Math.max(0, (int) alt)), rx + 20, cy - 6, TEXT);
        text(g, font, "M", rx + 20, cy + 12, 0.9F);

        // прицел: кольцо и вертикальная риска над ним
        ring(g, cx, cy, 6);
        g.fill(cx - 2, cy - 52, cx + 3, cy - 26, BLACK);
        g.fill(cx - 1, cy - 51, cx + 2, cy - 27, WHITE);

        // снизу слева: батарея, ток, израсходованная ёмкость
        int by = H - 58;
        batteryIcon(g, mx, by + 1, battery);
        text(g, font, String.format(Locale.ROOT, "%.1fV", cell * 3.0), mx + 22, by, TEXT);
        double amps = 7.0 + speedFrac * 28.0 + rnd.nextDouble() * 0.9;
        text(g, font, String.format(Locale.ROOT, "%.1fA", amps), mx + 22, by + 18, TEXT);
        text(g, font, ((int) ((1.0F - battery) * 1500.0F)) + "MAH", mx + 22, by + 36, TEXT);

        // снизу по центру: режим и расстояние до пилота
        String mode = drone.getDroneType().isPlane() ? "CRUISE" : "ANGLE";
        textC(g, font, ratio > 0.92 ? "FAILSAFE" : mode, cx, H - 40, TEXT);
        textC(g, font, ((int) distance) + "M", cx, H - 22, TEXT);

        // снизу справа: вертикальная скорость, таймер
        textR(g, font, String.format(Locale.ROOT, "%+d M/S", Math.round(vel.y * 20.0)), W - mx, H - 40, TEXT);
        int secs = DroneFpv.ticksLeft / 20;
        textR(g, font, String.format(Locale.ROOT, "%d:%02d", secs / 60, secs % 60), W - mx, H - 22, TEXT);

        // предупреждения
        if (blink) {
            if (ratio > 0.8) textC(g, font, "WEAK SIGNAL", cx, cy + 52, TEXT);
            if (DroneFpv.ticksLeft < 200) textC(g, font, "LOW BATTERY", cx, cy + 70, TEXT);
        }
        // подсказка клавиш первые 10 секунд
        if (DroneFpv.ticksSinceStart < 200) {
            String hint = Component.translatable(drone.getDroneType().isPlane() ? "hud.throwndiscs.drone.hint_plane" : "hud.throwndiscs.drone.hint",
                    DroneFpv.EXIT_KEY.getTranslatedKeyMessage().getString()).getString();
            textC(g, font, hint, cx, H - 78, 1.0F);
        }
        ps.popPose();
    }

    // ------------------------------------------------------------------ аналоговая картинка

    private static void analogLook(GuiGraphics g, int w, int h, float noise, long time, ThreadLocalRandom rnd) {
        // строки развёртки
        for (int y = 0; y < h; y += 2) {
            g.fill(0, y, w, y + 1, 0x1E000000);
        }
        // медленная светлая полоса "трекинга"
        int band = Math.max(8, h / 16);
        int by = (int) ((time * 3) % (h + band)) - band;
        g.fillGradient(0, by, w, by + band, 0x00FFFFFF, 0x12FFFFFF);
        // виньетка
        g.fillGradient(0, 0, w, h / 6, 0xA0000000, 0x00000000);
        g.fillGradient(0, h - h / 6, w, h, 0x00000000, 0xA0000000);
        int vw = Math.max(8, w / 12);
        for (int i = 0; i < vw; i++) {
            float f = 1.0F - i / (float) vw;
            int a = (int) (0x8C * f * f);
            g.fill(i, 0, i + 1, h, a << 24);
            g.fill(w - i - 1, 0, w - i, h, a << 24);
        }
        // снег
        int flakes = 60 + (int) (700 * noise);
        for (int i = 0; i < flakes; i++) {
            int x = rnd.nextInt(w);
            int y = rnd.nextInt(h);
            int a = 0x10 + rnd.nextInt(0x40);
            g.fill(x, y, x + 1, y + 1, (a << 24) | 0xFFFFFF);
        }
        // горизонтальные помехи
        int streaks = (rnd.nextFloat() < 0.15F + noise * 0.7F) ? 1 + (int) (noise * 5) : 0;
        for (int i = 0; i < streaks; i++) {
            int y = rnd.nextInt(h);
            int x = rnd.nextInt(w);
            int len = 20 + rnd.nextInt(Math.max(21, w / 3));
            g.fill(x, y, Math.min(w, x + len), y + 1 + rnd.nextInt(2), 0x55FFFFFF);
        }
        // вспышка статики при очень слабом сигнале
        if (noise > 0.7F && rnd.nextFloat() < (noise - 0.7F)) {
            g.fill(0, 0, w, h, 0x22FFFFFF);
        }
    }

    // ------------------------------------------------------------------ примитивы

    private static void text(GuiGraphics g, Font f, String s, int x, int y, float scale) {
        PoseStack ps = g.pose();
        ps.pushPose();
        ps.translate(x, y, 0.0F);
        ps.scale(scale, scale, 1.0F);
        g.drawString(f, s, 1, 0, BLACK, false);
        g.drawString(f, s, -1, 0, BLACK, false);
        g.drawString(f, s, 0, 1, BLACK, false);
        g.drawString(f, s, 0, -1, BLACK, false);
        g.drawString(f, s, 0, 0, WHITE, false);
        ps.popPose();
    }

    private static void textR(GuiGraphics g, Font f, String s, int right, int y, float scale) {
        text(g, f, s, right - Math.round(f.width(s) * scale), y, scale);
    }

    private static void textC(GuiGraphics g, Font f, String s, int cx, int y, float scale) {
        text(g, f, s, cx - Math.round(f.width(s) * scale / 2.0F), y, scale);
    }

    private static void vline(GuiGraphics g, int x, int y0, int y1) {
        g.fill(x - 1, y0 - 1, x + 2, y1 + 1, BLACK);
        g.fill(x, y0, x + 1, y1, WHITE);
    }

    private static void hline(GuiGraphics g, int x0, int x1, int y) {
        g.fill(x0 - 1, y - 1, x1 + 1, y + 2, BLACK);
        g.fill(x0, y, x1, y + 1, WHITE);
    }

    private static void triRight(GuiGraphics g, int x, int y, int s) {
        for (int i = 0; i <= s; i++) {
            g.fill(x + i - 1, y - (s - i) - 1, x + i + 2, y + (s - i) + 2, BLACK);
        }
        for (int i = 0; i <= s; i++) {
            g.fill(x + i, y - (s - i), x + i + 1, y + (s - i) + 1, WHITE);
        }
    }

    private static void triLeft(GuiGraphics g, int x, int y, int s) {
        for (int i = 0; i <= s; i++) {
            g.fill(x - i - 2, y - (s - i) - 1, x - i + 1, y + (s - i) + 2, BLACK);
        }
        for (int i = 0; i <= s; i++) {
            g.fill(x - i - 1, y - (s - i), x - i, y + (s - i) + 1, WHITE);
        }
    }

    private static void triDown(GuiGraphics g, int cx, int y, int s) {
        for (int i = 0; i <= s; i++) {
            g.fill(cx - (s - i) - 1, y + i - 1, cx + (s - i) + 2, y + i + 2, BLACK);
        }
        for (int i = 0; i <= s; i++) {
            g.fill(cx - (s - i), y + i, cx + (s - i) + 1, y + i + 1, WHITE);
        }
    }

    private static void ring(GuiGraphics g, int cx, int cy, int r) {
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < 32; i++) {
                double a = i * Math.PI / 16.0;
                int x = cx + (int) Math.round(Math.cos(a) * r);
                int y = cy + (int) Math.round(Math.sin(a) * r);
                if (pass == 0) g.fill(x - 1, y - 1, x + 2, y + 2, BLACK);
                else g.fill(x, y, x + 1, y + 1, WHITE);
            }
        }
    }

    private static void satellite(GuiGraphics g, int x, int y) {
        g.fill(x - 1, y + 1, x + 21, y + 15, BLACK);
        g.fill(x, y + 5, x + 5, y + 10, WHITE);       // левая панель
        g.fill(x + 15, y + 5, x + 20, y + 10, WHITE); // правая панель
        g.fill(x + 7, y + 3, x + 13, y + 12, WHITE);  // корпус
        g.fill(x + 9, y, x + 11, y + 3, WHITE);       // антенна
    }

    private static void batteryIcon(GuiGraphics g, int x, int y, float frac) {
        g.fill(x - 1, y - 1, x + 19, y + 12, BLACK);
        g.fill(x, y, x + 17, y + 11, WHITE);
        g.fill(x + 17, y + 3, x + 19, y + 8, WHITE);
        g.fill(x + 2, y + 2, x + 15, y + 9, BLACK);
        int fill = Math.round(11.0F * frac);
        g.fill(x + 3, y + 3, x + 3 + fill, y + 8, WHITE);
    }
}
