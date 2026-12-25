package net.throwndiscs.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.throwndiscs.ThrownDiscs;

/** Клиент -> сервер: Shift+ЛКМ с Фантомными клинками (вызвать двойников). */
public record PhantomClonePayload() implements CustomPacketPayload {
    public static final Type<PhantomClonePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "phantom_clone"));
    public static final StreamCodec<ByteBuf, PhantomClonePayload> STREAM_CODEC =
            StreamCodec.unit(new PhantomClonePayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
