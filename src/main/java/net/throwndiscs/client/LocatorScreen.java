package net.throwndiscs.client;

import static net.throwndiscs.client.LocatorDraw.BRIGHT;
import static net.throwndiscs.client.LocatorDraw.DIM;
import static net.throwndiscs.client.LocatorDraw.FAINT;
import static net.throwndiscs.client.LocatorDraw.MAIN;
import static net.throwndiscs.client.LocatorDraw.alpha;
import static net.throwndiscs.client.LocatorDraw.px;
import static net.throwndiscs.client.LocatorDraw.py;

import com.mojang.blaze3d.vertex.PoseStack;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import net.throwndiscs.item.PlayerLocatorItem;
import net.throwndiscs.locator.ClientLocatorState;
import net.throwndiscs.network.LocatorDataPayload;
import net.throwndiscs.network.LocatorRequestPayload;
import org.lwjgl.glfw.GLFW;

/**
 * Экран локатора игроков: зелёный радар с боковыми панелями.
 * Всё рисуется на холсте 960x540 и целиком масштабируется под окно.
 * Луч развёртки "засвечивает" цели: отметка стоит там, где цель была в момент прохода луча
 * (выбранная цель ведётся непрерывно).
 *
 * Управление: колесо или +/- дальность, ЛКМ по отметке или строке таблицы - захват, Tab - следующая цель,
 * Пробел - STANDBY, N - ориентация, Esc - закрыть.
 */
public class LocatorScreen extends Screen {
    private static final float W = 960.0F;
    private static final float H = 540.0F;
    private static final float CX = 480.0F;
    private static final float CY = 274.0F;
    private static final float R = 206.0F;
    private static final int[] RANGES = {64, 128, 256, 512, 1024, 2048, 4096, 8192, 16384};
    private static final double[] SWEEP_PERIODS = {4.0, 2.0, 8.0};
    private static final int NEAR_DISTANCE = 128;
    private static final int ROWS_PER_PAGE = 5;

    private static final int MODE_ALL = 0, MODE_NEAR = 1, MODE_ALLY = 2, MODE_FOE = 3, MODE_LOCK = 4;
    private static final String[] MODE_KEYS = {"mode_all", "mode_near", "mode_ally", "mode_foe", "mode_lock"};
    private static final int T_RINGS = 0, T_SPOKES = 1, T_LABELS = 2, T_TRAILS = 3, T_CLUTTER = 4, T_SOUND = 5, T_CRT = 6;

    // настройки переживают закрытие экрана (до выхода из игры)
    private static int rangeIndex = -1; // -1 = AUTO
    private static int sweepIndex = 0;
    private static int mode = MODE_ALL;
    private static boolean headingUp = false;
    private static boolean sortByName = false;
    private static final boolean[] toggles = {true, true, true, true, true, true, true};

    // память о целях и метках: сбрасывается при смене сервера/мира
    private static Object session;
    private static int nextNumber = 1;
    private static final Map<UUID, Integer> numbers = new HashMap<>();
    private static final List<Mark> marks = new ArrayList<>();
    private static final Deque<String> log = new ArrayDeque<>();

    private record Mark(String name, String dimension, double x, double y, double z) {
    }

    private record Hit(float x, float y, float w, float h, Runnable action) {
    }

    private static final class Track {
        LocatorDataPayload.Contact data;
        final int number;
        double x, y, z;          // положение на момент последней засветки
        double paintedAt = -1.0; // -1: луч ещё не проходил
        double speed;
        double dataAt;
        boolean gone;
        final Deque<double[]> trail = new ArrayDeque<>();

        Track(LocatorDataPayload.Contact data, int number) {
            this.data = data;
            this.number = number;
        }
    }

    private final Map<UUID, Track> tracks = new LinkedHashMap<>();
    private final List<Hit> hits = new ArrayList<>();
    private final LocatorTerrain terrain = new LocatorTerrain();
    private final long openedAt = System.nanoTime();
    private final float[] clutter = new float[900];

    private LocatorDataPayload data;
    private int dataVersion;
    private UUID selected;
    private boolean master = true;
    private boolean standby = false;
    private double sweep = 0.0;
    private double lastFrame = 0.0;
    private double pingAt = -10.0;
    private int page = 0;
    private int ticks = 0;
    private int sequence = 0;
    private float k = 1.0F, offX, offY;
    private float mouseDX, mouseDY;

    // пересчитывается каждый кадр
    private double now;
    private double heading;
    private int range = 256;
    private LocalPlayer me;
    private final List<Track> visible = new ArrayList<>();

    public LocatorScreen() {
        super(Component.translatable("screen.throwndiscs.locator.title"));
        Random random = new Random(7L);
        for (int i = 0; i < clutter.length; i += 3) {
            clutter[i] = random.nextFloat() * 360.0F;                        // угол
            clutter[i + 1] = (float) Math.sqrt(random.nextFloat()) * 0.97F;  // радиус
            clutter[i + 2] = random.nextFloat();                             // яркость
        }
        dataVersion = ClientLocatorState.version();
        ClientLocatorState.clear();
        Object connection = Minecraft.getInstance().getConnection();
        if (connection != session) {
            session = connection;
            nextNumber = 1;
            numbers.clear();
            marks.clear();
            log.clear();
        }
        addLog("SYSTEM BOOT ... OK");
        addLog("ANTENNA LINK ... OK");
    }

    public static void open() {
        Minecraft.getInstance().setScreen(new LocatorScreen());
    }

