package com.mynahtrium.directcombat.network;

import com.mynahtrium.directcombat.DirectCombat;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client → server: the player finished (or botched) one step of a clash. */
public record ClashStepPayload(int clashId, int step, boolean success, float timeLeft) implements CustomPacketPayload {
    public static final Type<ClashStepPayload> TYPE = new Type<>(DirectCombat.id("clash_step"));
    public static final StreamCodec<FriendlyByteBuf, ClashStepPayload> CODEC = CustomPacketPayload.codec(ClashStepPayload::write, ClashStepPayload::new);

    private ClashStepPayload(FriendlyByteBuf buf) {
        this(buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readFloat());
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeVarInt(clashId);
        buf.writeVarInt(step);
        buf.writeBoolean(success);
        buf.writeFloat(timeLeft);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
