package net.throwndiscs.network;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.throwndiscs.ThrownDiscs;

/** Сервер -> клиент: игроки в этом измерении (contacts) и имена тех, кто в других (offGrid). */
public record LocatorDataPayload(List<Contact> contacts, List<OffGrid> offGrid) implements CustomPacketPayload {
    public static final int FLAG_SNEAKING = 1;
    public static final int FLAG_ALLY = 2;
    public static final int FLAG_GLIDING = 4;
    public static final int FLAG_RIDING = 8;
    public static final int FLAG_BURNING = 16;

    public record Contact(UUID id, String name, double x, double y, double z, float yaw,
                          float health, float maxHealth, int armor, int ping, int flags) {
        public boolean has(int flag) {
            return (flags & flag) != 0;
        }
    }

    public record OffGrid(String name, String dimension) {
    }

    public static final Type<LocatorDataPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "locator_data"));

    public static final StreamCodec<FriendlyByteBuf, LocatorDataPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.contacts.size());
                for (Contact c : p.contacts) {
                    buf.writeUUID(c.id);
                    buf.writeUtf(c.name);
                    buf.writeDouble(c.x);
                    buf.writeDouble(c.y);
                    buf.writeDouble(c.z);
                    buf.writeFloat(c.yaw);
                    buf.writeFloat(c.health);
                    buf.writeFloat(c.maxHealth);
                    buf.writeVarInt(c.armor);
                    buf.writeVarInt(c.ping);
                    buf.writeVarInt(c.flags);
                }
                buf.writeVarInt(p.offGrid.size());
                for (OffGrid o : p.offGrid) {
                    buf.writeUtf(o.name);
                    buf.writeUtf(o.dimension);
                }
            },
            buf -> {
                int n = buf.readVarInt();
                List<Contact> contacts = new ArrayList<>();
                for (int i = 0; i < n; i++) {
                    contacts.add(new Contact(buf.readUUID(), buf.readUtf(),
                            buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(),
                            buf.readFloat(), buf.readFloat(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));
                }
                int m = buf.readVarInt();
                List<OffGrid> offGrid = new ArrayList<>();
                for (int i = 0; i < m; i++) {
                    offGrid.add(new OffGrid(buf.readUtf(), buf.readUtf()));
                }
                return new LocatorDataPayload(contacts, offGrid);
            });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
