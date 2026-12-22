package net.throwndiscs.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.throwndiscs.ThrownDiscs;

/** Клиент -> сервер из окна Посоха Короля: action 0 - сохранить команду (command), action 1 - вынуть блок. */
public record StaffCommandPayload(int action, String command) implements CustomPacketPayload {
    public static final Type<StaffCommandPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "staff_command"));
    public static final StreamCodec<ByteBuf, StaffCommandPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, StaffCommandPayload::action,
            ByteBufCodecs.STRING_UTF8, StaffCommandPayload::command,
            StaffCommandPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
