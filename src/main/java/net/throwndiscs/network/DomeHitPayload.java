package net.throwndiscs.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.throwndiscs.ThrownDiscs;

/** Сервер -> клиенты рядом: в купол сущности entityId попали с направления (dx, dy, dz) - запустить волну по сфере. */
public record DomeHitPayload(int entityId, float dx, float dy, float dz) implements CustomPacketPayload {
    public static final Type<DomeHitPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "dome_hit"));
    public static final StreamCodec<ByteBuf, DomeHitPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, DomeHitPayload::entityId,
            ByteBufCodecs.FLOAT, DomeHitPayload::dx,
            ByteBufCodecs.FLOAT, DomeHitPayload::dy,
            ByteBufCodecs.FLOAT, DomeHitPayload::dz,
            DomeHitPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
