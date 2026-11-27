package com.mynahtrium.directcombat.combat;

import com.mynahtrium.directcombat.DirectCombat;
import com.mynahtrium.directcombat.config.DCConfig;
import com.mynahtrium.directcombat.network.ArmStatePayload;
import com.mynahtrium.directcombat.network.CombatFeedbackPayload;
import com.mynahtrium.directcombat.network.MeleeHitPayload;
import com.mynahtrium.directcombat.network.ParryPayload;
import com.mynahtrium.directcombat.network.StrikeTelegraphPayload;
import com.mynahtrium.directcombat.progression.MobGear;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import net.neoforged.neoforge.event.entity.player.ArrowLooseEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server half of directional combat. The client decides where its weapon and shield are and when
 * a swing crosses a target; the server turns that into damage, blocks, parries and counters.
 *
 * <p>Positions are in the "combat box": x and y from -1 to 1, +x to the player's right, +y up,
 * matching the square drawn around the crosshair.
 */
@EventBusSubscriber(modid = DirectCombat.MOD_ID)
public final class ServerCombat {
    /** A swing whose momentum equals this deals full (1.0×) damage. */
    public static final float REFERENCE_MOMENTUM = 8.0f;
    /** Below this weapon speed a swing does not count as a swing (also used for parries). */
    public static final float MIN_SWING_SPEED = 2.5f;

    /** Latest arm state each player reported. */
    private static final Map<UUID, ArmStatePayload> ARMS = new ConcurrentHashMap<>();
    /** The swing being resolved right now, only set while {@link Player#attack} runs. */
    private static final Map<UUID, Swing> ACTIVE_SWING = new HashMap<>();
    /** The strike each melee mob will throw next at its target. */
    private static final Map<Mob, Strike> STRIKES = new WeakHashMap<>();
    /** The last swing direction each mob was hit with, so it can learn repeated swings. */
    private static final Map<Mob, float[]> LAST_SWING_DIR = new WeakHashMap<>();
    /** Server tick until which each mob keeps its shield up. */
    private static final Map<Mob, Long> GUARD_UNTIL = new WeakHashMap<>();
    /** Players whose current hit is a clash opening: it can't be blocked. */
    private static final Set<UUID> OPENING_HITS = new HashSet<>();
    /** Server tick at which each player last raised their weapon (pressed the attack button in stance). */
    private static final Map<UUID, Long> WEAPON_RAISED_AT = new HashMap<>();
    /** Areas where time is stopped after a perfect parry. */
    private static final List<Freeze> FREEZES = new ArrayList<>();
    private static final List<Task> TASKS = new ArrayList<>();
    private static long serverTicks;

    record Swing(float multiplier, float tipX, float tipY, float dirX, float dirY) {}

    record Strike(float x, float y, UUID target) {}

    private record Task(long due, Runnable action) {}

    /** Non-player entities within the radius skip their ticks after {@code from} up to and including {@code until}. */
    private record Freeze(ResourceKey<Level> level, Vec3 center, double radiusSq, long from, long until) {}

    private ServerCombat() {}

    // ------------------------------------------------------------------------------------------
    // Packets
    // ------------------------------------------------------------------------------------------

    public static void onArmState(ArmStatePayload payload, Player player) {
        if (!(player instanceof ServerPlayer)) return;
        ArmStatePayload next = payload.sanitized();
        ArmStatePayload prev = ARMS.put(player.getUUID(), next);
        if (next.attacking() && (prev == null || !prev.attacking())) WEAPON_RAISED_AT.put(player.getUUID(), serverTicks);
    }

    public static void onMeleeHit(MeleeHitPayload payload, Player p) {
        if (!(p instanceof ServerPlayer player) || player.isSpectator() || !player.isAlive()) return;
        Entity target = player.level().getEntity(payload.targetId());
        if (target == null || target == player || !target.isAlive()) return;
        if (target instanceof ItemEntity || target instanceof ExperienceOrb || target instanceof AbstractArrow) return;
        if (!player.canInteractWithEntity(target, 1.0)) return;

        float speed = Mth.clamp(finite(payload.speed()), 0f, 40f);
        if (speed < MIN_SWING_SPEED * 0.9f) return;
        float multiplier = swingMultiplier(speed, WeaponProfile.weight(player.getMainHandItem()));
        float dx = finite(payload.dirX()), dy = finite(payload.dirY());
        float len = Mth.sqrt(dx * dx + dy * dy);
        if (len > 1e-4f) { dx /= len; dy /= len; } else { dx = 1f; dy = 0f; }

        UUID id = player.getUUID();
        ACTIVE_SWING.put(id, new Swing(multiplier, Mth.clamp(finite(payload.tipX()), -1f, 1f),
                Mth.clamp(finite(payload.tipY()), -1f, 1f), dx, dy));
        try {
            player.attack(target);
        } finally {
            ACTIVE_SWING.remove(id);
            OPENING_HITS.remove(id);
        }
        player.resetLastActionTime();
    }

