package net.throwndiscs.phantom;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.throwndiscs.network.PhantomStatePayload;

/** Что клиент знает о клинках: кто невидим и чей взмах сейчас играет. Клиентских классов здесь нет. */
public final class ClientPhantomState {
    public record Anim(int move, long start) {}

    public static final Set<Integer> VEILED = new HashSet<>();
    public static final Map<Integer, Anim> ANIMS = new HashMap<>();

    private ClientPhantomState() {}

    public static void accept(PhantomStatePayload payload, long now) {
        if (payload.kind() == PhantomStatePayload.VEIL) {
            if (payload.value() == 1) VEILED.add(payload.entityId());
            else VEILED.remove(payload.entityId());
        } else {
            ANIMS.put(payload.entityId(), new Anim(payload.value(), now));
        }
    }

    public static void clear() {
        VEILED.clear();
        ANIMS.clear();
    }
}
