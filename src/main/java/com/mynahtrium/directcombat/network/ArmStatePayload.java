package com.mynahtrium.directcombat.network;

import com.mynahtrium.directcombat.DirectCombat;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.Mth;

/**
 * Client → server, sent whenever it changes (at most once a tick): where the player's weapon and
 * shield are in the combat box, how fast the weapon moves, and how far the bow is drawn.
 */
public record ArmStatePayload(boolean stance, boolean attacking, float weaponX, float weaponY, float weaponSpeed,
                              float shieldX, float shieldY, float bowDraw) implements CustomPacketPayload {
    public static final Type<ArmStatePayload> TYPE = new Type<>(DirectCombat.id("arm_state"));
    public static final StreamCodec<FriendlyByteBuf, ArmStatePayload> CODEC = CustomPacketPayload.codec(ArmStatePayload::write, ArmStatePayload::new);
    public static final ArmStatePayload IDLE = new ArmStatePayload(false, false, 0.45f, -0.35f, 0f, 0f, 0f, 0f);

    private ArmStatePayload(FriendlyByteBuf buf) {
        this(buf.readBoolean(), buf.readBoolean(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                buf.readFloat(), buf.readFloat(), buf.readFloat());
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeBoolean(stance);
        buf.writeBoolean(attacking);
        buf.writeFloat(weaponX);
        buf.writeFloat(weaponY);
        buf.writeFloat(weaponSpeed);
        buf.writeFloat(shieldX);
        buf.writeFloat(shieldY);
        buf.writeFloat(bowDraw);
    }

    /** Clamp everything a client sends to sane ranges. */
    public ArmStatePayload sanitized() {
        return new ArmStatePayload(stance, attacking,
                clamp(weaponX, 1f), clamp(weaponY, 1f), Mth.clamp(finite(weaponSpeed), 0f, 40f),
                clamp(shieldX, 1f), clamp(shieldY, 1f), Mth.clamp(finite(bowDraw), 0f, 1f));
    }

    private static float finite(float f) {
        return Float.isFinite(f) ? f : 0f;
    }

    private static float clamp(float f, float max) {
        return Mth.clamp(finite(f), -max, max);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
