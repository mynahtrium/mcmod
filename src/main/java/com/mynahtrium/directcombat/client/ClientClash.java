package com.mynahtrium.directcombat.client;

import com.mynahtrium.directcombat.network.ClashEndPayload;
import com.mynahtrium.directcombat.network.ClashStartPayload;
import com.mynahtrium.directcombat.network.ClashStepPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The player's side of a clash QTE. While it runs the mouse drives the weapon (no buttons needed)
 * and the camera stays put. Each step shows a direction; shove the weapon that way far enough
 * before time runs out, while the opponent pushes it back. A shove the wrong way fails.
 */
public final class ClientClash {
    /** How far (combat-box units) a push must travel to count. */
    public static final float PUSH_DISTANCE = 0.4f;
    /** How closely the push must follow the arrow (cosine). */
    private static final float PUSH_ACCURACY = 0.7f;
    private static final long END_TIMEOUT_NANOS = 3_000_000_000L;

    private static boolean active;
    private static boolean awaitingEnd;
    private static long awaitingSince;
    private static int clashId;
    private static int opponentId;
    private static byte[] directions = new byte[0];
    private static int[] durations = new int[0];
    private static int step;
    private static long stepStart;
    private static float originX, originY;
    private static float resistance;

    private ClientClash() {}

    public static boolean active() {
        return active;
    }

    public static boolean awaitingEnd() {
        return awaitingEnd;
    }

    public static int step() {
        return step;
    }

    public static int steps() {
        return directions.length;
    }

    public static int opponentId() {
        return opponentId;
    }

    /** Unit vector of the current step's direction in box space (+y up), or null when none is shown. */
    public static float[] currentDirection() {
        if (!active || awaitingEnd || step >= directions.length) return null;
        return unit(directions[step]);
    }

    /** 1 → just started, 0 → out of time. */
    public static float timeLeft() {
        if (!active || awaitingEnd || step >= durations.length) return 0f;
        float limit = durations[step] / 20f;
        return Mth.clamp(1f - (System.nanoTime() - stepStart) / 1.0e9f / limit, 0f, 1f);
    }

    /** How far along the current push is, 0..1. */
    public static float pushProgress() {
        float[] dir = currentDirection();
        if (dir == null) return 0f;
        float along = (ClientCombat.WEAPON.targetX - originX) * dir[0] + (ClientCombat.WEAPON.targetY - originY) * dir[1];
        return Mth.clamp(along / PUSH_DISTANCE, 0f, 1f);
    }

    private static float[] unit(int direction) {
        float a = direction * 45f * Mth.DEG_TO_RAD;
        return new float[]{Mth.cos(a), Mth.sin(a)};
    }

    public static void onStart(ClashStartPayload payload) {
        if (payload.directions().length == 0) return;
        active = true;
        awaitingEnd = false;
        clashId = payload.clashId();
        opponentId = payload.opponentId();
        directions = payload.directions();
        durations = payload.durations();
        resistance = Mth.clamp(payload.resistance(), 0f, 3f);
        step = 0;
        Arm w = ClientCombat.WEAPON;
        w.setBounds(-1f, 1f, -1f, 1f);
        w.x = w.targetX = payload.x();
        w.y = w.targetY = payload.y();
        w.vx = w.vy = 0f;
        beginStep();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.playSound(SoundEvents.ANVIL_LAND, 0.4f, 1.7f);
            mc.player.displayClientMessage(Component.translatable("message.directcombat.clash"), true);
        }
    }

    private static void beginStep() {
        stepStart = System.nanoTime();
        originX = ClientCombat.WEAPON.targetX;
        originY = ClientCombat.WEAPON.targetY;
    }

    /** Mouse input while clashing. */
    public static void push(double dx, double dy) {
        ClientCombat.WEAPON.pushTarget(dx, dy);
    }

    public static void onFrame(float dt) {
        if (!active) return;
        if (awaitingEnd) {
            if (System.nanoTime() - awaitingSince > END_TIMEOUT_NANOS) clear();
            return;
        }
        float[] dir = unit(directions[step]);
        // The opponent leans on your weapon, pushing against the direction you need.
        ClientCombat.WEAPON.pushTarget(-dir[0] * resistance * dt, -dir[1] * resistance * dt);

        float dx = ClientCombat.WEAPON.targetX - originX, dy = ClientCombat.WEAPON.targetY - originY;
        float dist = Mth.sqrt(dx * dx + dy * dy);
        if (timeLeft() <= 0f) {
            report(false, 0f);
            return;
        }
        if (dist >= PUSH_DISTANCE) {
            boolean right = (dx * dir[0] + dy * dir[1]) / dist >= PUSH_ACCURACY;
            report(right, timeLeft());
        }
    }

    private static void report(boolean success, float timeLeft) {
        PacketDistributor.sendToServer(new ClashStepPayload(clashId, step, success, timeLeft));
        Minecraft mc = Minecraft.getInstance();
        if (!success) {
            awaitingEnd = true;
            awaitingSince = System.nanoTime();
            return;
        }
        if (mc.player != null) mc.player.playSound(SoundEvents.ANVIL_PLACE, 0.25f, 1.4f + 0.15f * step);
        step++;
        if (step >= directions.length) {
            awaitingEnd = true;
            awaitingSince = System.nanoTime();
        } else {
            // Re-centre a little so every direction stays reachable.
            Arm w = ClientCombat.WEAPON;
            w.targetX = Mth.clamp(w.targetX, -0.5f, 0.5f);
            w.targetY = Mth.clamp(w.targetY, -0.5f, 0.5f);
            beginStep();
        }
    }

    public static void onEnd(ClashEndPayload payload) {
        if (payload.clashId() != clashId) return;
        clear();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        String key = switch (payload.outcome()) {
            case WON -> "message.directcombat.clash_won";
            case WON_DISARM -> "message.directcombat.clash_disarm";
            case LOST -> "message.directcombat.clash_lost";
            case DRAW -> "message.directcombat.clash_draw";
        };
        if (payload.outcome() == ClashEndPayload.Outcome.LOST) ClientCombat.WEAPON.jolt(-6f, -4f);
        else if (payload.outcome() == ClashEndPayload.Outcome.DRAW) ClientCombat.WEAPON.bounce(0.6f);
        mc.player.displayClientMessage(Component.translatable(key), true);
    }

    public static void clear() {
        active = false;
        awaitingEnd = false;
        step = 0;
        directions = new byte[0];
        durations = new int[0];
    }
}
