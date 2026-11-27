package com.mynahtrium.directcombat.network;

import com.mynahtrium.directcombat.DirectCombat;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server → client: something happened to the player's swing or guard, so the client can react. */
public record CombatFeedbackPayload(Kind kind, int entityId) implements CustomPacketPayload {
    public enum Kind { MOB_BLOCKED, MOB_PARRIED, YOU_PARRIED, YOU_BLOCKED, YOUR_SHIELD_SPLIT, YOU_SPLIT_SHIELD }

    public static final Type<CombatFeedbackPayload> TYPE = new Type<>(DirectCombat.id("combat_feedback"));
    public static final StreamCodec<FriendlyByteBuf, CombatFeedbackPayload> CODEC = CustomPacketPayload.codec(CombatFeedbackPayload::write, CombatFeedbackPayload::new);

    private CombatFeedbackPayload(FriendlyByteBuf buf) {
        this(buf.readEnum(Kind.class), buf.readVarInt());
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeEnum(kind);
        buf.writeVarInt(entityId);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
