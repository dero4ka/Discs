package net.throwndiscs.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.throwndiscs.ThrownDiscs;

/** Сервер -> пилот: управление дроном droneId включено (active) или закончилось. flightTicks - заряд батареи при старте. */
public record DroneStatePayload(boolean active, int droneId, int flightTicks) implements CustomPacketPayload {
    public static final Type<DroneStatePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "drone_state"));
    public static final StreamCodec<ByteBuf, DroneStatePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, DroneStatePayload::active,
            ByteBufCodecs.VAR_INT, DroneStatePayload::droneId,
            ByteBufCodecs.VAR_INT, DroneStatePayload::flightTicks,
            DroneStatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
