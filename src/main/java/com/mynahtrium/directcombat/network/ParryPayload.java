package com.mynahtrium.directcombat.network;

import com.mynahtrium.directcombat.DirectCombat;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server → nearby clients: a perfect parry stopped time around (x, y, z). */
public record ParryPayload(double x, double y, double z, float radius, int freezeTicks, int parrierId, boolean shield)
        implements CustomPacketPayload {
    public static final Type<ParryPayload> TYPE = new Type<>(DirectCombat.id("parry"));
    public static final StreamCodec<FriendlyByteBuf, ParryPayload> CODEC = CustomPacketPayload.codec(ParryPayload::write, ParryPayload::new);

    private ParryPayload(FriendlyByteBuf buf) {
        this(buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean());
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeDouble(x);
        buf.writeDouble(y);
        buf.writeDouble(z);
        buf.writeFloat(radius);
        buf.writeVarInt(freezeTicks);
        buf.writeVarInt(parrierId);
        buf.writeBoolean(shield);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
