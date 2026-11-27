package com.mynahtrium.directcombat.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mynahtrium.directcombat.combat.ServerCombat;
import com.mynahtrium.directcombat.combat.WeaponProfile;
import com.mynahtrium.directcombat.config.DCClientConfig;
import com.mynahtrium.directcombat.network.ArmStatePayload;
import com.mynahtrium.directcombat.network.MeleeHitPayload;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Client half of directional combat: turns mouse movement into weapon/shield/bow motion while the
 * buttons are held, detects when a swing crosses something, and reports to the server.
 */
public final class ClientCombat {
    public static final KeyMapping STANCE_KEY = new KeyMapping("key.directcombat.stance",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, "key.categories.directcombat");

    /** Mouse turn units (as passed to {@code Entity.turn}) per combat-box unit: 30 degrees of mouse = 1 unit. */
    private static final double TURN_UNITS_PER_BOX = 30.0 / 0.15;

    public static final Arm WEAPON = new Arm(0.45f, -0.35f);
    public static final Arm SHIELD = new Arm(0.0f, -0.05f);
    public static float bowDraw;

    private static boolean manualStance;
    private static boolean wasAttackDown;
    private static long lastFrameNanos;
    private static boolean swingActive;
    private static final IntSet HIT_THIS_SWING = new IntOpenHashSet();
    private static ArmStatePayload lastSent;
    private static int ticksSinceSend;

    private ClientCombat() {}

    // --- State queries ------------------------------------------------------------------------

    private static LocalPlayer player() {
        return Minecraft.getInstance().player;
    }

