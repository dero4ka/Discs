package net.throwndiscs.staff;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.throwndiscs.network.CataclysmPayload;

/** Идущие расколы и оставшиеся после них небеса (без клиентских классов). */
public final class ClientCataclysmState {
    /** Небо держится ещё 20 секунд после конца анимации. */
    public static final int SKY_AFTER = 20 * 20;

    public record Cast(long start, float yaw, int radius) {
    }

    public record Sky(Level level, long start, BlockPos anchor, int radius, int caster) {
    }

    public static final Map<Integer, Cast> ACTIVE = new HashMap<>();
    public static final List<Sky> SKIES = new ArrayList<>();

    private ClientCataclysmState() {
    }

    public static void accept(CataclysmPayload p, Level level) {
        long now = level.getGameTime();
        if (p.active()) {
            ACTIVE.put(p.entityId(), new Cast(now, p.yaw(), p.radius()));
            if (SKIES.size() >= 4) SKIES.remove(0);
            SKIES.add(new Sky(level, now, p.anchor(), p.radius(), p.entityId()));
        } else {
            ACTIVE.remove(p.entityId());
            // прервали до появления разлома - неба не будет
            SKIES.removeIf(s -> s.caster() == p.entityId() && now - s.start() < StaffCataclysm.PILLAR);
        }
    }
}
