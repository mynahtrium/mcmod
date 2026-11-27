package com.mynahtrium.directcombat.combat;

import com.mynahtrium.directcombat.DirectCombat;
import com.mynahtrium.directcombat.config.DCConfig;
import com.mynahtrium.directcombat.network.ClashEndPayload;
import com.mynahtrium.directcombat.network.ClashStartPayload;
import com.mynahtrium.directcombat.network.ClashStepPayload;
import com.mynahtrium.directcombat.progression.MobGear;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.*;

/**
 * Two weapons met and locked. Each player in the clash gets a short sequence of directions to
 * push their weapon in, against the opponent's weight. Finish the sequence first and you throw the
 * opponent off balance (and may disarm a mob); fail or run out of time and you are thrown instead.
 *
 * <p>Against a mob only the player has a sequence: the mob's strength sets how long and how hard
 * it is. Between two players, each has their own sequence and the first to finish wins.
 */
@EventBusSubscriber(modid = DirectCombat.MOD_ID)
public final class Clash {
    /** Extra ticks the server allows per step for network delay. */
    private static final int GRACE_TICKS = 8;
    private static final ResourceLocation LOCK_MODIFIER = DirectCombat.id("clash_lock");

    private static final Map<Integer, Clash> ACTIVE = new HashMap<>();
    private static final Map<Entity, Long> COOLDOWN_UNTIL = new WeakHashMap<>();
    private static final Map<UUID, Opening> OPENINGS = new HashMap<>();
    private static int nextId = 1;

    private record Opening(int targetId, long until) {}

    /** One player's half of a clash. */
    private static final class Side {
        final ServerPlayer player;
        final byte[] directions;
        final int[] durations;
        int progress;
        long deadline;
        boolean failed;
        boolean flawless = true;

        Side(ServerPlayer player, byte[] directions, int[] durations, long now) {
            this.player = player;
            this.directions = directions;
            this.durations = durations;
            this.deadline = now + durations[0] + GRACE_TICKS;
        }

        boolean finished() {
            return progress >= directions.length;
        }
    }

    private final int id;
    private final Side first;
    /** Present only when the opponent is a player too. */
    @Nullable
    private final Side second;
    private final LivingEntity opponent;
    private final long maxEnd;
    private boolean done;

    private Clash(int id, Side first, @Nullable Side second, LivingEntity opponent, long maxEnd) {
        this.id = id;
        this.first = first;
        this.second = second;
        this.opponent = opponent;
        this.maxEnd = maxEnd;
    }

    // ------------------------------------------------------------------------------------------
    // Queries used by the damage code
    // ------------------------------------------------------------------------------------------

    /** Melee weapons and the configured clash tools can clash; shields, bows and bare hands can't. */
    public static boolean canClash(ItemStack stack) {
        return WeaponProfile.canClash(stack);
    }

    @Nullable
    private static Clash of(Entity entity) {
        for (Clash clash : ACTIVE.values()) {
            if (clash.first.player == entity || clash.opponent == entity) return clash;
        }
        return null;
    }

    public static boolean inClash(Entity entity) {
        return of(entity) != null;
    }

    /** True while these two are locked together: neither can hurt the other. */
    public static boolean areLocked(Entity a, Entity b) {
        Clash clash = of(a);
        return clash != null && (clash.first.player == b || clash.opponent == b);
    }

    /** Gives the player a free, unblockable hit on the target, as if they had won a clash. */
    public static void grantOpening(ServerPlayer player, Entity target) {
        OPENINGS.put(player.getUUID(), new Opening(target.getId(), player.server.getTickCount() + DCConfig.CLASH_OPENING_TICKS.get()));
    }

    /** If the attacker won a clash against this target recently, use up that opening. */
    public static boolean consumeOpening(ServerPlayer attacker, Entity target) {
        Opening opening = OPENINGS.get(attacker.getUUID());
        if (opening == null || opening.targetId() != target.getId()) return false;
        OPENINGS.remove(attacker.getUUID());
        return attacker.server.getTickCount() <= opening.until();
    }

    // ------------------------------------------------------------------------------------------
    // Starting
    // ------------------------------------------------------------------------------------------

