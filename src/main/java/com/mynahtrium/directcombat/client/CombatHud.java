package com.mynahtrium.directcombat.client;

import com.mynahtrium.directcombat.combat.ServerCombat;
import com.mynahtrium.directcombat.combat.WeaponProfile;
import com.mynahtrium.directcombat.config.DCClientConfig;
import com.mynahtrium.directcombat.config.DCConfig;
import com.mynahtrium.directcombat.item.BrokenShieldItem;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.Iterator;

/** Replaces the crosshair while fighting: weapon tip, shield guard, bow landing point, incoming strikes. */
public final class CombatHud {
    private static final int TELEGRAPH_LIFETIME = 100;

    private CombatHud() {}

    public static boolean shouldReplaceCrosshair() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.options.getCameraType().isFirstPerson() && ClientCombat.hudActive();
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.options.hideGui || !shouldReplaceCrosshair()) return;
        float partial = delta.getGameTimeDeltaPartialTick(true);
        int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
        int half = Math.round(CombatView.boxHalfSize());

        corners(g, cx - half, cy - half, cx + half, cy + half, 6, 0x40FFFFFF);
        g.fill(cx, cy, cx + 1, cy + 1, 0x90FFFFFF);

        if (ClientClash.active()) {
            renderClash(g, mc, cx, cy, half);
            return;
        }
        if (ClientCombat.bowDrawing()) {
            renderBow(g, mc, player, partial, cx, cy, half);
        } else {
            if (ClientCombat.inStance()) {
                float[] tip = CombatView.boxToScreen(ClientCombat.WEAPON.x, ClientCombat.WEAPON.y);
                boolean swinging = ClientCombat.weaponHeld() && ClientCombat.WEAPON.speed() >= ServerCombat.MIN_SWING_SPEED;
                cross(g, Math.round(tip[0]), Math.round(tip[1]), 4, swinging ? 0xFFFF5040 : 0xFFFFFFFF);
                float charge = player.getAttackStrengthScale(0f);
                if (charge < 1f) {
                    int x = Math.round(tip[0]) - 8, y = Math.round(tip[1]) + 7;
                    g.fill(x, y, x + 16, y + 2, 0x80000000);
                    g.fill(x, y, x + Math.round(16 * charge), y + 2, 0xFFDDDDDD);
                }
            }
            ItemStack guard = ClientCombat.shieldRaised() ? player.getUseItem() : findShield(player);
            if (!guard.isEmpty()) {
                boolean raised = ClientCombat.shieldRaised();
                double coverage = guard.getItem() instanceof BrokenShieldItem ? DCConfig.BROKEN_SHIELD_COVERAGE.get() : DCConfig.SHIELD_COVERAGE.get();
                int r = (int) Math.round(coverage * half);
                float[] s = CombatView.boxToScreen(ClientCombat.SHIELD.x, ClientCombat.SHIELD.y);
                int sx = Math.round(s[0]), sy = Math.round(s[1]);
                if (raised) g.fill(sx - r, sy - r, sx + r, sy + r, 0x1A80B0FF);
                g.renderOutline(sx - r, sy - r, r * 2, r * 2, raised ? 0xC080B0FF : 0x3080B0FF);
            }
        }

        if (DCClientConfig.SHOW_TELEGRAPHS.get()) renderTelegraphs(g, mc, player);
    }

    private static void renderBow(GuiGraphics g, Minecraft mc, LocalPlayer player, float partial, int cx, int cy, int half) {
        float draw = ClientCombat.bowDraw;
        float power = BowItem.getPowerForTime(ServerCombat.chargeForDraw(draw));
        if (draw >= 0.08f) {
            Camera camera = mc.gameRenderer.getMainCamera();
            Vec3 impact = CombatView.predictArrowImpact(player, power, partial);
            float[] s = CombatView.project(camera, impact);
            if (s != null) {
                int color = draw >= 1f ? 0xFFFFD040 : 0xFFFFFFFF;
                cross(g, Math.round(s[0]), Math.round(s[1]), 4, color);
                g.fill(Math.round(s[0]), Math.round(s[1]), Math.round(s[0]) + 1, Math.round(s[1]) + 1, 0xFFFF3030);
            }
        }
        // Draw meter beside the crosshair.
        int x = cx + half + 6, top = cy - half / 2, h = half;
        g.fill(x, top, x + 3, top + h, 0x80000000);
        int filled = Math.round(h * draw);
        g.fill(x, top + h - filled, x + 3, top + h, draw >= 1f ? 0xFFFFD040 : 0xFFE0E0E0);
        if (draw < 0.08f) {
            Component hint = Component.translatable(mc.options.keyAttack.isDown() ? "hud.directcombat.pull_back" : "hud.directcombat.hold_both");
            g.drawCenteredString(mc.font, hint, cx, cy + half + 6, 0xFFE0E0E0);
        }
    }

    private static void renderClash(GuiGraphics g, Minecraft mc, int cx, int cy, int half) {
        float[] tip = CombatView.boxToScreen(ClientCombat.WEAPON.x, ClientCombat.WEAPON.y);
        cross(g, Math.round(tip[0]), Math.round(tip[1]), 5, 0xFFFFB040);
        g.drawCenteredString(mc.font, Component.translatable("hud.directcombat.clash"), cx, cy - half - 12, 0xFFFFB040);

        float[] dir = ClientClash.currentDirection();
        if (dir != null) {
            // Arrow from the centre: brightens as the push gets there.
            int len = Math.round(half * 0.55f);
            float progress = ClientClash.pushProgress();
            for (int i = 0; i <= len; i += 2) {
                int x = cx + Math.round(dir[0] * i), y = cy - Math.round(dir[1] * i);
                boolean reached = i <= len * progress;
                g.fill(x - 1, y - 1, x + 2, y + 2, reached ? 0xFFFFE080 : 0xA0FFFFFF);
            }
            diamond(g, cx + Math.round(dir[0] * len), cy - Math.round(dir[1] * len), 5, 0xFFFFB040);

            // Time left for this push.
            int w = half * 2, left = cx - half, y = cy + half + 6;
            float time = ClientClash.timeLeft();
            g.fill(left, y, left + w, y + 3, 0x80000000);
            g.fill(left, y, left + Math.round(w * time), y + 3, time > 0.4f ? 0xFFFFE080 : 0xFFFF4030);
        }
        // One pip per push.
        int n = ClientClash.steps();
        for (int i = 0; i < n; i++) {
            int x = cx - (n - 1) * 5 + i * 10, y = cy + half + 14;
            int color = i < ClientClash.step() ? 0xFFFFE080 : i == ClientClash.step() ? 0xFFFFFFFF : 0x60FFFFFF;
            g.fill(x - 2, y - 2, x + 2, y + 2, color);
        }
    }

    private static void renderTelegraphs(GuiGraphics g, Minecraft mc, LocalPlayer player) {
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        Iterator<Int2ObjectMap.Entry<ClientPacketHandlers.Telegraph>> it = ClientPacketHandlers.TELEGRAPHS.int2ObjectEntrySet().iterator();
        while (it.hasNext()) {
            Int2ObjectMap.Entry<ClientPacketHandlers.Telegraph> entry = it.next();
            ClientPacketHandlers.Telegraph t = entry.getValue();
            Entity attacker = mc.level.getEntity(entry.getIntKey());
            if (attacker == null || !attacker.isAlive() || now - t.receivedAt() > TELEGRAPH_LIFETIME || now < t.receivedAt()) {
                it.remove();
                continue;
            }
            double dist = attacker.distanceTo(player);
            if (dist > 8.0) continue;
            float[] s = CombatView.boxToScreen(t.x(), t.y());
            int x = Math.round(s[0]), y = Math.round(s[1]);
            float closeness = (float) Mth.clamp(1.0 - (dist - 1.5) / 6.5, 0.25, 1.0);
            float pulse = 0.65f + 0.35f * Mth.sin((now + mc.getTimer().getGameTimeDeltaPartialTick(false)) * 0.6f);
            int alpha = Mth.clamp(Math.round(255 * closeness * pulse), 40, 255);
            int rgb = t.counter() ? 0xFF9020 : 0xFF2020;
            int color = (alpha << 24) | rgb;
            diamond(g, x, y, 4, color);
            // A tick from the box edge toward the strike shows which way it comes from.
            g.fill(x - 1, y - 1, x + 1, y + 1, 0xFFFFFFFF);
        }
    }

    private static ItemStack findShield(LocalPlayer player) {
        if (!ClientCombat.inStance()) return ItemStack.EMPTY;
        if (WeaponProfile.isShield(player.getOffhandItem())) return player.getOffhandItem();
        return ItemStack.EMPTY;
    }

    private static void cross(GuiGraphics g, int x, int y, int r, int color) {
        g.fill(x - r, y, x + r + 1, y + 1, color);
        g.fill(x, y - r, x + 1, y + r + 1, color);
    }

    private static void diamond(GuiGraphics g, int x, int y, int r, int color) {
        for (int i = -r; i <= r; i++) {
            int w = r - Math.abs(i);
            g.fill(x - w, y + i, x + w + 1, y + i + 1, color);
        }
    }

    private static void corners(GuiGraphics g, int x0, int y0, int x1, int y1, int len, int color) {
        g.fill(x0, y0, x0 + len, y0 + 1, color);
        g.fill(x0, y0, x0 + 1, y0 + len, color);
        g.fill(x1 - len, y0, x1, y0 + 1, color);
        g.fill(x1 - 1, y0, x1, y0 + len, color);
        g.fill(x0, y1 - 1, x0 + len, y1, color);
        g.fill(x0, y1 - len, x0 + 1, y1, color);
        g.fill(x1 - len, y1 - 1, x1, y1, color);
        g.fill(x1 - 1, y1 - len, x1, y1, color);
    }
}
