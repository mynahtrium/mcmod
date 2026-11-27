package com.mynahtrium.directcombat.client;

import com.mynahtrium.directcombat.config.DCClientConfig;
import com.mynahtrium.directcombat.network.ParryPayload;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Client side of a perfect parry: a short white flash, then nearby entities hold still while time is stopped. */
public final class ParryEffects {
    private static final float FLASH_ALPHA = 0.9f;
    private static final long FLASH_HOLD_MS = 60;
    private static final long FLASH_FADE_MS = 140;

    private static Vec3 center = Vec3.ZERO;
    private static double radiusSq;
    private static int freezeTicksLeft;
    private static long flashStart = -1;

    private ParryEffects() {}

    public static void onParry(ParryPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        center = new Vec3(payload.x(), payload.y(), payload.z());
        radiusSq = (double) payload.radius() * payload.radius();
        freezeTicksLeft = payload.freezeTicks();
        if (DCClientConfig.PARRY_FLASH.get()) flashStart = Util.getMillis();
        if (payload.parrierId() == mc.player.getId()) {
            if (payload.shield()) ClientCombat.SHIELD.jolt(0f, -1.5f);
            else ClientCombat.WEAPON.bounce(0.3f);
            mc.player.displayClientMessage(Component.translatable("message.directcombat.perfect_parry"), true);
        }
    }

    /** Whether this entity's client tick is skipped: it stands still while time is stopped. */
    public static boolean frozen(Entity entity) {
        return freezeTicksLeft > 0 && !(entity instanceof Player) && entity.distanceToSqr(center) <= radiusSq;
    }

    public static void onClientTickEnd() {
        if (freezeTicksLeft > 0) freezeTicksLeft--;
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        if (flashStart < 0) return;
        long t = Util.getMillis() - flashStart;
        float alpha = t < FLASH_HOLD_MS ? FLASH_ALPHA : FLASH_ALPHA * (1f - (t - FLASH_HOLD_MS) / (float) FLASH_FADE_MS);
        if (alpha <= 0f) {
            flashStart = -1;
            return;
        }
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), (Math.round(alpha * 255) << 24) | 0xFFFFFF);
    }

    public static void reset() {
        freezeTicksLeft = 0;
        flashStart = -1;
    }
}