    /**
     * Locks {@code player} and {@code opponent} at (x, y) in the player's combat box.
     * Returns false (and changes nothing) if either is busy, cooling down, or not armed.
     */
    public static boolean start(ServerPlayer player, LivingEntity opponent, float x, float y) {
        if (!player.isAlive() || !opponent.isAlive() || player == opponent) return false;
        if (!canClash(player.getMainHandItem()) || !canClash(opponent.getMainHandItem())) return false;
        if (inClash(player) || inClash(opponent)) return false;
        long now = player.server.getTickCount();
        if (COOLDOWN_UNTIL.getOrDefault(player, 0L) > now || COOLDOWN_UNTIL.getOrDefault(opponent, 0L) > now) return false;

        RandomSource random = player.getRandom();
        float myWeight = WeaponProfile.weight(player.getMainHandItem());
        float theirWeight = WeaponProfile.weight(opponent.getMainHandItem());
        int id = nextId++;

        Side first;
        Side second = null;
        float firstResistance;
        if (opponent instanceof ServerPlayer other) {
            first = newSide(player, 2, stepTicks(myWeight, theirWeight, 0), random, now);
            second = newSide(other, 2, stepTicks(theirWeight, myWeight, 0), random, now);
            firstResistance = resistance(myWeight, theirWeight);
        } else {
            int tier = opponent instanceof Mob mob ? MobGear.tierOf(mob) : 0;
            int steps = 1 + (tier >= 2 ? 1 : 0) + (tier >= 4 ? 1 : 0);
            first = newSide(player, steps, stepTicks(myWeight, theirWeight, tier), random, now);
            firstResistance = resistance(myWeight, theirWeight) * (1f + 0.1f * tier);
        }

        long longest = Math.max(total(first), second == null ? 0 : total(second));
        Clash clash = new Clash(id, first, second, opponent, now + longest + GRACE_TICKS * 4L + 20);
        ACTIVE.put(id, clash);

        lock(player);
        lock(opponent);
        if (opponent instanceof Mob mob) mob.getNavigation().stop();

        float cx = Mth.clamp(x, -0.5f, 0.5f), cy = Mth.clamp(y, -0.5f, 0.5f);
        PacketDistributor.sendToPlayer(player, new ClashStartPayload(id, opponent.getId(), cx, cy, firstResistance, first.directions, first.durations));
        if (second != null) {
            // The other player sees the meeting point mirrored, as with any player-vs-player position.
            PacketDistributor.sendToPlayer(second.player, new ClashStartPayload(id, player.getId(), -cx, cy,
                    resistance(theirWeight, myWeight), second.directions, second.durations));
        }
        Vec3 mid = player.getEyePosition().add(opponent.getEyePosition()).scale(0.5);
        ServerLevel level = player.serverLevel();
        level.playSound(null, mid.x, mid.y, mid.z, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.5f, 1.6f);
        level.sendParticles(ParticleTypes.CRIT, mid.x, mid.y, mid.z, 18, 0.1, 0.1, 0.1, 0.4);
        return true;
    }

    private static Side newSide(ServerPlayer player, int steps, int ticks, RandomSource random, long now) {
        byte[] dirs = new byte[steps];
        int[] durs = new int[steps];
        int last = -1;
        for (int i = 0; i < steps; i++) {
            int d;
            do {
                d = random.nextInt(8);
            } while (d == last);
            dirs[i] = (byte) d;
            durs[i] = ticks;
            last = d;
        }
        return new Side(player, dirs, durs, now);
    }

    /** Push window: shorter against heavier weapons and tougher mobs. */
    private static int stepTicks(float myWeight, float theirWeight, int tier) {
        double seconds = DCConfig.CLASH_STEP_SECONDS.get() * Mth.clamp(Math.sqrt(myWeight / theirWeight), 0.6, 1.4) - 0.06 * tier;
        seconds = Math.max(seconds, DCConfig.CLASH_MIN_STEP_SECONDS.get());
        return Math.max(2, (int) Math.round(seconds * 20.0));
    }

    /** How hard the opponent shoves your weapon back, in box units per second. */
    private static float resistance(float myWeight, float theirWeight) {
        return Mth.clamp(0.6f * theirWeight / myWeight, 0.2f, 1.5f);
    }

    private static long total(Side side) {
        long sum = 0;
        for (int d : side.durations) sum += d + GRACE_TICKS;
        return sum;
    }

    // ------------------------------------------------------------------------------------------
    // Progress
    // ------------------------------------------------------------------------------------------

    public static void onStep(ClashStepPayload payload, Player p) {
        if (!(p instanceof ServerPlayer player)) return;
        Clash clash = ACTIVE.get(payload.clashId());
        if (clash == null || clash.done) return;
        Side side = clash.sideOf(player);
        if (side == null || side.failed || side.finished() || payload.step() != side.progress) return;
        long now = player.server.getTickCount();
        if (!payload.success() || now > side.deadline) {
            side.failed = true;
        } else {
            if (!(payload.timeLeft() >= 0.4f)) side.flawless = false;
            side.progress++;
            if (!side.finished()) side.deadline = now + side.durations[side.progress] + GRACE_TICKS;
        }
        clash.evaluate(now);
    }

    @Nullable
    private Side sideOf(ServerPlayer player) {
        if (first.player == player) return first;
        if (second != null && second.player == player) return second;
        return null;
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (ACTIVE.isEmpty()) return;
        long now = event.getServer().getTickCount();
        for (Clash clash : new ArrayList<>(ACTIVE.values())) {
            if (clash.opponent instanceof Mob mob) mob.getNavigation().stop();
            for (Side side : clash.sides()) {
                if (!side.failed && !side.finished() && now > side.deadline) side.failed = true;
            }
            clash.evaluate(now);
        }
        OPENINGS.values().removeIf(o -> o.until() < now);
    }

