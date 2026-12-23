package net.throwndiscs.locator;

import net.throwndiscs.network.LocatorDataPayload;

/** Последний ответ сервера. Без клиентских классов: на него можно ссылаться из ModNetwork. */
public final class ClientLocatorState {
    private static LocatorDataPayload latest;
    private static int version;

    private ClientLocatorState() {
    }

    public static void accept(LocatorDataPayload payload) {
        latest = payload;
        version++;
    }

    public static LocatorDataPayload latest() {
        return latest;
    }

    public static int version() {
        return version;
    }

    public static void clear() {
        latest = null;
    }
}
