package net.throwndiscs.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.throwndiscs.ThrownDiscs;

/**
 * Клиент -> сервер, каждый тик, пока игрок пилотирует дрон: куда лететь (вперёд/вбок/вверх от -1 до 1),
 * куда смотрит камера (курс и наклон) и флаги: 1 - подрыв (ЛКМ), 2 - выйти из управления.
 */
public record DroneInputPayload(float forward, float strafe, float vertical, float yaw, float pitch, byte flags)
        implements CustomPacketPayload {
    public static final Type<DroneInputPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "drone_input"));
    public static final StreamCodec<ByteBuf, DroneInputPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public DroneInputPayload decode(ByteBuf buf) {
            return new DroneInputPayload(buf.readFloat(), buf.readFloat(), buf.readFloat(),
                    buf.readFloat(), buf.readFloat(), buf.readByte());
        }

        @Override
        public void encode(ByteBuf buf, DroneInputPayload p) {
            buf.writeFloat(p.forward());
            buf.writeFloat(p.strafe());
            buf.writeFloat(p.vertical());
            buf.writeFloat(p.yaw());
            buf.writeFloat(p.pitch());
            buf.writeByte(p.flags());
        }
    };

    public static final int FLAG_DETONATE = 1;
    public static final int FLAG_EXIT = 2;

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
