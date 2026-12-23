package net.throwndiscs.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.throwndiscs.ThrownDiscs;

public record StaffBeamInputPayload() implements CustomPacketPayload {
    public static final Type<StaffBeamInputPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "staff_beam_input"));
    public static final StreamCodec<ByteBuf, StaffBeamInputPayload> STREAM_CODEC =
            StreamCodec.unit(new StaffBeamInputPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
