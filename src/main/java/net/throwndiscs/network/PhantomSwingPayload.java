package net.throwndiscs.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.throwndiscs.ThrownDiscs;

/** Клиент -> сервер: взмах Фантомными клинками (нужен и для ударов по воздуху). */
public record PhantomSwingPayload() implements CustomPacketPayload {
    public static final Type<PhantomSwingPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "phantom_swing"));
    public static final StreamCodec<ByteBuf, PhantomSwingPayload> STREAM_CODEC =
            StreamCodec.unit(new PhantomSwingPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
