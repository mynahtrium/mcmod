package com.mynahtrium.directcombat.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Server-side rules: mob gear progression and combat balance. */
public final class DCConfig {
    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();

    // --- Mob gear progression ---
    public static final ModConfigSpec.DoubleValue BLOCKS_PER_TIER;
    public static final ModConfigSpec.DoubleValue DAYS_PER_TIER;
    public static final ModConfigSpec.DoubleValue ADVANCEMENTS_PER_TIER;
    public static final ModConfigSpec.IntValue MAX_TIER;
    public static final ModConfigSpec.DoubleValue HAND_DROP_CHANCE;
    public static final ModConfigSpec.DoubleValue ARMOR_DROP_CHANCE;

    // --- Combat ---
    public static final ModConfigSpec.DoubleValue SHIELD_COVERAGE;
    public static final ModConfigSpec.DoubleValue BROKEN_SHIELD_COVERAGE;
    public static final ModConfigSpec.DoubleValue AXE_PIERCE_SWING;
    public static final ModConfigSpec.DoubleValue MOB_AXE_PIERCE_CHANCE;
    public static final ModConfigSpec.DoubleValue MOB_SHIELD_BLOCK_CHANCE;
    public static final ModConfigSpec.DoubleValue MOB_PARRY_CHANCE;
    public static final ModConfigSpec.DoubleValue MOB_ADAPT_BONUS;
    public static final ModConfigSpec.IntValue MOB_COUNTER_DELAY;
    public static final ModConfigSpec.IntValue MOB_GUARD_TICKS;
    public static final ModConfigSpec.DoubleValue PLAYER_PARRY_RADIUS;
    public static final ModConfigSpec.DoubleValue MIN_SWING_DAMAGE;
    public static final ModConfigSpec.DoubleValue MAX_SWING_DAMAGE;
    public static final ModConfigSpec.DoubleValue LEATHER_IGNITE_CHANCE;

    // --- Clashes ---
    public static final ModConfigSpec.DoubleValue CLASH_RADIUS;
    public static final ModConfigSpec.DoubleValue CLASH_STEP_SECONDS;
    public static final ModConfigSpec.DoubleValue CLASH_MIN_STEP_SECONDS;
    public static final ModConfigSpec.DoubleValue CLASH_FROM_PARRY_CHANCE;
    public static final ModConfigSpec.DoubleValue CLASH_DISARM_CHANCE;
    public static final ModConfigSpec.IntValue CLASH_OPENING_TICKS;
    public static final ModConfigSpec.DoubleValue CLASH_OPENING_BONUS;
    public static final ModConfigSpec.IntValue CLASH_COOLDOWN_TICKS;

