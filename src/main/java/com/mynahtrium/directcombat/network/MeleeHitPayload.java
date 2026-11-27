package com.mynahtrium.directcombat.network;

import com.mynahtrium.directcombat.DirectCombat;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client → server: the player's weapon swept across an entity.
 * Speed is in combat-box units per second; dir is the unit swing direction; tip is where the weapon was.
 */
public record MeleeHitPayload(int targetId, float speed, float dirX, float dirY, float tipX, float tipY) implements CustomPacketPayload {
    public static final Type<MeleeHitPayload> TYPE = new Type<>(DirectCombat.id("melee_hit"));
    public static final StreamCodec<FriendlyByteBuf, MeleeHitPayload> CODEC = CustomPacketPayload.codec(MeleeHitPayload::write, MeleeHitPayload::new);

    private MeleeHitPayload(FriendlyByteBuf buf) {
        this(buf.readVarInt(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat());
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeVarInt(targetId);
        buf.writeFloat(speed);
        buf.writeFloat(dirX);
        buf.writeFloat(dirY);
        buf.writeFloat(tipX);
        buf.writeFloat(tipY);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
