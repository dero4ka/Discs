package net.throwndiscs.staff;

import java.util.HashMap;
import java.util.Map;

/** Кто сейчас применяет "Раскол небес" (без клиентских классов, как ClientBeamState). */
public final class ClientCataclysmState {
    public record Cast(long start, float yaw) {
    }

    public static final Map<Integer, Cast> ACTIVE = new HashMap<>();

    private ClientCataclysmState() {
    }
}
