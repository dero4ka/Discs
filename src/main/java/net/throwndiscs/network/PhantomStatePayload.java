package net.throwndiscs.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.throwndiscs.ThrownDiscs;

/** Сервер -> клиент: невидимость клинков (VEIL, value 0/1) или взмах (SWING, value - номер приёма). */
public record PhantomStatePayload(int entityId, int kind, int value) implements CustomPacketPayload {
    public static final int VEIL = 0;
    public static final int SWING = 1;

    public static final Type<PhantomStatePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "phantom_state"));
    public static final StreamCodec<ByteBuf, PhantomStatePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, PhantomStatePayload::entityId,
            ByteBufCodecs.VAR_INT, PhantomStatePayload::kind,
            ByteBufCodecs.VAR_INT, PhantomStatePayload::value,
            PhantomStatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
