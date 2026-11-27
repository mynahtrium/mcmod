package com.mynahtrium.directcombat.client;

import com.mynahtrium.directcombat.network.ClashEndPayload;
import com.mynahtrium.directcombat.network.ClashStartPayload;
import com.mynahtrium.directcombat.network.CombatFeedbackPayload;
import com.mynahtrium.directcombat.network.ParryPayload;
import com.mynahtrium.directcombat.network.StrikeTelegraphPayload;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public final class ClientPacketHandlers {
    /** Incoming strikes by attacking entity id. */
    public static final Int2ObjectMap<Telegraph> TELEGRAPHS = new Int2ObjectOpenHashMap<>();

    public record Telegraph(float x, float y, boolean counter, long receivedAt) {}

    private ClientPacketHandlers() {}

    public static void onTelegraph(StrikeTelegraphPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        TELEGRAPHS.put(payload.entityId(), new Telegraph(payload.x(), payload.y(), payload.counter(), mc.level.getGameTime()));
    }

    public static void onFeedback(CombatFeedbackPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        String key = switch (payload.kind()) {
            case MOB_BLOCKED -> {
                ClientCombat.WEAPON.bounce(0.7f);
                yield "message.directcombat.blocked";
            }
            case MOB_PARRIED -> {
                ClientCombat.WEAPON.bounce(0.9f);
                yield "message.directcombat.parried";
            }
            case YOU_PARRIED -> {
                ClientCombat.WEAPON.bounce(0.4f);
                yield "message.directcombat.you_parried";
            }
            case YOU_BLOCKED -> {
                ClientCombat.SHIELD.jolt(0f, -2.5f);
                yield null;
            }
            case YOUR_SHIELD_SPLIT -> "message.directcombat.your_shield_split";
            case YOU_SPLIT_SHIELD -> "message.directcombat.you_split_shield";
        };
        if (key != null) mc.player.displayClientMessage(Component.translatable(key), true);
    }

    public static void onClashStart(ClashStartPayload payload) {
        TELEGRAPHS.remove(payload.opponentId());
        ClientClash.onStart(payload);
    }

    public static void onClashEnd(ClashEndPayload payload) {
        ClientClash.onEnd(payload);
    }

    public static void onParry(ParryPayload payload) {
        ParryEffects.onParry(payload);
    }

    public static void clear() {
        TELEGRAPHS.clear();
        ParryEffects.reset();
    }
}
