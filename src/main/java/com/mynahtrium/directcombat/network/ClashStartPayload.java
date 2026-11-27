package com.mynahtrium.directcombat.network;

import com.mynahtrium.directcombat.DirectCombat;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server → client: blades locked with {@code opponentId} at (x, y) in the combat box.
 * Push the weapon in each of {@code directions} in turn (0 = right, counter-clockwise in 45° steps),
 * each within its {@code durations} (ticks), while the opponent shoves back with {@code resistance}.
 */
public record ClashStartPayload(int clashId, int opponentId, float x, float y, float resistance,
                                byte[] directions, int[] durations) implements CustomPacketPayload {
    public static final Type<ClashStartPayload> TYPE = new Type<>(DirectCombat.id("clash_start"));
    public static final StreamCodec<FriendlyByteBuf, ClashStartPayload> CODEC = CustomPacketPayload.codec(ClashStartPayload::write, ClashStartPayload::read);

    private static ClashStartPayload read(FriendlyByteBuf buf) {
        int id = buf.readVarInt(), opponent = buf.readVarInt();
        float x = buf.readFloat(), y = buf.readFloat(), resistance = buf.readFloat();
        int n = Math.min(buf.readVarInt(), 8);
        byte[] dirs = new byte[n];
        int[] durs = new int[n];
        for (int i = 0; i < n; i++) {
            dirs[i] = buf.readByte();
            durs[i] = buf.readVarInt();
        }
        return new ClashStartPayload(id, opponent, x, y, resistance, dirs, durs);
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeVarInt(clashId);
        buf.writeVarInt(opponentId);
        buf.writeFloat(x);
        buf.writeFloat(y);
        buf.writeFloat(resistance);
        buf.writeVarInt(directions.length);
        for (int i = 0; i < directions.length; i++) {
            buf.writeByte(directions[i]);
            buf.writeVarInt(durations[i]);
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
