package net.throwndiscs.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.throwndiscs.ThrownDiscs;

public record StaffBeamPayload(int entityId) implements CustomPacketPayload {
    public static final Type<StaffBeamPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "staff_beam"));
    public static final StreamCodec<ByteBuf, StaffBeamPayload> STREAM_CODEC =
            ByteBufCodecs.VAR_INT.map(StaffBeamPayload::new, StaffBeamPayload::entityId);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
