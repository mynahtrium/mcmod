package com.mynahtrium.directcombat.client;

import net.minecraft.util.Mth;

/**
 * One arm in the combat box. The mouse moves a target point; the held item chases it on a spring
 * whose stiffness falls with the item's weight, so heavy weapons lag, overshoot and carry momentum.
 */
public final class Arm {
    public final float restX, restY;
    public float targetX, targetY;
    public float x, y;
    public float vx, vy;
    private float minX = -1f, maxX = 1f, minY = -1f, maxY = 1f;

    public Arm(float restX, float restY) {
        this.restX = restX;
        this.restY = restY;
        reset();
    }

    public void reset() {
        targetX = x = restX;
        targetY = y = restY;
        vx = vy = 0f;
    }

    public void setBounds(float minX, float maxX, float minY, float maxY) {
        this.minX = minX;
        this.maxX = maxX;
        this.minY = minY;
        this.maxY = maxY;
        targetX = Mth.clamp(targetX, minX, maxX);
        targetY = Mth.clamp(targetY, minY, maxY);
    }

    public void pushTarget(double dx, double dy) {
        targetX = Mth.clamp(targetX + (float) dx, minX, maxX);
        targetY = Mth.clamp(targetY + (float) dy, minY, maxY);
    }

    public void step(float dt, float weight, boolean held) {
        if (dt <= 0f) return;
        if (!held) {
            float k = 1f - (float) Math.exp(-dt * 4.0);
            targetX += (Mth.clamp(restX, minX, maxX) - targetX) * k;
            targetY += (Mth.clamp(restY, minY, maxY) - targetY) * k;
        }
        float w = Math.max(0.2f, weight);
        float stiffness = 320f / w;
        float damping = 2f * Mth.sqrt(stiffness) * 0.85f; // slightly under-damped: a little overshoot
        float maxSpeed = 18f / w;
        int steps = Math.max(1, Mth.ceil(dt * 240f));
        float h = dt / steps;
        for (int i = 0; i < steps; i++) {
            vx += ((targetX - x) * stiffness - vx * damping) * h;
            vy += ((targetY - y) * stiffness - vy * damping) * h;
            float speed = Mth.sqrt(vx * vx + vy * vy);
            if (speed > maxSpeed) {
                vx *= maxSpeed / speed;
                vy *= maxSpeed / speed;
            }
            x += vx * h;
            y += vy * h;
            if (x < minX) { x = minX; if (vx < 0) vx = 0; }
            if (x > maxX) { x = maxX; if (vx > 0) vx = 0; }
            if (y < minY) { y = minY; if (vy < 0) vy = 0; }
            if (y > maxY) { y = maxY; if (vy > 0) vy = 0; }
        }
    }

    public float speed() {
        return Mth.sqrt(vx * vx + vy * vy);
    }

    /** The weapon rebounds off what it hit. */
    public void bounce(float factor) {
        vx *= -factor;
        vy *= -factor;
        targetX = x;
        targetY = y;
    }

    public void jolt(float dx, float dy) {
        vx += dx;
        vy += dy;
    }
}
