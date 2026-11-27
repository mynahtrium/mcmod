package com.mynahtrium.directcombat.network;

import com.mynahtrium.directcombat.DirectCombat;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server → client: the mob {@code entityId} will strike you at (x, y) in your combat box. */
public record StrikeTelegraphPayload(int entityId, float x, float y, boolean counter) implements CustomPacketPayload {
    public static final Type<StrikeTelegraphPayload> TYPE = new Type<>(DirectCombat.id("strike_telegraph"));
    public static final StreamCodec<FriendlyByteBuf, StrikeTelegraphPayload> CODEC = CustomPacketPayload.codec(StrikeTelegraphPayload::write, StrikeTelegraphPayload::new);

    private StrikeTelegraphPayload(FriendlyByteBuf buf) {
        this(buf.readVarInt(), buf.readFloat(), buf.readFloat(), buf.readBoolean());
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeVarInt(entityId);
        buf.writeFloat(x);
        buf.writeFloat(y);
        buf.writeBoolean(counter);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