    static {
        B.comment("How mob equipment improves. A mob's tier is the sum of three slow-growing parts:",
                "distance from world spawn, world age in days, and the nearest player's advancement count.").push("progression");
        BLOCKS_PER_TIER = B.comment("Blocks from world spawn that add one tier.").defineInRange("blocksPerTier", 1500.0, 50.0, 1_000_000.0);
        DAYS_PER_TIER = B.comment("In-game days that add one tier.").defineInRange("daysPerTier", 30.0, 1.0, 100_000.0);
        ADVANCEMENTS_PER_TIER = B.comment("Advancements (of the nearest player) that add one tier.").defineInRange("advancementsPerTier", 20.0, 1.0, 10_000.0);
        MAX_TIER = B.comment("Highest tier. 0 wood/leather, 1 stone, 2 iron/chain, 3 iron+diamond, 4 diamond, 5 netherite.").defineInRange("maxTier", 5, 0, 5);
        HAND_DROP_CHANCE = B.defineInRange("handDropChance", 0.12, 0.0, 1.0);
        ARMOR_DROP_CHANCE = B.defineInRange("armorDropChance", 0.07, 0.0, 1.0);
        B.pop();

        B.comment("Directional combat balance.").push("combat");
        SHIELD_COVERAGE = B.comment("How far (in combat-box units, box is 2 wide) a full shield reaches from its center.").defineInRange("shieldCoverage", 0.62, 0.05, 3.0);
        BROKEN_SHIELD_COVERAGE = B.defineInRange("brokenShieldCoverage", 0.40, 0.05, 3.0);
        AXE_PIERCE_SWING = B.comment("Swing strength (1.0 = a solid swing) an axe needs to split a shield.").defineInRange("axePierceSwing", 1.15, 0.0, 10.0);
        MOB_AXE_PIERCE_CHANCE = B.defineInRange("mobAxePierceChance", 0.30, 0.0, 1.0);
        MOB_SHIELD_BLOCK_CHANCE = B.comment("Base chance for a mob holding a shield to block a hit from the front. Grows with mob tier.").defineInRange("mobShieldBlockChance", 0.20, 0.0, 1.0);
        MOB_PARRY_CHANCE = B.comment("Base chance for a mob holding a melee weapon to parry. Grows with mob tier.").defineInRange("mobParryChance", 0.07, 0.0, 1.0);
        MOB_ADAPT_BONUS = B.comment("Extra block/parry chance when you repeat the same swing direction on the same mob.").defineInRange("mobAdaptBonus", 0.20, 0.0, 1.0);
        MOB_COUNTER_DELAY = B.comment("Ticks between a mob blocking you and its counterattack.").defineInRange("mobCounterDelay", 10, 1, 100);
        MOB_GUARD_TICKS = B.comment("Ticks a mob keeps its shield raised after blocking. While raised it also blocks hits from the front.").defineInRange("mobGuardTicks", 16, 0, 200);
        PLAYER_PARRY_RADIUS = B.comment("How close your moving weapon must be to an incoming strike to parry it.").defineInRange("playerParryRadius", 0.38, 0.0, 3.0);
        MIN_SWING_DAMAGE = B.comment("Damage multiplier of the weakest swing that still connects.").defineInRange("minSwingDamage", 0.30, 0.0, 10.0);
        MAX_SWING_DAMAGE = B.comment("Damage multiplier cap for the hardest swing.").defineInRange("maxSwingDamage", 1.75, 0.1, 10.0);
        LEATHER_IGNITE_CHANCE = B.comment("Per-piece chance that burning leather armor catches and keeps you burning.").defineInRange("leatherIgniteChance", 0.35, 0.0, 1.0);
        B.pop();

        B.comment("Clashes: when two weapons meet, both lock and a quick-time event decides who wins.").push("clash");
        CLASH_RADIUS = B.comment("How close (combat-box units) two weapons must meet to lock.").defineInRange("radius", 0.35, 0.0, 3.0);
        CLASH_STEP_SECONDS = B.comment("Time for each push against an equal opponent.").defineInRange("stepSeconds", 1.0, 0.1, 10.0);
        CLASH_MIN_STEP_SECONDS = B.comment("Shortest a push window can get against strong mobs.").defineInRange("minStepSeconds", 0.4, 0.05, 10.0);
        CLASH_FROM_PARRY_CHANCE = B.comment("Chance that a mob's parry turns into a clash instead.").defineInRange("fromParryChance", 0.35, 0.0, 1.0);
        CLASH_DISARM_CHANCE = B.comment("Chance a flawless clash win knocks the weapon out of a mob's hand.").defineInRange("disarmChance", 0.5, 0.0, 1.0);
        CLASH_OPENING_TICKS = B.comment("How long the winner has a free, unblockable hit.").defineInRange("openingTicks", 40, 0, 400);
        CLASH_OPENING_BONUS = B.comment("Damage multiplier of that free hit.").defineInRange("openingBonus", 1.5, 1.0, 10.0);
        CLASH_COOLDOWN_TICKS = B.comment("Ticks before the same fighter can clash again.").defineInRange("cooldownTicks", 30, 0, 1200);
        B.pop();
    }

    public static final ModConfigSpec SPEC = B.build();

    private DCConfig() {}
}
