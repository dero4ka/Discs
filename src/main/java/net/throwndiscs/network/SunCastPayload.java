package net.throwndiscs.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.throwndiscs.ThrownDiscs;

/** Клиент -> сервер: нажата ЛКМ с Благословением в руке (Shift сервер видит сам). */
public record SunCastPayload(int button) implements CustomPacketPayload {
    public static final Type<SunCastPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "sun_cast"));
    public static final StreamCodec<ByteBuf, SunCastPayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, SunCastPayload::button, SunCastPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