    public static boolean inStance() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || p.isSpectator() || !p.isAlive() || mc.screen != null) return false;
        if (manualStance) return true;
        if (!DCClientConfig.AUTO_STANCE.get()) return false;
        ItemStack main = p.getMainHandItem();
        return WeaponProfile.isMeleeWeapon(main) || WeaponProfile.isBow(main);
    }

    public static boolean bowDrawing() {
        LocalPlayer p = player();
        return p != null && p.isUsingItem() && WeaponProfile.isBow(p.getUseItem());
    }

    public static boolean shieldRaised() {
        LocalPlayer p = player();
        return p != null && p.isUsingItem() && WeaponProfile.isShield(p.getUseItem());
    }

    /** Left button held in stance: the mouse drives the weapon instead of the camera. */
    public static boolean weaponHeld() {
        return inStance() && Minecraft.getInstance().options.keyAttack.isDown() && !bowDrawing();
    }

    public static boolean hudActive() {
        return inStance() || shieldRaised() || bowDrawing() || ClientClash.active();
    }

    // --- Mouse --------------------------------------------------------------------------------

    /** Called instead of {@code LocalPlayer.turn} for mouse movement. */
    public static void handleTurn(LocalPlayer player, double yaw, double pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || player.isSpectator()) {
            player.turn(yaw, pitch);
            return;
        }
        double scale = DCClientConfig.ARM_SENSITIVITY.get() / TURN_UNITS_PER_BOX;
        double ux = yaw * scale;
        double uy = -pitch * scale; // box +y is up; positive pitch is the mouse moving down

        if (ClientClash.active()) {
            // Blades locked: the mouse belongs to the weapon until the clash is decided.
            ClientClash.push(ux, uy);
            return;
        }

        if (bowDrawing()) {
            // Both buttons held: pulling the mouse back draws the string. Sideways still aims.
            if (mc.options.keyAttack.isDown() && bowDraw < 1f) {
                bowDraw = Mth.clamp(bowDraw + (float) (-uy * 1.6 * DCClientConfig.DRAW_SENSITIVITY.get()), 0f, 1f);
                player.turn(yaw, 0.0);
            } else {
                player.turn(yaw, pitch);
            }
            return;
        }

        boolean weapon = weaponHeld();
        boolean shield = shieldRaised();
        if (!weapon && !shield) {
            player.turn(yaw, pitch);
            return;
        }
        if (weapon) WEAPON.pushTarget(ux, uy);
        if (shield) SHIELD.pushTarget(ux, uy);
    }

    // --- Per frame ----------------------------------------------------------------------------

    public static void onFrame(float partialTick) {
        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0f : Math.min(0.1f, (now - lastFrameNanos) / 1.0e9f);
        lastFrameNanos = now;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.isPaused()) return;

        if (ClientClash.active()) {
            WEAPON.step(dt, WeaponProfile.weight(p.getMainHandItem()), true);
            ClientClash.onFrame(dt);
            swingActive = false;
            return;
        }

        boolean weapon = weaponHeld();
        boolean shield = shieldRaised();
        boolean dual = shield && inStance();
        // Holding both: each item keeps to its own side so they don't clash.
        WEAPON.setBounds(dual ? -0.1f : -1f, 1f, -1f, 1f);
        if (dual) SHIELD.setBounds(-0.85f, 0.0f, -0.75f, 0.75f);
        else SHIELD.setBounds(-0.75f, 0.75f, -0.75f, 0.75f);

        WEAPON.step(dt, WeaponProfile.weight(p.getMainHandItem()), weapon);
        ItemStack shieldStack = shield ? p.getUseItem() : p.getOffhandItem();
        SHIELD.step(dt, WeaponProfile.weight(shieldStack), shield);

        if (weapon) detectHits(p, partialTick);
        else swingActive = false;
    }

    private static void detectHits(LocalPlayer p, float partialTick) {
        float speed = WEAPON.speed();
        if (speed < ServerCombat.MIN_SWING_SPEED * 0.5f) {
            swingActive = false;
            return;
        }
        if (speed < ServerCombat.MIN_SWING_SPEED) return;
        if (!swingActive) {
            swingActive = true;
            HIT_THIS_SWING.clear();
        }
        Entity hit = CombatView.pickEntity(p, WEAPON.x, WEAPON.y, partialTick);
        if (hit == null || !HIT_THIS_SWING.add(hit.getId())) return;
        PacketDistributor.sendToServer(new MeleeHitPayload(hit.getId(), speed,
                WEAPON.vx / speed, WEAPON.vy / speed, WEAPON.x, WEAPON.y));
        p.swing(InteractionHand.MAIN_HAND);
        p.resetAttackStrengthTicker();
        WEAPON.bounce(0.3f);
    }

    // --- Per tick -----------------------------------------------------------------------------

    public static void onClientTick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null) {
            reset();
            return;
        }
        while (STANCE_KEY.consumeClick()) {
            manualStance = !manualStance;
            p.displayClientMessage(Component.translatable(manualStance ? "message.directcombat.stance_on" : "message.directcombat.stance_off"), true);
        }

        boolean attackDown = mc.options.keyAttack.isDown() && mc.screen == null;
        if (bowDrawing()) {
            // Letting go of the left button looses the arrow.
            if (wasAttackDown && !attackDown && bowDraw > 0.05f && mc.gameMode != null) {
                sendState(true);
                mc.gameMode.releaseUsingItem(p);
                bowDraw = 0f;
            }
        } else {
            bowDraw = 0f;
        }
        wasAttackDown = attackDown;
        sendState(false);
    }

    private static void sendState(boolean force) {
        ArmStatePayload state = new ArmStatePayload(inStance(), weaponHeld(), WEAPON.x, WEAPON.y, WEAPON.speed(),
                SHIELD.x, SHIELD.y, bowDraw);
        ticksSinceSend++;
        if (force || ticksSinceSend >= 10 || !state.equals(lastSent)) {
            PacketDistributor.sendToServer(state);
            lastSent = state;
            ticksSinceSend = 0;
        }
    }

    public static void reset() {
        WEAPON.reset();
        SHIELD.reset();
        bowDraw = 0f;
        wasAttackDown = false;
        swingActive = false;
        lastSent = null;
        HIT_THIS_SWING.clear();
        ClientClash.clear();
    }

    // --- First-person rendering ---------------------------------------------------------------

    /** Moves the held items to where the arms are in the combat box. Applied inside the hand's own pose. */
    public static void applyHandTransform(AbstractClientPlayer player, InteractionHand hand, ItemStack stack, PoseStack pose) {
        if (player != Minecraft.getInstance().player) return;
        if (hand == InteractionHand.MAIN_HAND && (inStance() || ClientClash.active()) && !bowDrawing() && !WeaponProfile.isShield(stack)) {
            pose.translate((WEAPON.x - WEAPON.restX) * 0.32f, (WEAPON.y - WEAPON.restY) * 0.26f, 0f);
            pose.mulPose(Axis.ZP.rotationDegrees(Mth.clamp(-WEAPON.vx * 2.2f, -40f, 40f)));
            pose.mulPose(Axis.XP.rotationDegrees(Mth.clamp(WEAPON.vy * 2.0f, -35f, 35f)));
        } else if (WeaponProfile.isShield(stack) && shieldRaised() && player.getUsedItemHand() == hand) {
            pose.translate(SHIELD.x * 0.3f, SHIELD.y * 0.25f, 0f);
        }
    }
}
