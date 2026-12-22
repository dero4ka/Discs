package net.throwndiscs.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.throwndiscs.ThrownDiscs;

/** Сервер -> клиенты рядом: у сущности купол ещё на remaining тиков (0 - погас). */
public record DomeSyncPayload(int entityId, int remaining) implements CustomPacketPayload {
    public static final Type<DomeSyncPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "dome_sync"));
    public static final StreamCodec<ByteBuf, DomeSyncPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, DomeSyncPayload::entityId,
            ByteBufCodecs.VAR_INT, DomeSyncPayload::remaining,
            DomeSyncPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
