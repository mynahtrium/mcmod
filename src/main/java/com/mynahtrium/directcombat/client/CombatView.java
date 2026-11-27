package com.mynahtrium.directcombat.client;

import com.mynahtrium.directcombat.config.DCClientConfig;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.Optional;

/** Maps between the combat box, GUI pixels and world rays. */
public final class CombatView {
    /** Vertical field of view of the last rendered frame, in degrees. */
    public static double fov = 70.0;

    private CombatView() {}

    private static int width() {
        return Minecraft.getInstance().getWindow().getGuiScaledWidth();
    }

    private static int height() {
        return Minecraft.getInstance().getWindow().getGuiScaledHeight();
    }

    public static float boxHalfSize() {
        return Math.min(width(), height()) * DCClientConfig.BOX_SCALE.get().floatValue();
    }

    public static float[] boxToScreen(float x, float y) {
        float half = boxHalfSize();
        return new float[]{width() / 2f + x * half, height() / 2f - y * half};
    }

    private static double focal() {
        return (height() / 2.0) / Math.tan(Math.toRadians(fov) / 2.0);
    }

    /** World direction of the ray through a GUI pixel. */
    public static Vec3 screenToDirection(Camera camera, float sx, float sy) {
        double f = focal();
        double rx = (sx - width() / 2.0) / f;
        double ry = (height() / 2.0 - sy) / f;
        Vector3f fwd = camera.getLookVector(), up = camera.getUpVector(), left = camera.getLeftVector();
        return new Vec3(fwd.x() - left.x() * rx + up.x() * ry,
                fwd.y() - left.y() * rx + up.y() * ry,
                fwd.z() - left.z() * rx + up.z() * ry).normalize();
    }

    /** GUI pixel of a world point, or null if it is behind the camera. */
    @Nullable
    public static float[] project(Camera camera, Vec3 point) {
        Vec3 rel = point.subtract(camera.getPosition());
        Vector3f fwd = camera.getLookVector(), up = camera.getUpVector(), left = camera.getLeftVector();
        double z = rel.x * fwd.x() + rel.y * fwd.y() + rel.z * fwd.z();
        if (z < 0.05) return null;
        double right = -(rel.x * left.x() + rel.y * left.y() + rel.z * left.z());
        double upward = rel.x * up.x() + rel.y * up.y() + rel.z * up.z();
        double f = focal();
        return new float[]{(float) (width() / 2.0 + right / z * f), (float) (height() / 2.0 - upward / z * f)};
    }

    /** The entity under the weapon tip at box position (x, y), within reach and not behind a wall. */
    @Nullable
    public static Entity pickEntity(LocalPlayer player, float x, float y, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        float[] screen = boxToScreen(x, y);
        Vec3 dir = screenToDirection(mc.gameRenderer.getMainCamera(), screen[0], screen[1]);
        Vec3 origin = player.getEyePosition(partialTick);
        double reach = player.entityInteractionRange();
        Vec3 end = origin.add(dir.scale(reach));
        HitResult block = player.level().clip(new ClipContext(origin, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (block.getType() != HitResult.Type.MISS) end = block.getLocation();

        Entity best = null;
        double bestDist = Double.MAX_VALUE;
        AABB search = new AABB(origin, end).inflate(1.0);
        for (Entity e : player.level().getEntities(player, search, CombatView::attackable)) {
            AABB box = e.getBoundingBox().inflate(e.getPickRadius() + 0.15);
            if (box.contains(origin)) return e;
            Optional<Vec3> hit = box.clip(origin, end);
            if (hit.isPresent()) {
                double d = origin.distanceToSqr(hit.get());
                if (d < bestDist) {
                    bestDist = d;
                    best = e;
                }
            }
        }
        return best;
    }

    private static boolean attackable(Entity e) {
        return !e.isSpectator() && e.isPickable() && e.isAttackable() && e.isAlive()
                && !(e instanceof ItemEntity) && !(e instanceof ExperienceOrb) && !(e instanceof Projectile);
    }

    /** Where an arrow fired now at {@code power} (0..1) would land. */
    public static Vec3 predictArrowImpact(LocalPlayer player, float power, float partialTick) {
        Vec3 pos = player.getEyePosition(partialTick).add(0, -0.1, 0);
        Vec3 shooter = player.getDeltaMovement();
        Vec3 vel = player.getViewVector(partialTick).scale(power * 3.0)
                .add(shooter.x, player.onGround() ? 0.0 : shooter.y, shooter.z);
        for (int i = 0; i < 200; i++) {
            Vec3 next = pos.add(vel);
            HitResult hit = player.level().clip(new ClipContext(pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, player));
            if (hit.getType() != HitResult.Type.MISS) return hit.getLocation();
            pos = next;
            vel = vel.scale(0.99).add(0, -0.05, 0);
            if (pos.y < player.level().getMinBuildHeight() - 16) break;
        }
        return pos;
    }
}
