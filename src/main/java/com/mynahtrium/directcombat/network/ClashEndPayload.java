package com.mynahtrium.directcombat.network;

import com.mynahtrium.directcombat.DirectCombat;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server → client: how the clash ended for this player. */
public record ClashEndPayload(int clashId, Outcome outcome) implements CustomPacketPayload {
    public enum Outcome { WON, WON_DISARM, LOST, DRAW }

    public static final Type<ClashEndPayload> TYPE = new Type<>(DirectCombat.id("clash_end"));
    public static final StreamCodec<FriendlyByteBuf, ClashEndPayload> CODEC = CustomPacketPayload.codec(ClashEndPayload::write, ClashEndPayload::new);

    private ClashEndPayload(FriendlyByteBuf buf) {
        this(buf.readVarInt(), buf.readEnum(Outcome.class));
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeVarInt(clashId);
        buf.writeEnum(outcome);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
