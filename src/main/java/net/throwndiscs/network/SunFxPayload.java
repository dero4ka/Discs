package net.throwndiscs.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.throwndiscs.ThrownDiscs;

/** Сервер -> клиент: нарисовать эффект. kind - номер способности, (x,y,z) - начало или цель, (x2,y2,z2) - конец луча. */
public record SunFxPayload(int kind, int entityId, int duration,
                           double x, double y, double z, double x2, double y2, double z2)
        implements CustomPacketPayload {
    public static final Type<SunFxPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "sun_fx"));

    public static final StreamCodec<FriendlyByteBuf, SunFxPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.kind);
                buf.writeVarInt(p.entityId);
                buf.writeVarInt(p.duration);
                buf.writeDouble(p.x);
                buf.writeDouble(p.y);
                buf.writeDouble(p.z);
                buf.writeDouble(p.x2);
                buf.writeDouble(p.y2);
                buf.writeDouble(p.z2);
            },
            buf -> new SunFxPayload(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                    buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readDouble(), buf.readDouble(), buf.readDouble()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
