package net.throwndiscs.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.throwndiscs.ThrownDiscs;

/** Клиент -> сервер: игрок нажал Shift+ПКМ пустой рукой (притянуться к своему диску). */
public record GrapplePayload() implements CustomPacketPayload {
    public static final Type<GrapplePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "grapple"));
    public static final StreamCodec<ByteBuf, GrapplePayload> STREAM_CODEC = StreamCodec.unit(new GrapplePayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
