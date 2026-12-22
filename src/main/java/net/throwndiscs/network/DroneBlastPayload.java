package net.throwndiscs.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.throwndiscs.ThrownDiscs;

/** Сервер -> игроки рядом: дрон взорвался в точке (x, y, z), power - сила тряски камеры (1 = обычная). */
public record DroneBlastPayload(float x, float y, float z, float power) implements CustomPacketPayload {
    public static final Type<DroneBlastPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "drone_blast"));
    public static final StreamCodec<ByteBuf, DroneBlastPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, DroneBlastPayload::x,
            ByteBufCodecs.FLOAT, DroneBlastPayload::y,
            ByteBufCodecs.FLOAT, DroneBlastPayload::z,
            ByteBufCodecs.FLOAT, DroneBlastPayload::power,
            DroneBlastPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
