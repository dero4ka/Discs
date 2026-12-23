package net.throwndiscs.staff;

import java.util.HashMap;
import java.util.Map;

/** Кто сейчас стреляет лучом (без клиентских классов, безопасно для сервера). */
public final class ClientBeamState {
    public static final Map<Integer, Long> ACTIVE = new HashMap<>(); // id игрока -> до какого тика рисовать

    private ClientBeamState() {
    }
}
