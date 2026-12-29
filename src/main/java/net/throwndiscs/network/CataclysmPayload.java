package net.throwndiscs.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.throwndiscs.ThrownDiscs;

/** "Раскол небес". Клиент -> сервер: просьба применить. Сервер -> клиент: начало (active) или обрыв анимации. */
public record CataclysmPayload(int entityId, float yaw, boolean active, int radius, BlockPos anchor)
        implements CustomPacketPayload {
    public static final Type<CataclysmPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "cataclysm"));
    public static final StreamCodec<ByteBuf, CataclysmPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, CataclysmPayload::entityId,
            ByteBufCodecs.FLOAT, CataclysmPayload::yaw,
            ByteBufCodecs.BOOL, CataclysmPayload::active,
            ByteBufCodecs.VAR_INT, CataclysmPayload::radius,
            BlockPos.STREAM_CODEC, CataclysmPayload::anchor,
            CataclysmPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