    private List<Side> sides() {
        return second == null ? List.of(first) : List.of(first, second);
    }

    private void evaluate(long now) {
        if (done) return;
        LivingEntity a = first.player;
        if (!a.isAlive() || a.isRemoved() || !opponent.isAlive() || opponent.isRemoved()
                || a.level() != opponent.level() || a.distanceToSqr(opponent) > 36.0 || now > maxEnd) {
            finish(now, null, null, false);
            return;
        }
        if (second == null) {
            if (first.finished()) finish(now, a, opponent, first.flawless);
            else if (first.failed) finish(now, opponent, a, false);
            return;
        }
        if (first.finished()) finish(now, a, opponent, first.flawless);
        else if (second.finished()) finish(now, opponent, a, second.flawless);
        else if (first.failed && second.failed) finish(now, null, null, false);
        else if (first.failed) finish(now, opponent, a, false);
        else if (second.failed) finish(now, a, opponent, false);
    }

    // ------------------------------------------------------------------------------------------
    // Ending
    // ------------------------------------------------------------------------------------------

    /** {@code winner == null} means a draw (or the clash was broken off). */
    private void finish(long now, @Nullable LivingEntity winner, @Nullable LivingEntity loser, boolean flawless) {
        done = true;
        ACTIVE.remove(id);
        LivingEntity a = first.player;
        unlock(a);
        unlock(opponent);
        int cooldown = DCConfig.CLASH_COOLDOWN_TICKS.get();
        COOLDOWN_UNTIL.put(a, now + cooldown);
        COOLDOWN_UNTIL.put(opponent, now + cooldown);

        if (winner == null || loser == null) {
            stagger(a, opponent, 0.4, 10);
            stagger(opponent, a, 0.4, 10);
            send(a, ClashEndPayload.Outcome.DRAW);
            send(opponent, ClashEndPayload.Outcome.DRAW);
            return;
        }

        ServerLevel level = (ServerLevel) winner.level();
        level.playSound(null, loser.getX(), loser.getEyeY(), loser.getZ(), SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 0.6f, 1.3f);
        level.sendParticles(ParticleTypes.CRIT, loser.getX(), loser.getEyeY() - 0.3, loser.getZ(), 14, 0.2, 0.2, 0.2, 0.3);

        stagger(loser, winner, 0.65, 30);
        ItemStack loserWeapon = loser.getMainHandItem();
        if (!loserWeapon.isEmpty() && loserWeapon.isDamageableItem()) loserWeapon.hurtAndBreak(2, loser, EquipmentSlot.MAINHAND);

        boolean disarmed = false;
        if (loser instanceof Mob mob && flawless && mob.getRandom().nextFloat() < DCConfig.CLASH_DISARM_CHANCE.get()) {
            ItemStack weapon = mob.getMainHandItem();
            if (!weapon.isEmpty()) {
                var dropped = mob.spawnAtLocation(weapon.copy(), mob.getBbHeight() * 0.7f);
                if (dropped != null) {
                    Vec3 away = mob.position().subtract(winner.position()).normalize().scale(0.3);
                    dropped.setDeltaMovement(away.x, 0.3, away.z);
                }
                mob.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                disarmed = true;
            }
        }

        if (winner instanceof ServerPlayer wp) {
            OPENINGS.put(wp.getUUID(), new Opening(loser.getId(), now + DCConfig.CLASH_OPENING_TICKS.get()));
            send(wp, disarmed ? ClashEndPayload.Outcome.WON_DISARM : ClashEndPayload.Outcome.WON);
        }
        if (loser instanceof ServerPlayer lp) {
            lp.resetAttackStrengthTicker();
            send(lp, ClashEndPayload.Outcome.LOST);
            if (winner instanceof Mob mob) ServerCombat.counterAttack(mob, lp);
        }
    }

    private void send(LivingEntity entity, ClashEndPayload.Outcome outcome) {
        if (entity instanceof ServerPlayer player) PacketDistributor.sendToPlayer(player, new ClashEndPayload(id, outcome));
    }

    private static void stagger(LivingEntity entity, Entity from, double knockback, int slowTicks) {
        entity.knockback(knockback, from.getX() - entity.getX(), from.getZ() - entity.getZ());
        entity.hurtMarked = true;
        entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, slowTicks, 2, false, false));
        if (entity instanceof Mob mob) mob.getNavigation().stop();
    }

    /** Locked fighters can barely move. */
    private static void lock(LivingEntity entity) {
        AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && !speed.hasModifier(LOCK_MODIFIER)) {
            speed.addTransientModifier(new AttributeModifier(LOCK_MODIFIER, -0.85, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    private static void unlock(LivingEntity entity) {
        AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(LOCK_MODIFIER);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Clash clash = of(event.getEntity());
        if (clash != null) clash.finish(event.getEntity().getServer().getTickCount(), null, null, false);
        OPENINGS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ACTIVE.clear();
        COOLDOWN_UNTIL.clear();
        OPENINGS.clear();
    }
}
