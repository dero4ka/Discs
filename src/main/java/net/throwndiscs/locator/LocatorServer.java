package net.throwndiscs.locator;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.throwndiscs.item.PlayerLocatorItem;
import net.throwndiscs.network.LocatorDataPayload;

/** Серверная часть локатора: отвечает только тому, кто держит локатор в руке, не чаще раза в MIN_INTERVAL тиков. */
public final class LocatorServer {
    /** Дальше этого расстояния (блоков, по горизонтали) игрок на локаторе не виден. */
    public static final double MAX_DISTANCE = 10000.0;
    /** false: эффект невидимости прячет игрока от локатора. Наблюдатели (spectator) скрыты всегда. */
    public static final boolean REVEAL_INVISIBLE = false;
    private static final int MIN_INTERVAL = 8;

    private static final Map<UUID, Integer> LAST_ANSWER = new HashMap<>();

    private LocatorServer() {
    }

    public static void handleRequest(ServerPlayer viewer) {
        if (!(viewer.getMainHandItem().getItem() instanceof PlayerLocatorItem)
                && !(viewer.getOffhandItem().getItem() instanceof PlayerLocatorItem)) {
            return;
        }
        int now = viewer.server.getTickCount();
        Integer last = LAST_ANSWER.get(viewer.getUUID());
        // now < last: сервер перезапускался в той же сессии игры, счётчик тиков начался заново
        if (last != null && now >= last && now - last < MIN_INTERVAL) return;
        LAST_ANSWER.put(viewer.getUUID(), now);

        List<LocatorDataPayload.Contact> contacts = new ArrayList<>();
        List<LocatorDataPayload.OffGrid> offGrid = new ArrayList<>();
        for (ServerPlayer other : viewer.server.getPlayerList().getPlayers()) {
            if (other == viewer || !other.isAlive() || other.isSpectator()) continue;
            if (!REVEAL_INVISIBLE && other.isInvisible()) continue;
            String name = other.getGameProfile().getName();
            if (other.level() != viewer.level()) {
                offGrid.add(new LocatorDataPayload.OffGrid(name, other.level().dimension().location().getPath()));
                continue;
            }
            double dx = other.getX() - viewer.getX();
            double dz = other.getZ() - viewer.getZ();
            if (dx * dx + dz * dz > MAX_DISTANCE * MAX_DISTANCE) continue;

            int flags = 0;
            if (other.isShiftKeyDown()) flags |= LocatorDataPayload.FLAG_SNEAKING;
            if (viewer.isAlliedTo(other)) flags |= LocatorDataPayload.FLAG_ALLY;
            if (other.isFallFlying()) flags |= LocatorDataPayload.FLAG_GLIDING;
            if (other.isPassenger()) flags |= LocatorDataPayload.FLAG_RIDING;
            if (other.isOnFire()) flags |= LocatorDataPayload.FLAG_BURNING;
            contacts.add(new LocatorDataPayload.Contact(other.getUUID(), name,
                    other.getX(), other.getY(), other.getZ(), other.getYRot(),
                    other.getHealth(), other.getMaxHealth(), other.getArmorValue(),
                    other.connection.latency(), flags));
        }
        PacketDistributor.sendToPlayer(viewer, new LocatorDataPayload(contacts, offGrid));
    }
}
