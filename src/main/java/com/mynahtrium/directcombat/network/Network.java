package com.mynahtrium.directcombat.network;

import com.mynahtrium.directcombat.client.ClientPacketHandlers;
import com.mynahtrium.directcombat.combat.Clash;
import com.mynahtrium.directcombat.combat.ServerCombat;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class Network {
    private Network() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(MeleeHitPayload.TYPE, MeleeHitPayload.CODEC,
                (payload, ctx) -> ctx.enqueueWork(() -> ServerCombat.onMeleeHit(payload, ctx.player())));
        registrar.playToServer(ArmStatePayload.TYPE, ArmStatePayload.CODEC,
                (payload, ctx) -> ctx.enqueueWork(() -> ServerCombat.onArmState(payload, ctx.player())));
        registrar.playToServer(ClashStepPayload.TYPE, ClashStepPayload.CODEC,
                (payload, ctx) -> ctx.enqueueWork(() -> Clash.onStep(payload, ctx.player())));
        // Client handlers sit behind lambdas so the client classes only load when a packet arrives.
        registrar.playToClient(StrikeTelegraphPayload.TYPE, StrikeTelegraphPayload.CODEC,
                (payload, ctx) -> ctx.enqueueWork(() -> ClientPacketHandlers.onTelegraph(payload)));
        registrar.playToClient(CombatFeedbackPayload.TYPE, CombatFeedbackPayload.CODEC,
                (payload, ctx) -> ctx.enqueueWork(() -> ClientPacketHandlers.onFeedback(payload)));
        registrar.playToClient(ClashStartPayload.TYPE, ClashStartPayload.CODEC,
                (payload, ctx) -> ctx.enqueueWork(() -> ClientPacketHandlers.onClashStart(payload)));
        registrar.playToClient(ClashEndPayload.TYPE, ClashEndPayload.CODEC,
                (payload, ctx) -> ctx.enqueueWork(() -> ClientPacketHandlers.onClashEnd(payload)));
        registrar.playToClient(ParryPayload.TYPE, ParryPayload.CODEC,
                (payload, ctx) -> ctx.enqueueWork(() -> ClientPacketHandlers.onParry(payload)));
    }
}