    /** Damage multiplier for a swing: momentum (speed × weight) relative to a solid swing. */
    public static float swingMultiplier(float speed, float weight) {
        float momentum = speed * weight;
        return Mth.clamp(momentum / REFERENCE_MOMENTUM, DCConfig.MIN_SWING_DAMAGE.get().floatValue(),
                DCConfig.MAX_SWING_DAMAGE.get().floatValue());
    }

    // ------------------------------------------------------------------------------------------
    // Damage
    // ------------------------------------------------------------------------------------------

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide) return;
        DamageSource source = event.getSource();
        Entity direct = source.getDirectEntity();
        Entity attacker = source.getEntity();
        boolean melee = direct != null && direct == attacker && direct instanceof LivingEntity
                && !source.is(DamageTypeTags.IS_PROJECTILE) && !source.is(DamageTypeTags.IS_EXPLOSION);

        // 0. Locked in a clash: the two can't hurt each other until it is decided.
        if (attacker != null && Clash.areLocked(attacker, target)) {
            event.setCanceled(true);
            return;
        }

        // 1. A player's hit is as strong as their swing; a won clash leaves an opening.
        Swing swing = melee && attacker instanceof ServerPlayer sp ? ACTIVE_SWING.get(sp.getUUID()) : null;
        boolean opening = false;
        if (swing != null) {
            float multiplier = swing.multiplier();
            if (Clash.consumeOpening((ServerPlayer) attacker, target)) {
                multiplier *= DCConfig.CLASH_OPENING_BONUS.get().floatValue();
                opening = true;
                OPENING_HITS.add(attacker.getUUID());
            }
            event.setAmount(event.getAmount() * multiplier);
        }

        // 2. Blades meet, or geared mobs block with shields and parry with weapons.
        if (swing != null && !opening && target instanceof Mob mob && MobGear.canWearGear(mob)) {
            if (clashWithMob(event, mob, (ServerPlayer) attacker, swing)) return;
            if (mobDefends(event, mob, (ServerPlayer) attacker, swing)) return;
        }

        // 3. A shield or weapon raised just as the hit lands is a perfect parry: time stops.
        if (!opening && target instanceof ServerPlayer defender && perfectParry(event, defender, melee)) return;

        // 4. Players clash by holding their weapon in the incoming strike's path,
        //    or parry by sweeping it through fast.
        if (melee && !opening && target instanceof ServerPlayer defender) {
            if (clashWithPlayer(event, defender, (LivingEntity) attacker)) return;
            if (playerParries(event, defender, (LivingEntity) attacker)) return;
        }

        // 5. Some weapons punch through weak armor.
        ItemStack weapon = weaponOf(source);
        int pierce = WeaponProfile.pierceLevel(weapon);
        if (pierce > 0 && !source.is(DamageTypeTags.BYPASSES_ARMOR)) {
            float fraction = WeaponProfile.piercedArmorFraction(target, pierce);
            if (fraction > 0f) {
                float keep = 1f - 0.8f * fraction;
                event.addReductionModifier(DamageContainer.Reduction.ARMOR, (container, reduction) -> reduction * keep);
            }
        }

        // 6. Once a mob's strike lands, it winds up a new one.
        if (melee && attacker instanceof Mob mob && target instanceof ServerPlayer player) {
            schedule(1, () -> newStrike(mob, player));
        }
    }

    /** The player's swing landed right where the mob's weapon is coming from: the blades lock. */
    private static boolean clashWithMob(LivingIncomingDamageEvent event, Mob mob, ServerPlayer player, Swing swing) {
        if (!Clash.canClash(player.getMainHandItem()) || !Clash.canClash(mob.getMainHandItem())) return false;
        if (!facing(mob, player, 0.3)) return false;
        Strike strike = STRIKES.get(mob);
        if (strike == null || !strike.target().equals(player.getUUID())) return false;
        if (Mth.length(swing.tipX() - strike.x(), swing.tipY() - strike.y()) > DCConfig.CLASH_RADIUS.get()) return false;
        if (!Clash.start(player, mob, (swing.tipX() + strike.x()) / 2f, (swing.tipY() + strike.y()) / 2f)) return false;
        event.setCanceled(true);
        return true;
    }

    /**
     * The defender's weapon is in the path of the incoming strike. Against a player that is always a
     * clash; against a mob only when the weapon is held steady (sweeping it through fast is a parry).
     */
    private static boolean clashWithPlayer(LivingIncomingDamageEvent event, ServerPlayer defender, LivingEntity attacker) {
        ArmStatePayload arm = ARMS.get(defender.getUUID());
        if (arm == null || !arm.stance() || !arm.attacking()) return false;
        if (!Clash.canClash(defender.getMainHandItem()) || !Clash.canClash(attacker.getMainHandItem())) return false;
        if (!(attacker instanceof ServerPlayer) && arm.weaponSpeed() >= MIN_SWING_SPEED) return false;
        if (!facing(defender, attacker, 0.0)) return false;
        float[] strike = attackPosition(defender, event.getSource());
        if (Mth.length(arm.weaponX() - strike[0], arm.weaponY() - strike[1]) > DCConfig.CLASH_RADIUS.get()) return false;
        if (!Clash.start(defender, attacker, (arm.weaponX() + strike[0]) / 2f, (arm.weaponY() + strike[1]) / 2f)) return false;
        event.setCanceled(true);
        return true;
    }

    /** Is {@code looker} facing {@code other}? {@code minDot} is the cosine of the allowed angle. */
    private static boolean facing(LivingEntity looker, Entity other, double minDot) {
        Vec3 look = looker.getViewVector(1f).multiply(1, 0, 1).normalize();
        Vec3 to = other.position().subtract(looker.position()).multiply(1, 0, 1).normalize();
        return look.dot(to) >= minDot;
    }

    private static boolean mobDefends(LivingIncomingDamageEvent event, Mob mob, ServerPlayer player, Swing swing) {
        Vec3 look = mob.getViewVector(1f).multiply(1, 0, 1).normalize();
        Vec3 toAttacker = player.position().subtract(mob.position()).multiply(1, 0, 1).normalize();
        if (look.dot(toAttacker) < 0.3) return false; // hit from the side or behind: no defence

        RandomSource random = mob.getRandom();
        int tier = MobGear.tierOf(mob);
        float adapt = 0f;
        float[] last = LAST_SWING_DIR.get(mob);
        if (last != null && last[0] * swing.dirX() + last[1] * swing.dirY() > 0.7f) {
            adapt = DCConfig.MOB_ADAPT_BONUS.get().floatValue();
        }
        LAST_SWING_DIR.put(mob, new float[]{swing.dirX(), swing.dirY()});
        float hardHit = Math.max(0f, swing.multiplier() - 1f) * 0.15f;

        InteractionHand shieldHand = null;
        if (WeaponProfile.isShield(mob.getOffhandItem())) shieldHand = InteractionHand.OFF_HAND;
        else if (WeaponProfile.isShield(mob.getMainHandItem())) shieldHand = InteractionHand.MAIN_HAND;

        if (shieldHand != null) {
            ItemStack shield = mob.getItemInHand(shieldHand);
            float chance = DCConfig.MOB_SHIELD_BLOCK_CHANCE.get().floatValue() + 0.05f * tier + adapt - hardHit;
            if (WeaponProfile.isBrokenShield(shield)) chance *= 0.6f;
            if (random.nextFloat() < Mth.clamp(chance, 0f, 0.85f)) {
                if (WeaponProfile.isAxe(player.getMainHandItem()) && swing.multiplier() >= DCConfig.AXE_PIERCE_SWING.get()) {
                    ShieldBreaker.split(mob, shieldHand, shield);
                    event.setAmount(event.getAmount() * 0.25f);
                    feedback(player, CombatFeedbackPayload.Kind.YOU_SPLIT_SHIELD, mob);
                    return true;
                }
                event.setCanceled(true);
                shield.hurtAndBreak(Math.max(1, Mth.floor(event.getAmount())), mob, LivingEntity.getSlotForHand(shieldHand));
                mob.level().playSound(null, mob.getX(), mob.getY(), mob.getZ(), SoundEvents.SHIELD_BLOCK, SoundSource.HOSTILE, 1f, 0.9f + random.nextFloat() * 0.2f);
                raiseGuard(mob, shieldHand);
                recoil(player, mob, 0.35);
                feedback(player, CombatFeedbackPayload.Kind.MOB_BLOCKED, mob);
                counterAttack(mob, player);
                return true;
            }
        }

        ItemStack main = mob.getMainHandItem();
        if (WeaponProfile.canClash(main)) {
            float chance = DCConfig.MOB_PARRY_CHANCE.get().floatValue() + 0.03f * tier + adapt * 0.75f - hardHit;
            if (random.nextFloat() < Mth.clamp(chance, 0f, 0.6f)) {
                // Sometimes the parry catches the blade instead of deflecting it.
                if (Clash.canClash(player.getMainHandItem()) && random.nextFloat() < DCConfig.CLASH_FROM_PARRY_CHANCE.get()
                        && Clash.start(player, mob, swing.tipX(), swing.tipY())) {
                    event.setCanceled(true);
                    return true;
                }
                event.setCanceled(true);
                main.hurtAndBreak(1, mob, EquipmentSlot.MAINHAND);
                clang(mob.level(), mob.getX(), mob.getEyeY() - 0.3, mob.getZ());
                mob.swing(InteractionHand.MAIN_HAND);
                recoil(player, mob, 0.45);
                feedback(player, CombatFeedbackPayload.Kind.MOB_PARRIED, mob);
                counterAttack(mob, player);
                return true;
            }
        }
        return false;
    }

    private static boolean playerParries(LivingIncomingDamageEvent event, ServerPlayer defender, LivingEntity attacker) {
        ArmStatePayload arm = ARMS.get(defender.getUUID());
        if (arm == null || !arm.stance() || !arm.attacking() || arm.weaponSpeed() < MIN_SWING_SPEED) return false;
        if (!WeaponProfile.isMeleeWeapon(defender.getMainHandItem())) return false;
        float[] strike = attackPosition(defender, event.getSource());
        if (Mth.length(arm.weaponX() - strike[0], arm.weaponY() - strike[1]) > DCConfig.PLAYER_PARRY_RADIUS.get()) return false;
        Vec3 look = defender.getViewVector(1f).multiply(1, 0, 1).normalize();
        Vec3 toAttacker = attacker.position().subtract(defender.position()).multiply(1, 0, 1).normalize();
        if (look.dot(toAttacker) < 0.0) return false;

        event.setCanceled(true);
        defender.getMainHandItem().hurtAndBreak(1, defender, EquipmentSlot.MAINHAND);
        clang(defender.level(), attacker.getX(), attacker.getEyeY() - 0.3, attacker.getZ());
        recoil(attacker, defender, 0.5);
        if (attacker instanceof Mob mob) {
            mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 2, false, false));
            mob.getNavigation().stop();
        }
        feedback(defender, CombatFeedbackPayload.Kind.YOU_PARRIED, attacker);
        if (attacker instanceof ServerPlayer other) feedback(other, CombatFeedbackPayload.Kind.MOB_PARRIED, defender);
        return true;
    }

    /**
     * A block timed within {@code perfectParryTicks} of the hit: the shield was raised that recently
     * (before vanilla even counts it as blocking), or the weapon was raised into the strike's path.
     * The hit is cancelled at no cost, the attacker is thrown and stunned, the defender gets a clash
     * opening, and time stops around the defender.
     */
    private static boolean perfectParry(LivingIncomingDamageEvent event, ServerPlayer defender, boolean melee) {
        int window = DCConfig.PERFECT_PARRY_TICKS.get();
        if (window <= 0) return false;
        DamageSource source = event.getSource();
        Entity direct = source.getDirectEntity();
        if (direct == null || source.is(DamageTypeTags.BYPASSES_SHIELD) || !facing(defender, direct, 0.0)) return false;
        float[] strike = attackPosition(defender, source);
        ArmStatePayload arm = ARMS.getOrDefault(defender.getUUID(), ArmStatePayload.IDLE);

        boolean shield = false;
        ItemStack used = defender.getUseItem();
        if (defender.isUsingItem() && WeaponProfile.isShield(used) && defender.getTicksUsingItem() <= window) {
            double coverage = WeaponProfile.isBrokenShield(used) ? DCConfig.BROKEN_SHIELD_COVERAGE.get() : DCConfig.SHIELD_COVERAGE.get();
            shield = Mth.length(arm.shieldX() - strike[0], arm.shieldY() - strike[1]) <= coverage;
        }
        boolean weapon = false;
        if (!shield && melee && arm.stance() && arm.attacking() && WeaponProfile.isMeleeWeapon(defender.getMainHandItem())) {
            Long raised = WEAPON_RAISED_AT.get(defender.getUUID());
            weapon = raised != null && serverTicks - raised <= window
                    && Mth.length(arm.weaponX() - strike[0], arm.weaponY() - strike[1]) <= DCConfig.PLAYER_PARRY_RADIUS.get();
        }
        if (!shield && !weapon) return false;

        event.setCanceled(true);
        Level level = defender.level();
        Vec3 at = defender.getEyePosition().add(defender.getViewVector(1f).scale(0.8));
        clang(level, at.x, at.y, at.z);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.6f, 1.9f);
        if (melee && source.getEntity() instanceof LivingEntity attacker) {
            recoil(attacker, defender, 0.8);
            int stun = DCConfig.PERFECT_PARRY_STUN_TICKS.get();
            if (attacker instanceof Mob mob) {
                if (stun > 0) mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, stun, 3, false, false));
                mob.getNavigation().stop();
            } else if (attacker instanceof ServerPlayer other) {
                other.resetAttackStrengthTicker();
            }
            Clash.grantOpening(defender, attacker);
        }
        stopTime(defender, shield);
        return true;
    }

    /** Stops every non-player entity around the parry for a moment and tells nearby clients to flash. */
    private static void stopTime(ServerPlayer parrier, boolean shield) {
        int ticks = DCConfig.PARRY_FREEZE_TICKS.get();
        double radius = DCConfig.PARRY_FREEZE_RADIUS.get();
        Vec3 center = parrier.position();
        if (ticks > 0 && radius > 0) {
            FREEZES.add(new Freeze(parrier.level().dimension(), center, radius * radius, serverTicks, serverTicks + ticks));
        }
        PacketDistributor.sendToPlayersNear(parrier.serverLevel(), null, center.x, center.y, center.z, Math.max(radius, 1.0),
                new ParryPayload(center.x, center.y, center.z, (float) radius, ticks, parrier.getId(), shield));
    }

    @SubscribeEvent
    public static void onShieldBlock(LivingShieldBlockEvent event) {
        LivingEntity defender = event.getEntity();
        if (defender.level().isClientSide || !event.getBlocked()) return;
        ItemStack shield = defender.getUseItem();
        if (!WeaponProfile.isShield(shield)) return;
        boolean broken = WeaponProfile.isBrokenShield(shield);
        DamageSource source = event.getDamageSource();

        // A clash opening goes around any guard.
        if (source.getDirectEntity() instanceof ServerPlayer hitter && OPENING_HITS.contains(hitter.getUUID())) {
            event.setBlocked(false);
            return;
        }

        // The shield only covers the part of the combat box it is held over.
        if (defender instanceof ServerPlayer player) {
            ArmStatePayload arm = ARMS.getOrDefault(player.getUUID(), ArmStatePayload.IDLE);
            float[] strike = attackPosition(player, source);
            double coverage = broken ? DCConfig.BROKEN_SHIELD_COVERAGE.get() : DCConfig.SHIELD_COVERAGE.get();
            if (Mth.length(arm.shieldX() - strike[0], arm.shieldY() - strike[1]) > coverage) {
                event.setBlocked(false);
                return;
            }
        }

        Entity direct = source.getDirectEntity();
        if (direct instanceof LivingEntity attacker && direct == source.getEntity() && WeaponProfile.isAxe(attacker.getMainHandItem())) {
            boolean split;
            if (attacker instanceof ServerPlayer ap) {
                Swing swing = ACTIVE_SWING.get(ap.getUUID());
                split = swing != null && swing.multiplier() >= DCConfig.AXE_PIERCE_SWING.get();
            } else {
                split = attacker.getRandom().nextFloat() < DCConfig.MOB_AXE_PIERCE_CHANCE.get();
            }
            if (split) {
                // The axe goes through: 25% of the hit reaches the holder.
                event.setBlockedDamage(event.getOriginalBlockedDamage() * 0.75f);
                event.setShieldDamage(0f);
                ShieldBreaker.split(defender, defender.getUsedItemHand(), shield);
                if (defender instanceof ServerPlayer p) feedback(p, CombatFeedbackPayload.Kind.YOUR_SHIELD_SPLIT, attacker);
                if (attacker instanceof ServerPlayer ap) feedback(ap, CombatFeedbackPayload.Kind.YOU_SPLIT_SHIELD, defender);
                return;
            }
        }

        // A light, broken shield can't absorb the blow: it knocks the holder back.
        if (broken && direct instanceof LivingEntity attacker && !source.is(DamageTypeTags.IS_PROJECTILE)) {
            recoil(defender, attacker, 0.3);
        }
        if (defender instanceof ServerPlayer p) feedback(p, CombatFeedbackPayload.Kind.YOU_BLOCKED, direct);
        // A mob with its guard up stopped a player's swing.
        if (defender instanceof Mob && direct instanceof ServerPlayer hitter && direct == source.getEntity()) {
            feedback(hitter, CombatFeedbackPayload.Kind.MOB_BLOCKED, defender);
        }
    }

    /**
     * Raises the mob's shield (a real item use, so every client sees it and the shield blocks from
     * the front while up) and lowers it again after the guard window. Blocking again keeps it up.
     */
    private static void raiseGuard(Mob mob, InteractionHand hand) {
        int ticks = DCConfig.MOB_GUARD_TICKS.get();
        if (ticks <= 0) {
            mob.swing(hand);
            return;
        }
        if (!(mob.isUsingItem() && mob.getUsedItemHand() == hand)) {
            if (mob.isUsingItem()) mob.stopUsingItem();
            mob.startUsingItem(hand);
        }
        GUARD_UNTIL.put(mob, serverTicks + ticks);
        schedule(ticks, () -> {
            Long until = GUARD_UNTIL.get(mob);
            if (until == null || until > serverTicks) return; // raised again since
            GUARD_UNTIL.remove(mob);
            if (mob.isUsingItem() && WeaponProfile.isShield(mob.getUseItem())) mob.stopUsingItem();
        });
    }

    @SubscribeEvent
    public static void onArrowLoose(ArrowLooseEvent event) {
        if (event.getLevel().isClientSide) return;
        ArmStatePayload arm = ARMS.get(event.getEntity().getUUID());
        if (arm == null) return; // not driven by our client (fake players, automation)
        float draw = arm.bowDraw();
        if (draw < 0.08f) {
            event.setCanceled(true); // the string was never pulled back
            return;
        }
        event.setCharge(chargeForDraw(draw));
    }

    /** Use ticks that give a bow power equal to {@code draw} (inverts {@code BowItem.getPowerForTime}). */
    public static int chargeForDraw(float draw) {
        double f = -1.0 + Math.sqrt(1.0 + 3.0 * Mth.clamp(draw, 0f, 1f));
        return Math.max(1, (int) Math.round(f * 20.0));
    }

    // ------------------------------------------------------------------------------------------
    // Leather burns
    // ------------------------------------------------------------------------------------------

    @SubscribeEvent
    public static void onDamagePost(LivingDamageEvent.Post event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide || !event.getSource().is(DamageTypeTags.IS_FIRE)) return;
        igniteLeather(entity, 1f);
    }

    private static void igniteLeather(LivingEntity entity, float chanceScale) {
        if (!(entity.level() instanceof ServerLevel level) || entity.isInWaterRainOrBubble()) return;
        float chance = DCConfig.LEATHER_IGNITE_CHANCE.get().floatValue() * chanceScale;
        int burning = 0;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() != EquipmentSlot.Type.HUMANOID_ARMOR) continue;
            ItemStack stack = entity.getItemBySlot(slot);
            if (WeaponProfile.isLeather(stack) && entity.getRandom().nextFloat() < chance) {
                stack.hurtAndBreak(2, entity, slot);
                burning++;
            }
        }
        if (burning > 0) {
            entity.setRemainingFireTicks(Math.max(entity.getRemainingFireTicks(), 60 + 30 * burning));
            level.sendParticles(ParticleTypes.LARGE_SMOKE, entity.getX(), entity.getY() + entity.getBbHeight() * 0.6, entity.getZ(),
                    3 * burning, entity.getBbWidth() * 0.3, entity.getBbHeight() * 0.25, entity.getBbWidth() * 0.3, 0.01);
        }
    }

    private static boolean wearsLeather(LivingEntity entity) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR && WeaponProfile.isLeather(entity.getItemBySlot(slot))) return true;
        }
        return false;
    }

    private static boolean nearFire(LivingEntity entity) {
        return entity.level().getBlockStatesIfLoaded(entity.getBoundingBox().inflate(0.35)).anyMatch(state ->
                state.is(BlockTags.FIRE) || state.is(Blocks.LAVA) || state.is(Blocks.MAGMA_BLOCK)
                        || (state.is(BlockTags.CAMPFIRES) && CampfireBlock.isLitCampfire(state)));
    }

    // ------------------------------------------------------------------------------------------
    // Ticking: strikes, leather, scheduled work
    // ------------------------------------------------------------------------------------------

    @SubscribeEvent
    public static void onEntityTickPre(EntityTickEvent.Pre event) {
        if (FREEZES.isEmpty()) return;
        Entity entity = event.getEntity();
        if (entity.level().isClientSide || entity instanceof Player) return;
        for (Freeze freeze : FREEZES) {
            if (serverTicks > freeze.from() && serverTicks <= freeze.until() && entity.level().dimension() == freeze.level()
                    && entity.distanceToSqr(freeze.center()) <= freeze.radiusSq()) {
                event.setCanceled(true);
                return;
            }
        }
    }

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity living) || living.level().isClientSide) return;
        if (living.tickCount % 20 == 0 && !living.isOnFire() && wearsLeather(living) && nearFire(living)) {
            igniteLeather(living, 0.5f);
        }
        if (living instanceof Mob mob && mob.tickCount % 5 == 0 && MobGear.canWearGear(mob)) {
            trackStrike(mob);
        }
    }

    private static void trackStrike(Mob mob) {
        if (Clash.inClash(mob)) return;
        if (holdsRanged(mob)) {
            STRIKES.remove(mob);
            return;
        }
        if (!(mob.getTarget() instanceof ServerPlayer player) || mob.distanceToSqr(player) > 100.0) {
            STRIKES.remove(mob);
            return;
        }
        Strike strike = STRIKES.get(mob);
        if (strike == null || !strike.target().equals(player.getUUID())) newStrike(mob, player);
    }

    private static boolean holdsRanged(Mob mob) {
        return mob.getMainHandItem().getItem() instanceof ProjectileWeaponItem;
    }

    /** Picks where this mob's next strike lands in the player's combat box and tells the player. */
    private static void newStrike(Mob mob, ServerPlayer player) {
        sendStrike(mob, player, false);
    }

    private static void sendStrike(Mob mob, ServerPlayer player, boolean counter) {
        if (!mob.isAlive() || player.isRemoved()) return;
        RandomSource r = mob.getRandom();
        float x, y;
        if (r.nextFloat() < 0.12f) {
            x = 0f; y = 0f; // straight thrust
        } else {
            float angle = (r.nextInt(8) * 45f + (r.nextFloat() - 0.5f) * 24f) * Mth.DEG_TO_RAD;
            float radius = 0.6f + r.nextFloat() * 0.25f;
            x = Mth.cos(angle) * radius;
            y = Mth.sin(angle) * radius;
        }
        STRIKES.put(mob, new Strike(x, y, player.getUUID()));
        PacketDistributor.sendToPlayer(player, new StrikeTelegraphPayload(mob.getId(), x, y, counter));
    }

    static void counterAttack(Mob mob, ServerPlayer player) {
        if (holdsRanged(mob) || !mob.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE)) return;
        sendStrike(mob, player, true);
        schedule(DCConfig.MOB_COUNTER_DELAY.get(), () -> {
            if (mob.isAlive() && player.isAlive() && !player.isRemoved() && mob.level() == player.level() && !Clash.inClash(mob)
                    && mob.distanceToSqr(player) < 3.3 * 3.3 && mob.hasLineOfSight(player)) {
                mob.getLookControl().setLookAt(player);
                mob.swing(InteractionHand.MAIN_HAND);
                mob.doHurtTarget(player);
            }
        });
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        serverTicks++;
        FREEZES.removeIf(f -> f.until() < serverTicks);
        if (TASKS.isEmpty()) return;
        List<Task> due = new ArrayList<>();
        TASKS.removeIf(task -> {
            if (task.due() <= serverTicks) {
                due.add(task);
                return true;
            }
            return false;
        });
        for (Task task : due) {
            try {
                task.action().run();
            } catch (RuntimeException e) {
                DirectCombat.LOGGER.error("Scheduled combat task failed", e);
            }
        }
    }

    private static void schedule(int ticks, Runnable action) {
        TASKS.add(new Task(serverTicks + ticks, action));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        ARMS.remove(event.getEntity().getUUID());
        ACTIVE_SWING.remove(event.getEntity().getUUID());
        WEAPON_RAISED_AT.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ARMS.clear();
        ACTIVE_SWING.clear();
        STRIKES.clear();
        LAST_SWING_DIR.clear();
        GUARD_UNTIL.clear();
        OPENING_HITS.clear();
        TASKS.clear();
        WEAPON_RAISED_AT.clear();
        FREEZES.clear();
    }

    // ------------------------------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------------------------------

    /**
     * Where in the defender's combat box an attack arrives: a mob's telegraphed strike, the
     * mirrored weapon position of an attacking player, or the attacker's on-screen direction.
     */
    static float[] attackPosition(LivingEntity defender, DamageSource source) {
        Entity direct = source.getDirectEntity();
        if (direct instanceof Mob mob) {
            Strike strike = STRIKES.get(mob);
            if (strike != null && strike.target().equals(defender.getUUID())) return new float[]{strike.x(), strike.y()};
        }
        if (direct instanceof ServerPlayer attacker) {
            Swing swing = ACTIVE_SWING.get(attacker.getUUID());
            // Facing each other, the attacker's right is the defender's left.
            if (swing != null) return new float[]{-swing.tipX(), swing.tipY()};
        }
        Vec3 from = direct != null ? direct.getBoundingBox().getCenter() : source.getSourcePosition();
        if (from == null) return new float[]{0f, 0f};
        Vec3 d = from.subtract(defender.getEyePosition());
        double horizontal = Math.sqrt(d.x * d.x + d.z * d.z);
        float yawTo = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
        float pitchTo = (float) (-(Mth.atan2(d.y, horizontal) * Mth.RAD_TO_DEG));
        float relYaw = Mth.wrapDegrees(yawTo - defender.getYHeadRot());
        float relPitch = pitchTo - defender.getXRot();
        return new float[]{Mth.clamp(relYaw / 45f, -1f, 1f), Mth.clamp(-relPitch / 45f, -1f, 1f)};
    }

    private static ItemStack weaponOf(DamageSource source) {
        Entity direct = source.getDirectEntity();
        if (direct instanceof AbstractArrow arrow) {
            ItemStack weapon = arrow.getWeaponItem();
            return weapon == null ? ItemStack.EMPTY : weapon;
        }
        if (direct instanceof LivingEntity living && direct == source.getEntity()) return living.getMainHandItem();
        return ItemStack.EMPTY;
    }

    /** Pushes {@code entity} away from {@code from}. */
    private static void recoil(LivingEntity entity, Entity from, double strength) {
        entity.knockback(strength, from.getX() - entity.getX(), from.getZ() - entity.getZ());
        entity.hurtMarked = true;
    }

    private static void clang(net.minecraft.world.level.Level level, double x, double y, double z) {
        level.playSound(null, x, y, z, SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 0.35f, 1.8f);
        if (level instanceof ServerLevel server) server.sendParticles(ParticleTypes.CRIT, x, y, z, 10, 0.15, 0.15, 0.15, 0.3);
    }

    private static void feedback(ServerPlayer player, CombatFeedbackPayload.Kind kind, Entity other) {
        PacketDistributor.sendToPlayer(player, new CombatFeedbackPayload(kind, other == null ? -1 : other.getId()));
    }

    private static float finite(float f) {
        return Float.isFinite(f) ? f : 0f;
    }
}
