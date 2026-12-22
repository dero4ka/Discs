package net.throwndiscs.sun;

import java.util.ArrayList;
import java.util.List;
import net.throwndiscs.network.SunFxPayload;

/** Активные эффекты Благословения на клиенте. Клиентских классов здесь нет, чтобы не ломать сервер. */
public final class ClientSunState {
    public record Fx(SunFxPayload data, long start) {}

    private static final List<Fx> FX = new ArrayList<>();

    private ClientSunState() {}

    public static void add(SunFxPayload data, long now) {
        FX.add(new Fx(data, now));
    }

    /** Живые эффекты; отыгравшие (и оставшиеся от другого мира) удаляются. */
    public static List<Fx> active(long now) {
        FX.removeIf(f -> now < f.start || now - f.start >= f.data.duration());
        return FX;
    }
}
