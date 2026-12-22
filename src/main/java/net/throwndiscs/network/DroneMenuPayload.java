package net.throwndiscs.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.throwndiscs.ThrownDiscs;

/** Клиент -> сервер из меню пульта: action 0 - выбрать дрон номер typeIndex, action 1 - убрать выпущенный дрон. */
public record DroneMenuPayload(int action, int typeIndex) implements CustomPacketPayload {
    public static final Type<DroneMenuPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "drone_menu"));
    public static final StreamCodec<ByteBuf, DroneMenuPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, DroneMenuPayload::action,
            ByteBufCodecs.VAR_INT, DroneMenuPayload::typeIndex,
            DroneMenuPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