    @Override
    protected void init() {
        k = Math.min(width / W, height / H);
        offX = (width - W * k) * 0.5F;
        offY = (height - H * k) * 0.5F;
        request();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || !(player.getMainHandItem().getItem() instanceof PlayerLocatorItem)
                && !(player.getOffhandItem().getItem() instanceof PlayerLocatorItem)) {
            onClose();
            return;
        }
        ticks++;
        if (ticks % 10 == 0) request();
        if (ticks % 10 == 1 && master && !standby && Minecraft.getInstance().level != null) {
            terrain.sample(Minecraft.getInstance().level, player, headingOf(player));
        }
    }

    private void request() {
        if (master && !standby) {
            PacketDistributor.sendToServer(new LocatorRequestPayload(sequence++));
        }
    }

    // ------------------------------------------------------------------ расчёты

    private static double headingOf(LocalPlayer player) {
        return Mth.positiveModulo(player.getYRot() + 180.0F, 360.0F);
    }

    /** Компасный пеленг: 0 - север (-Z), 90 - восток (+X). */
    private double bearing(double x, double z) {
        return Mth.positiveModulo(Math.toDegrees(Math.atan2(x - me.getX(), -(z - me.getZ()))), 360.0);
    }

    private double distance(double x, double z) {
        return Math.hypot(x - me.getX(), z - me.getZ());
    }

    private double rotation() {
        return headingUp ? heading : 0.0;
    }

    private Track selectedTrack() {
        return selected == null ? null : tracks.get(selected);
    }

    private boolean passesFilter(Track t) {
        return switch (mode) {
            case MODE_NEAR -> distance(t.x, t.z) <= NEAR_DISTANCE;
            case MODE_ALLY -> t.data.has(LocatorDataPayload.FLAG_ALLY);
            case MODE_FOE -> !t.data.has(LocatorDataPayload.FLAG_ALLY);
            case MODE_LOCK -> t.data.id().equals(selected);
            default -> true;
        };
    }

    private void update() {
        double dt = Mth.clamp(now - lastFrame, 0.0, 0.1);
        lastFrame = now;

        if (ClientLocatorState.version() != dataVersion && ClientLocatorState.latest() != null) {
            dataVersion = ClientLocatorState.version();
            if (master && !standby) accept(ClientLocatorState.latest());
        }

        if (master && !standby) {
            double period = SWEEP_PERIODS[sweepIndex];
            double step = 360.0 * dt / period;
            double previous = sweep;
            sweep = Mth.positiveModulo(sweep + step, 360.0);
            for (Iterator<Track> it = tracks.values().iterator(); it.hasNext(); ) {
                Track t = it.next();
                double screen = Mth.positiveModulo(bearing(t.data.x(), t.data.z()) - rotation(), 360.0);
                if (Mth.positiveModulo(screen - previous, 360.0) >= step) continue;
                if (t.gone) {
                    addLog("LOST " + t.data.name());
                    if (t.data.id().equals(selected)) selected = null;
                    it.remove();
                } else {
                    paint(t, true);
                }
            }
        }

        // выбранная цель ведётся непрерывно
        Track lock = selectedTrack();
        if (lock != null && lock.paintedAt >= 0.0 && !lock.gone && master && !standby) {
            lock.x = lock.data.x();
            lock.y = lock.data.y();
            lock.z = lock.data.z();
        }

        // дальность: AUTO подбирает шкалу по самой дальней цели
        if (rangeIndex >= 0) {
            range = RANGES[rangeIndex];
        } else {
            double far = 0.0;
            for (Track t : tracks.values()) {
                if (t.paintedAt >= 0.0 && passesFilter(t)) far = Math.max(far, distance(t.x, t.z));
            }
            range = RANGES[1];
            for (int i = 1; i < RANGES.length && far > range * 0.95; i++) range = RANGES[i];
        }

        visible.clear();
        for (Track t : tracks.values()) {
            if (t.paintedAt >= 0.0 && passesFilter(t)) visible.add(t);
        }
        if (mode == MODE_LOCK && selectedTrack() == null) {
            tracks.values().stream().filter(t -> t.paintedAt >= 0.0)
                    .min(Comparator.comparingDouble(t -> distance(t.x, t.z)))
                    .ifPresent(t -> selected = t.data.id());
        }
        Comparator<Track> order = sortByName
                ? Comparator.comparing(t -> t.data.name(), String.CASE_INSENSITIVE_ORDER)
                : Comparator.comparingDouble(t -> distance(t.x, t.z));
        visible.sort(order);
        page = Mth.clamp(page, 0, Math.max(0, (visible.size() - 1) / ROWS_PER_PAGE));
    }

    private void accept(LocatorDataPayload payload) {
        boolean first = data == null;
        data = payload;
        Set<UUID> seen = new HashSet<>();
        for (LocatorDataPayload.Contact c : payload.contacts()) {
            seen.add(c.id());
            Track t = tracks.get(c.id());
            if (t == null) {
                t = new Track(c, numbers.computeIfAbsent(c.id(), id -> nextNumber++));
                tracks.put(c.id(), t);
            } else if (now - t.dataAt > 0.05) {
                double moved = Math.sqrt(Mth.square(c.x() - t.data.x()) + Mth.square(c.y() - t.data.y())
                        + Mth.square(c.z() - t.data.z()));
                t.speed = moved / (now - t.dataAt);
            }
            t.data = c;
            t.dataAt = now;
            t.gone = false;
            if (first) paint(t, false); // первый ответ показываем сразу, дальше - по лучу
        }
        for (Track t : tracks.values()) {
            if (!seen.contains(t.data.id())) t.gone = true;
        }
    }

    private void paint(Track t, boolean beep) {
        if (t.paintedAt < 0.0) {
            addLog(String.format(Locale.ROOT, "CONTACT %s %dM BRG %03d", t.data.name(),
                    (int) distance(t.data.x(), t.data.z()), (int) bearing(t.data.x(), t.data.z())));
        } else if (Math.abs(t.x - t.data.x()) + Math.abs(t.z - t.data.z()) > 1.5) {
            t.trail.addFirst(new double[]{t.x, t.z});
            while (t.trail.size() > 10) t.trail.removeLast();
        }
        t.x = t.data.x();
        t.y = t.data.y();
        t.z = t.data.z();
        t.paintedAt = now;
        if (beep && toggles[T_SOUND] && passesFilter(t)) {
            float closeness = (float) (1.0 - Mth.clamp(distance(t.x, t.z) / range, 0.0, 1.0));
            sound(0.9F + closeness, 0.25F);
        }
    }

    private static void sound(float pitch, float volume) {
        Minecraft.getInstance().getSoundManager()
                .play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BIT.value(), pitch, volume));
    }

    private static void addLog(String line) {
        LocalTime t = LocalTime.now(ZoneOffset.UTC);
        log.addLast(String.format(Locale.ROOT, "%02d:%02d:%02d %s", t.getHour(), t.getMinute(), t.getSecond(), line));
        while (log.size() > 40) log.removeFirst();
    }

    private static String tr(String key, Object... args) {
        return Component.translatable("screen.throwndiscs.locator." + key, args).getString();
    }

    // ------------------------------------------------------------------ отрисовка

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, 0xFF010401);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);
        me = Minecraft.getInstance().player;
        if (me == null || Minecraft.getInstance().level == null) return;
        now = (System.nanoTime() - openedAt) / 1.0e9;
        heading = headingOf(me);
        mouseDX = (mouseX - offX) / k;
        mouseDY = (mouseY - offY) / k;
        update();
        hits.clear();

        PoseStack ps = g.pose();
        ps.pushPose();
        ps.translate(offX, offY, 0.0F);
        ps.scale(k, k, 1.0F);
        LocatorDraw d = new LocatorDraw(g, font);

        drawBackdrop(d);
        drawHeader(d);
        drawControls(d);
        drawOwnPosition(d);
        drawThermoscan(d);
        drawRadar(d);
        drawAnalyzer(d);
        drawToggles(d);
        drawTargetTable(d);
        drawTargetCard(g, d);
        drawDatabase(d);
        drawFooter(d);
        if (toggles[T_CRT]) drawCrt(d);

        ps.popPose();
        g.flush();
    }

    private void drawBackdrop(LocatorDraw d) {
        d.rect(0, 0, W, H, 0xFF010501);
        for (int x = 0; x <= W; x += 40) d.rect(x, 0, 0.6F, H, 0x0C33EE4F);
        for (int y = 10; y <= H; y += 40) d.rect(0, y, W, 0.6F, 0x0C33EE4F);
        d.disc(CX, CY, R * 1.6F, 0x1C1FAA3A, 0x001FAA3A);
        // уголки экрана
        float[][] corners = {{6, 6, 1, 1}, {W - 6, 6, -1, 1}, {6, H - 6, 1, -1}, {W - 6, H - 6, -1, -1}};
        for (float[] c : corners) {
            d.glow(c[0], c[1], c[0] + 18 * c[2], c[1], 1.5F, DIM);
            d.glow(c[0], c[1], c[0], c[1] + 18 * c[3], 1.5F, DIM);
        }
    }

    private void drawHeader(LocatorDraw d) {
        d.text(tr("title"), 22, 14, 1.6F, BRIGHT);
        d.textFit(tr("subtitle"), 22, 31, 0.8F, 222, DIM);
        d.line(22, 44, 244, 44, 1.0F, DIM);
        for (int i = 0; i < 18; i++) {
            boolean on = i < 4 + (int) (7 + 6 * Math.sin(now * 2.1) + 3 * Math.sin(now * 5.3));
            d.rect(22 + i * 12.4F, 47, 9, 3, on && master ? MAIN : FAINT);
        }
    }

    /** Кнопка: рамка, подпись, подсветка под мышью, залита - когда включена. */
    private void button(LocatorDraw d, float x, float y, float w, float h, String label, boolean active, Runnable action) {
        boolean hover = mouseDX >= x && mouseDX < x + w && mouseDY >= y && mouseDY < y + h;
        if (active) d.rect(x + 1, y + 1, w - 2, h - 2, MAIN);
        else if (hover) d.rect(x + 1, y + 1, w - 2, h - 2, 0x5033EE4F);
        d.frame(x, y, w, h, hover ? BRIGHT : MAIN);
        d.textFitC(label, x + w * 0.5F, y + (h - 8.0F) * 0.5F, 1.0F, w - 6, active ? 0xFF012006 : (hover ? BRIGHT : MAIN));
        hits.add(new Hit(x, y, w, h, () -> {
            if (toggles[T_SOUND]) sound(1.8F, 0.3F);
            action.run();
        }));
    }

    private void drawControls(LocatorDraw d) {
        // дальность
        d.frame(22, 56, 188, 40, MAIN);
        d.textFit(tr("range"), 29, 63, 1.0F, 80, MAIN);
        d.textR(range + " M", 203, 62, 1.25F, BRIGHT);
        d.textFit(tr(rangeIndex < 0 ? "range_auto" : "range_manual"), 29, 80, 0.8F, 90, DIM);
        d.textR(String.format(Locale.ROOT, "%03d.%03d.%02d", (int) Math.abs(me.getX()) % 1000,
                (int) Math.abs(me.getZ()) % 1000, (int) Math.abs(me.getY()) % 100), 203, 80, 0.8F, DIM);
        hits.add(new Hit(22, 56, 188, 40, () -> rangeIndex = rangeIndex < 0 ? indexOfRange() : -1));
        button(d, 214, 56, 30, 19, "+", false, () -> zoom(1));
        button(d, 214, 77, 30, 19, "-", false, () -> zoom(-1));

        button(d, 22, 102, 108, 22, tr("master"), master, this::toggleMaster);
        button(d, 136, 102, 108, 22, tr("standby"), standby, this::toggleStandby);
        button(d, 22, 128, 108, 22, tr("sweep", String.format(Locale.ROOT, "%.0f", SWEEP_PERIODS[sweepIndex])), false,
                () -> sweepIndex = (sweepIndex + 1) % SWEEP_PERIODS.length);
        button(d, 136, 128, 108, 22, tr(headingUp ? "heading_up" : "north_up"), false, () -> headingUp = !headingUp);

        // расстояние и пеленг до захваченной (или ближайшей) цели
        d.frame(22, 154, 222, 22, MAIN);
        Track t = selectedTrack();
        if (t == null || t.paintedAt < 0.0) {
            t = visible.stream().min(Comparator.comparingDouble(a -> distance(a.x, a.z))).orElse(null);
        }
        String rr = t == null || !master ? "RR ------ M   BRG ---"
                : String.format(Locale.ROOT, "RR %06d M   BRG %03d", (int) distance(t.x, t.z), (int) bearing(t.x, t.z));
        d.textFitC(rr, 133, 161, 1.0F, 210, BRIGHT);

        for (int i = 0; i < MODE_KEYS.length; i++) {
            final int m = i;
            button(d, 22 + i * 45.0F, 180, 42, 22, tr(MODE_KEYS[i]), mode == i, () -> {
                mode = m;
                page = 0;
            });
        }
    }

    private int indexOfRange() {
        for (int i = 0; i < RANGES.length; i++) {
            if (RANGES[i] >= range) return i;
        }
        return RANGES.length - 1;
    }

    private void zoom(int direction) {
        rangeIndex = Mth.clamp((rangeIndex < 0 ? indexOfRange() : rangeIndex) + direction, 0, RANGES.length - 1);
    }

    private void toggleMaster() {
        master = !master;
        addLog(master ? "MASTER ON" : "MASTER OFF");
        if (!master) {
            tracks.clear();
            data = null;
            selected = null;
        } else {
            request();
        }
    }

    private void toggleStandby() {
        standby = !standby;
        addLog(standby ? "STANDBY" : "SCAN RESUMED");
        request();
    }

    private void ping() {
        if (!master || standby || now - pingAt < 2.0) return;
        pingAt = now;
        request();
        for (Track t : tracks.values()) {
            if (!t.gone) paint(t, false);
        }
        if (toggles[T_SOUND]) sound(0.6F, 0.8F);
        addLog("ACTIVE PING");
    }

    private void mark() {
        Track t = selectedTrack();
        if (t == null || t.paintedAt < 0.0) {
            addLog("MARK: NO TARGET");
            return;
        }
        marks.add(new Mark(t.data.name(), dimension(), t.x, t.y, t.z));
        while (marks.size() > 8) marks.remove(0);
        addLog(String.format(Locale.ROOT, "MARK %s %d %d %d", t.data.name(), (int) t.x, (int) t.y, (int) t.z));
    }

    private void clearMarks() {
        marks.clear();
        for (Track t : tracks.values()) t.trail.clear();
        addLog("MARKS CLEARED");
    }

    private String dimension() {
        return Minecraft.getInstance().level.dimension().location().getPath();
    }

    private void drawOwnPosition(LocatorDraw d) {
        d.frame(22, 210, 158, 106, MAIN);
        d.textFit(tr("own_position"), 29, 216, 1.0F, 146, BRIGHT);
        d.line(28, 227, 174, 227, 0.8F, DIM);
        LocalTime utc = LocalTime.now(ZoneOffset.UTC);
        long day = Minecraft.getInstance().level.getDayTime();
        int hour = (int) ((day / 1000 + 6) % 24);
        int minute = (int) ((day % 1000) * 60 / 1000);
        String[][] rows = {
                {"X", String.format(Locale.ROOT, "%.1f", me.getX())},
                {"Y", String.format(Locale.ROOT, "%.1f", me.getY())},
                {"Z", String.format(Locale.ROOT, "%.1f", me.getZ())},
                {"HDG", String.format(Locale.ROOT, "%03d°", (int) heading)},
                {"UTC", String.format(Locale.ROOT, "%02d:%02d:%02d", utc.getHour(), utc.getMinute(), utc.getSecond())},
                {"MC", String.format(Locale.ROOT, "%02d:%02d", hour, minute)},
                {"DIM", dimension().toUpperCase(Locale.ROOT)},
        };
        for (int i = 0; i < rows.length; i++) {
            float y = 232 + i * 11.6F;
            d.text(rows[i][0], 29, y, 1.0F, DIM);
            d.textFit(rows[i][1], 58, y, 1.0F, 114, MAIN);
        }
        button(d, 186, 210, 58, 23, tr("ping"), now - pingAt < 0.3, this::ping);
        button(d, 186, 237, 58, 23, tr("mark"), false, this::mark);
        button(d, 186, 265, 58, 23, tr("clear"), false, this::clearMarks);
        button(d, 186, 293, 58, 23, tr("next"), false, this::nextTarget);
    }

    private void nextTarget() {
        List<Track> all = new ArrayList<>(mode == MODE_LOCK ? tracks.values() : visible);
        all.removeIf(t -> t.paintedAt < 0.0);
        if (all.isEmpty()) return;
        int at = -1;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).data.id().equals(selected)) at = i;
        }
        select(all.get((at + 1) % all.size()));
    }

    private void select(Track t) {
        selected = t.data.id();
        addLog("LOCK " + t.data.name());
        int i = visible.indexOf(t);
        if (i >= 0) page = i / ROWS_PER_PAGE;
    }

    private void drawThermoscan(LocatorDraw d) {
        d.textFit(tr("thermoscan"), 24, 325, 1.0F, 220, MAIN);
        d.frame(22, 337, 222, 173, MAIN);
        if (!terrain.ready || !master) {
            d.textFitC(tr(master ? "scanning" : "offline"), 133, 420, 1.0F, 200, DIM);
            return;
        }
        float scanRow = (float) ((now * 9.0) % LocatorTerrain.ROWS);
        float[] sx = new float[LocatorTerrain.COLS];
        float[] sy = new float[LocatorTerrain.COLS];
        for (int row = 0; row < LocatorTerrain.ROWS; row++) {
            float t = row / (float) (LocatorTerrain.ROWS - 1);
            float hot = Math.max(0.0F, 1.0F - Math.abs(row - scanRow) / 2.0F);
            for (int col = 0; col < LocatorTerrain.COLS; col++) {
                int h = terrain.height[row][col];
                float u = col / (float) (LocatorTerrain.COLS - 1) * 2.0F - 1.0F;
                sx[col] = 133 + u * (78 + t * 28);
                sy[col] = h == LocatorTerrain.UNKNOWN ? Float.NaN : terrainY(t, h);
                if (col == 0 || Float.isNaN(sy[col]) || Float.isNaN(sy[col - 1])) continue;
                float level = Mth.clamp((float) (h - terrain.originY + 8) / 20.0F, 0.0F, 1.0F);
                int color = alpha(level > 0.65F ? BRIGHT : MAIN, Mth.clamp(0.25F + 0.45F * t + 0.3F * level + hot, 0.0F, 1.0F));
                d.line(sx[col - 1], sy[col - 1], sx[col], sy[col], 0.7F + hot, color);
                d.rect(sx[col] - 0.8F, sy[col] - 0.8F, 1.6F, 1.6F, color);
            }
        }
        // игроки на рельефе и мы сами
        double fx = Math.sin(Math.toRadians(terrain.heading));
        double fz = -Math.cos(Math.toRadians(terrain.heading));
        double halfDepth = (LocatorTerrain.ROWS - 1) * 0.5 * LocatorTerrain.ROW_STEP;
        double halfWidth = (LocatorTerrain.COLS - 1) * 0.5 * LocatorTerrain.COL_STEP;
        for (Track track : visible) {
            double dx = track.x - terrain.originX;
            double dz = track.z - terrain.originZ;
            double forward = dx * fx + dz * fz;
            double side = dx * -fz + dz * fx;
            if (Math.abs(forward) > halfDepth || Math.abs(side) > halfWidth) continue;
            float t = (float) ((halfDepth - forward) / (2.0 * halfDepth));
            float x = 133 + (float) (side / halfWidth) * (78 + t * 28);
            float y = terrainY(t, track.y);
            d.glow(x, y, x, y - 14, 1.2F, BRIGHT);
            d.ring(x, y - 16, 2.5F, 1.2F, BRIGHT);
            d.text(String.valueOf(track.number), x + 4, y - 20, 0.7F, BRIGHT);
        }
        float selfY = terrainY(0.5F, terrain.originY);
        d.triangle(133, selfY - 9, 128, selfY, 138, selfY, BRIGHT);
        d.textFit(String.format(Locale.ROOT, "ALT %d  GRID %dx%d M", (int) terrain.originY,
                (int) (halfWidth * 2), (int) (halfDepth * 2)), 29, 499, 0.7F, 208, DIM);
    }

    private float terrainY(float t, double worldY) {
        float lift = (float) Mth.clamp((worldY - terrain.originY) * (1.0 + 0.7 * t), -30.0, 36.0);
        return Mth.clamp(377 + t * 98 - lift, 345.0F, 494.0F);
    }

    private void drawRadar(LocatorDraw d) {
        double rot = rotation();
        d.disc(CX, CY, R, 0xFF031207, 0xFF02150A);

        if (master && toggles[T_CLUTTER]) {
            for (int i = 0; i < clutter.length; i += 3) {
                double age = Mth.positiveModulo(sweep - clutter[i], 360.0) / 360.0;
                float a = (float) (0.05 + 0.5 * Math.pow(1.0 - age, 5.0)) * clutter[i + 2];
                float x = px(CX, R * clutter[i + 1], clutter[i]);
                float y = py(CY, R * clutter[i + 1], clutter[i]);
                d.rect(x, y, 1.6F, 1.2F, alpha(MAIN, a));
            }
        }
        if (toggles[T_SPOKES]) {
            for (int a = 0; a < 360; a += 30) {
                d.line(px(CX, 26, a), py(CY, 26, a), px(CX, R, a), py(CY, R, a), 0.7F, alpha(DIM, 0.45F));
            }
        }
        if (toggles[T_RINGS]) {
            for (int i = 1; i < 8; i++) {
                d.ring(CX, CY, R * i / 8.0F, i % 2 == 0 ? 1.1F : 0.8F, alpha(MAIN, i % 2 == 0 ? 0.55F : 0.3F));
            }
            for (int i = 2; i < 8; i += 2) {
                d.text(String.valueOf(range * i / 8), px(CX, R * i / 8.0F, 45) + 2, py(CY, R * i / 8.0F, 45) - 8, 0.7F, DIM);
            }
        }

        // луч развёртки с послесвечением
        if (master) {
            float strength = standby ? 0.35F : 1.0F;
            int segments = 45;
            double step = 2.0;
            for (int i = 0; i < segments; i++) {
                double a1 = sweep - i * step;
                double a0 = a1 - step;
                float f0 = (float) Math.pow(1.0 - (i + 1) / (double) segments, 1.7) * 0.72F * strength;
                float f1 = (float) Math.pow(1.0 - i / (double) segments, 1.7) * 0.72F * strength;
                int c0 = alpha(MAIN, f0);
                int c1 = alpha(MAIN, f1);
                d.quad(CX, CY, alpha(MAIN, f0 * 0.6F), px(CX, R, a0), py(CY, R, a0), c0,
                        px(CX, R, a1), py(CY, R, a1), c1, CX, CY, alpha(MAIN, f1 * 0.6F));
            }
            d.glow(CX, CY, px(CX, R, sweep), py(CY, R, sweep), 1.8F, alpha(BRIGHT, strength));
        }

        // расходящаяся волна активного пинга
        float wave = (float) ((now - pingAt) / 1.0);
        if (wave >= 0.0F && wave < 1.0F) {
            d.ring(CX, CY, Math.max(4.0F, R * wave), 6.0F, alpha(BRIGHT, 0.7F * (1.0F - wave)));
        }

        // обод со шкалой
        d.ring(CX, CY, R + 2, 10.0F, alpha(MAIN, 0.13F));
        d.ring(CX, CY, R + 1, 3.0F, MAIN);
        for (int a = 0; a < 360; a += 2) {
            double s = a - rot;
            float len = a % 10 == 0 ? 8.0F : 4.0F;
            d.line(px(CX, R + 2, s), py(CY, R + 2, s), px(CX, R + 2 - len, s), py(CY, R + 2 - len, s),
                    a % 10 == 0 ? 1.2F : 0.8F, a % 10 == 0 ? BRIGHT : MAIN);
        }
        for (int a = 0; a < 360; a += 20) {
            d.textC(String.format(Locale.ROOT, "%03d", a), px(CX, R + 14, a - rot), py(CY, R + 14, a - rot) - 3, 0.75F, MAIN);
        }
        String[] cardinal = {"N", "E", "S", "W"};
        for (int i = 0; i < 4; i++) {
            float x = px(CX, R - 18, i * 90 - rot);
            float y = py(CY, R - 18, i * 90 - rot);
            d.disc(x, y, 8, 0xD0031207, 0xD0031207);
            d.textC(cardinal[i], x + 0.5F, y - 4, 1.0F, i == 0 ? BRIGHT : MAIN);
        }

        if (!master) {
            d.textC(tr("master_off"), CX, CY + 36, 1.6F, DIM);
        } else {
            drawMarks(d, rot);
            drawContacts(d, rot);
            if (standby && (int) (now * 2) % 2 == 0) d.textC(tr("standby"), CX, CY + 60, 1.6F, BRIGHT);
            else if (data == null) d.textC(tr("scanning"), CX, CY + 60, 1.2F, MAIN);
            else if (tracks.isEmpty()) d.textFitC(tr("no_contacts"), CX, CY + 60, 1.2F, R * 1.4F, DIM);
        }

        // мы в центре: стрелка по направлению взгляда и сектор обзора
        double look = heading - rot;
        d.line(CX, CY, px(CX, 34, look - 30), py(CY, 34, look - 30), 0.8F, alpha(BRIGHT, 0.5F));
        d.line(CX, CY, px(CX, 34, look + 30), py(CY, 34, look + 30), 0.8F, alpha(BRIGHT, 0.5F));
        d.ring(CX, CY, 24, 1.0F, DIM);
        d.triangle(px(CX, 11, look), py(CY, 11, look), px(CX, 8, look + 145), py(CY, 8, look + 145), CX, CY, BRIGHT);
        d.triangle(px(CX, 11, look), py(CY, 11, look), CX, CY, px(CX, 8, look - 145), py(CY, 8, look - 145), MAIN);
    }

    private void drawMarks(LocatorDraw d, double rot) {
        String dim = dimension();
        for (int i = 0; i < marks.size(); i++) {
            Mark m = marks.get(i);
            if (!m.dimension.equals(dim)) continue;
            float r = (float) Math.min(1.0, distance(m.x, m.z) / range) * (R - 8);
            double a = bearing(m.x, m.z) - rot;
            float x = px(CX, r, a);
            float y = py(CY, r, a);
            d.line(x - 4, y - 4, x + 4, y + 4, 1.3F, MAIN);
            d.line(x - 4, y + 4, x + 4, y - 4, 1.3F, MAIN);
            d.text("M" + (i + 1), x + 6, y + 2, 0.7F, MAIN);
        }
    }

    private void drawContacts(LocatorDraw d, double rot) {
        double period = SWEEP_PERIODS[sweepIndex];
        // захваченная цель первой занимает место под подпись; пересекающиеся подписи не рисуются
        List<Track> order = new ArrayList<>(visible);
        order.sort(Comparator.comparingInt(t -> t.data.id().equals(selected) ? 0 : 1));
        List<float[]> used = new ArrayList<>();
        for (Track t : order) {
            boolean lock = t.data.id().equals(selected);
            boolean ally = t.data.has(LocatorDataPayload.FLAG_ALLY);
            double dist = distance(t.x, t.z);
            double a = bearing(t.x, t.z) - rot;
            boolean outside = dist > range;
            float r = outside ? R - 9 : (float) (dist / range) * (R - 4);
            float x = px(CX, r, a);
            float y = py(CY, r, a);
            float age = (float) (now - t.paintedAt);
            float glow = lock ? 1.0F : 1.0F - 0.55F * (float) Math.min(1.0, age / period);
            int color = alpha(BRIGHT, glow);

            if (toggles[T_TRAILS]) {
                int i = 0;
                for (double[] p : t.trail) {
                    double pd = distance(p[0], p[1]);
                    if (pd <= range) {
                        double pa = bearing(p[0], p[1]) - rot;
                        float pr = (float) (pd / range) * (R - 4);
                        float s = 3.2F - i * 0.2F;
                        d.rect(px(CX, pr, pa) - s / 2, py(CY, pr, pa) - s / 2, s, s, alpha(MAIN, 0.7F - i * 0.065F));
                    }
                    i++;
                }
            }
            if (outside) { // за пределом шкалы: стрелка у обода
                d.triangle(px(CX, R - 3, a), py(CY, R - 3, a), px(CX, R - 13, a - 2.2), py(CY, R - 13, a - 2.2),
                        px(CX, R - 13, a + 2.2), py(CY, R - 13, a + 2.2), color);
            } else {
                d.disc(x, y, 9, alpha(BRIGHT, 0.45F * glow), 0x008CFF96);
                if (ally) {
                    d.ring(x, y, 3.8F, 1.8F, color);
                } else {
                    d.rect(x - 3, y - 3, 6, 6, color);
                }
                double facing = t.data.yaw() + 180.0 - rot; // куда смотрит цель
                d.line(px(x, 4, facing), py(y, 4, facing), px(x, 12, facing), py(y, 12, facing), 1.2F, color);
                if (age < 0.5F) d.ring(x, y, 5 + age * 26, 1.2F, alpha(BRIGHT, 1.0F - age * 2.0F));
                double dy = t.y - me.getY();
                if (dy > 4) d.triangle(x - 10, y - 5, x - 13, y + 1, x - 7, y + 1, color);
                else if (dy < -4) d.triangle(x - 10, y + 1, x - 7, y - 5, x - 13, y - 5, color);
            }
            if (lock) {
                d.line(CX, CY, x, y, 0.9F, alpha(BRIGHT, 0.55F));
                for (int i = 0; i < 4; i++) {
                    double c = now * 90.0 + i * 90.0;
                    d.glow(px(x, 14, c - 28), py(y, 14, c - 28), px(x, 14, c + 28), py(y, 14, c + 28), 1.4F, BRIGHT);
                }
            }
            if (toggles[T_LABELS] || lock) {
                String top = String.format(Locale.ROOT, "%03d", t.number);
                float labelWidth = Math.max(d.width(t.data.name(), 0.75F), d.width(top, 0.75F) + 3);
                float lx = x > CX + 110 ? x - (lock ? 19 : 16) - labelWidth : x + (lock ? 19 : 9);
                float[] box = {lx - 2, y - 16, lx + labelWidth + 2, y + 12};
                if (lock || used.stream().noneMatch(u -> box[0] < u[2] && box[2] > u[0] && box[1] < u[3] && box[3] > u[1])) {
                    used.add(box);
                    d.frame(lx - 2, y - 16, d.width(top, 0.75F) + 5, 10, alpha(MAIN, glow));
                    d.text(top, lx + 1, y - 14, 0.75F, color);
                    d.text(t.data.name(), lx, y - 3, 0.75F, color);
                    d.text((int) dist + "M", lx, y + 5, 0.7F, alpha(MAIN, glow));
                }
            }
            hits.add(new Hit(x - 9, y - 9, 18, 18, () -> select(t)));
        }
    }

    private void drawAnalyzer(LocatorDraw d) {
        d.textFit(tr("analyzer"), 720, 14, 1.0F, 216, MAIN);
        d.frame(716, 26, 222, 72, MAIN);
        for (int i = 1; i < 4; i++) d.line(721, 26 + i * 18, 933, 26 + i * 18, 0.6F, alpha(DIM, 0.4F));
        if (!master) return;
        int n = 106;
        float lastX = 0, lastY = 0;
        long frame = standby ? 0 : (long) (now * 18.0);
        for (int i = 0; i < n; i++) {
            Random random = new Random(frame * 131L + i);
            float value = (random.nextFloat() - 0.5F) * 7.0F;
            for (Track t : visible) { // пик стоит на отметке, равной расстоянию до игрока
                double at = Math.min(1.0, distance(t.x, t.z) / range) * (n - 1);
                double off = i - at;
                if (Math.abs(off) < 6) {
                    double power = 30.0 - 16.0 * Math.min(1.0, distance(t.x, t.z) / range);
                    value += (float) (power * Math.exp(-off * off / 4.0) * Math.cos(off * 1.7 + (standby ? 0 : now * 7.0)));
                }
            }
            float x = 722 + i * 2.0F;
            float y = 62 - Mth.clamp(value, -30.0F, 30.0F);
            if (i > 0) d.glow(lastX, lastY, x, y, 1.0F, MAIN);
            lastX = x;
            lastY = y;
        }
        d.text("0", 721, 88, 0.65F, DIM);
        d.textR(range + " M", 933, 88, 0.65F, DIM);
    }

    private void drawToggles(LocatorDraw d) {
        String tip = null;
        for (int i = 0; i < toggles.length; i++) {
            final int n = i;
            float x = 730 + i * 32.0F;
            float y = 113;
            boolean hover = (mouseDX - x) * (mouseDX - x) + (mouseDY - y) * (mouseDY - y) <= 100;
            if (toggles[i]) d.disc(x, y, 9, MAIN, MAIN);
            d.ring(x, y, 9.5F, 1.4F, hover ? BRIGHT : MAIN);
            d.textC(String.valueOf((char) ('A' + i)), x + 0.5F, y - 3.5F, 0.9F, toggles[i] ? 0xFF012006 : MAIN);
            if (hover) tip = tr("toggle_" + (char) ('a' + i));
            hits.add(new Hit(x - 10, y - 10, 20, 20, () -> {
                toggles[n] = !toggles[n];
                if (toggles[T_SOUND]) sound(1.8F, 0.3F);
            }));
        }
        if (tip != null) d.textFitC(tip, 827, 125, 0.8F, 222, BRIGHT);
    }

    private void drawTargetTable(LocatorDraw d) {
        d.textFit(tr("targets") + "  [" + visible.size() + "]", 720, 135, 1.0F, 216, MAIN);
        d.frame(716, 147, 184, 88, MAIN);
        d.line(776, 150, 776, 232, 0.8F, DIM);
        d.line(854, 150, 854, 232, 0.8F, DIM);
        for (int row = 0; row < ROWS_PER_PAGE; row++) {
            float y = 150 + row * 16.6F;
            if (row > 0) d.line(719, y, 897, y, 0.7F, DIM);
            int index = page * ROWS_PER_PAGE + row;
            if (index >= visible.size() || !master) {
                d.text("---", 724, y + 5, 0.9F, FAINT);
                continue;
            }
            Track t = visible.get(index);
            boolean lock = t.data.id().equals(selected);
            boolean hover = mouseDX >= 718 && mouseDX < 898 && mouseDY >= y && mouseDY < y + 16.6F;
            if (lock) d.rect(719, y + 1, 178, 15, MAIN);
            else if (hover) d.rect(719, y + 1, 178, 15, 0x4033EE4F);
            int color = lock ? 0xFF012006 : MAIN;
            d.text(String.format(Locale.ROOT, "TGT %03d", t.number), 724, y + 5, 0.9F, color);
            d.textFit(t.data.name(), 780, y + 5, 0.9F, 71, color);
            d.textR((int) distance(t.x, t.z) + "M", 895, y + 5, 0.9F, color);
            hits.add(new Hit(718, y, 180, 16.6F, () -> select(t)));
        }
        int pages = Math.max(1, (visible.size() + ROWS_PER_PAGE - 1) / ROWS_PER_PAGE);
        button(d, 904, 147, 34, 26, "<", false, () -> page = Math.max(0, page - 1));
        button(d, 904, 178, 34, 26, ">", false, () -> page = Math.min(pages - 1, page + 1));
        button(d, 904, 209, 34, 26, sortByName ? "A-Z" : "M", false, () -> sortByName = !sortByName);
    }

    private void drawTargetCard(GuiGraphics g, LocatorDraw d) {
        d.frame(716, 241, 222, 92, MAIN);
        Track t = selectedTrack();
        if (t == null || t.paintedAt < 0.0 || !master) {
            d.textFitC(tr("no_lock"), 827, 276, 1.2F, 200, DIM);
            d.textFitC(tr("no_lock_hint"), 827, 293, 0.8F, 208, FAINT);
            return;
        }
        LocatorDataPayload.Contact c = t.data;
        d.textFit(String.format(Locale.ROOT, "%03d  %s", t.number, c.name()), 723, 247, 1.1F, 180, BRIGHT);
        d.line(721, 259, 933, 259, 0.8F, DIM);

        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        PlayerInfo info = connection == null ? null : connection.getPlayerInfo(c.id());
        if (info != null) {
            g.flush(); // лицо рисуется сразу, а не через буфер: сначала отдаём всё накопленное
            PlayerFaceRenderer.draw(g, info.getSkin(), 724, 264, 34);
            d.rect(724, 264, 34, 34, 0x4800C030);
        } else {
            d.textC("?", 741, 276, 1.6F, DIM);
        }
        d.frame(722, 262, 38, 38, MAIN);

        double dist = distance(t.x, t.z);
        double brg = bearing(t.x, t.z);
        double rel = Mth.wrapDegrees(brg - heading);
        d.text(String.format(Locale.ROOT, "DIST %d M", (int) dist), 766, 263, 0.9F, MAIN);
        d.text(String.format(Locale.ROOT, "BRG %03d° (%+d°)", (int) brg, (int) Math.round(rel)), 766, 273, 0.9F, MAIN);
        d.text(String.format(Locale.ROOT, "ALT %+d  SPD %.1f", (int) Math.round(t.y - me.getY()), t.speed), 766, 283, 0.9F, MAIN);

        float hp = c.maxHealth() <= 0 ? 0 : Mth.clamp(c.health() / c.maxHealth(), 0.0F, 1.0F);
        d.text("HP", 766, 293, 0.9F, MAIN);
        for (int i = 0; i < 20; i++) {
            d.rect(782 + i * 5.0F, 293, 3.6F, 7, i < Math.ceil(hp * 20) ? BRIGHT : FAINT);
        }
        d.textR(String.valueOf((int) Math.ceil(c.health())), 933, 293, 0.9F, MAIN);

        d.text(String.format(Locale.ROOT, "ARM %d   PING %d ms", c.armor(), c.ping()), 723, 307, 0.9F, MAIN);
        String status = c.has(LocatorDataPayload.FLAG_BURNING) ? "status_burning"
                : c.has(LocatorDataPayload.FLAG_GLIDING) ? "status_gliding"
                : c.has(LocatorDataPayload.FLAG_RIDING) ? "status_riding"
                : c.has(LocatorDataPayload.FLAG_SNEAKING) ? "status_sneaking"
                : t.speed > 0.5 ? "status_moving" : "status_idle";
        d.textR(tr(status), 933, 307, 0.9F, BRIGHT);
        d.textFit(String.format(Locale.ROOT, "X %d  Y %d  Z %d", Mth.floor(t.x), Mth.floor(t.y), Mth.floor(t.z)),
                723, 319, 0.9F, 182, MAIN);
        // стрелка "куда идти" относительно взгляда
        d.ring(923, 323, 7.5F, 1.0F, DIM);
        d.triangle(px(923, 7, rel), py(323, 7, rel), px(923, 6, rel + 140), py(323, 6, rel + 140),
                px(923, 6, rel - 140), py(323, 6, rel - 140), BRIGHT);
    }

    private void drawDatabase(LocatorDraw d) {
        d.textFit(tr("database"), 720, 339, 1.0F, 216, MAIN);
        d.frame(716, 351, 222, 159, MAIN);
        // поток "сырых" данных
        long frame = standby || !master ? 0 : (long) (now * 4.0);
        for (int row = 0; row < 5; row++) {
            Random random = new Random((frame + row) * 7919L);
            StringBuilder digits = new StringBuilder();
            int length = 30 + random.nextInt(12);
            for (int i = 0; i < length; i++) digits.append(random.nextInt(10));
            d.textFit(digits.toString(), 723, 357 + row * 8.0F, 0.75F, 208, alpha(DIM, master ? 0.9F : 0.4F));
        }
        d.line(721, 399, 933, 399, 0.8F, DIM);
        List<String> lines = new ArrayList<>(log);
        if (data != null) {
            for (LocatorDataPayload.OffGrid o : data.offGrid()) {
                lines.add("OFF-GRID " + o.name() + " @ " + o.dimension().toUpperCase(Locale.ROOT));
            }
        }
        int shown = Math.min(11, lines.size());
        for (int i = 0; i < shown; i++) {
            String line = lines.get(lines.size() - shown + i);
            d.textFit(line, 723, 403 + i * 9.6F, 0.75F, 208, i == shown - 1 ? BRIGHT : MAIN);
        }
    }

    private void drawFooter(LocatorDraw d) {
        d.textFit(tr("help"), 22, 522, 0.8F, 690, DIM);
        int count = data == null ? 0 : data.contacts().size();
        int off = data == null ? 0 : data.offGrid().size();
        d.textR(tr("online", count, off), 938, 522, 0.8F, MAIN);
    }

    /** Строки развёртки, бегущая полоса и виньетка. */
    private void drawCrt(LocatorDraw d) {
        for (int y = 0; y < H; y += 3) d.rect(0, y, W, 1.0F, 0x30000000);
        float band = (float) ((now * 90.0) % (H + 80.0)) - 80.0F;
        d.gradientV(0, band, W, 40, 0x0033EE4F, 0x0E33EE4F);
        d.gradientV(0, band + 40, W, 40, 0x0E33EE4F, 0x0033EE4F);
        d.gradientV(0, 0, W, 60, 0x90000000, 0x00000000);
        d.gradientV(0, H - 60, W, 60, 0x00000000, 0x90000000);
        d.gradientH(0, 0, 70, H, 0x90000000, 0x00000000);
        d.gradientH(W - 70, 0, 70, H, 0x00000000, 0x90000000);
        float boot = (float) (now / 0.6);
        if (boot < 1.0F) { // включение: экран раскрывается из центральной полосы
            float open = boot * boot * H * 0.5F;
            d.rect(0, 0, W, H * 0.5F - open, 0xFF000000);
            d.rect(0, H * 0.5F + open, W, H * 0.5F - open, 0xFF000000);
            d.rect(0, H * 0.5F - open - 1, W, 2, BRIGHT);
            d.rect(0, H * 0.5F + open - 1, W, 2, BRIGHT);
        }
    }

    // ------------------------------------------------------------------ управление

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            float x = (float) (mouseX - offX) / k;
            float y = (float) (mouseY - offY) / k;
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit h = hits.get(i);
                if (x >= h.x && x < h.x + h.w && y >= h.y && y < h.y + h.h) {
                    h.action.run();
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0) {
            zoom(scrollY > 0 ? -1 : 1);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        switch (keyCode) {
            case GLFW.GLFW_KEY_EQUAL, GLFW.GLFW_KEY_KP_ADD -> zoom(1);
            case GLFW.GLFW_KEY_MINUS, GLFW.GLFW_KEY_KP_SUBTRACT -> zoom(-1);
            case GLFW.GLFW_KEY_TAB -> nextTarget();
            case GLFW.GLFW_KEY_SPACE -> toggleStandby();
            case GLFW.GLFW_KEY_N -> headingUp = !headingUp;
            default -> {
                return super.keyPressed(keyCode, scanCode, modifiers);
            }
        }
        return true;
    }
}
