package net.throwndiscs.dome;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Клиентская память о попаданиях в купола: по ней рендер рисует волны по сфере.
 * Класс намеренно не использует клиентских классов Minecraft, чтобы его можно было
 * безопасно упоминать из общего кода регистрации пакетов (в том числе на выделенном сервере).
 */
public final class ClientDomeState {
    /** Сколько тиков живёт волна от попадания. */
    public static final int HIT_TICKS = 24;

    public static final class Hit {
        public final float x, y, z;   // единичный вектор от центра купола к точке удара
        public final long startTick;

        Hit(float x, float y, float z, long startTick) {
            this.x = x; this.y = y; this.z = z; this.startTick = startTick;
        }
    }

    private static final Map<Integer, List<Hit>> HITS = new HashMap<>();

    /** id сущности -> игровое время, когда её купол погаснет. */
    private static final Map<Integer, Long> DOMES = new HashMap<>();

    private ClientDomeState() {}

    public static void sync(int entityId, int remaining, long gameTime) {
        if (remaining > 0) DOMES.put(entityId, gameTime + remaining);
        else DOMES.remove(entityId);
    }

    /** Сколько тиков куполу осталось жить (0 - купола нет). */
    public static int remaining(int entityId, long gameTime) {
        Long end = DOMES.get(entityId);
        if (end == null) return 0;
        long left = end - gameTime;
        if (left <= 0 || left > DomeEvents.DURATION_TICKS + 20) {   // истёк или остался от другого мира
            DOMES.remove(entityId);
            return 0;
        }
        return (int) left;
    }

    public static void addHit(int entityId, float x, float y, float z, long gameTime) {
        List<Hit> list = HITS.computeIfAbsent(entityId, k -> new ArrayList<>());
        list.removeIf(h -> gameTime - h.startTick > HIT_TICKS);
        if (list.size() >= 8) list.remove(0);
        list.add(new Hit(x, y, z, gameTime));
    }

    /** Актуальные попадания для сущности (пустой список, если их нет). */
    public static List<Hit> hits(int entityId) {
        List<Hit> list = HITS.get(entityId);
        return list == null ? List.of() : list;
    }

    /** Время последнего попадания (для общей вспышки купола) или Long.MIN_VALUE. */
    public static long lastHit(int entityId) {
        long last = Long.MIN_VALUE;
        for (Hit h : hits(entityId)) last = Math.max(last, h.startTick);
        return last;
    }

    public static void clear() {
        HITS.clear();
        DOMES.clear();
    }
}
