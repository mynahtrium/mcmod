package com.mynahtrium.directcombat.config;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.ArrayList;
import java.util.List;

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
    public static final ModConfigSpec.IntValue PERFECT_PARRY_TICKS;
    public static final ModConfigSpec.IntValue PERFECT_PARRY_STUN_TICKS;
    public static final ModConfigSpec.DoubleValue PARRY_FREEZE_RADIUS;
    public static final ModConfigSpec.IntValue PARRY_FREEZE_TICKS;
    public static final ModConfigSpec.DoubleValue MIN_SWING_DAMAGE;
    public static final ModConfigSpec.DoubleValue MAX_SWING_DAMAGE;
    public static final ModConfigSpec.DoubleValue LEATHER_IGNITE_CHANCE;

    // --- Equipment: what counts as which tool ---
    public static final ModConfigSpec.ConfigValue<List<? extends String>> MELEE_WEAPONS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> CLASH_TOOLS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> BOWS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> SHIELDS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> BROKEN_SHIELDS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> SHIELD_SPLITTERS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> WEIGHTS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> MATERIAL_WEIGHTS;
    public static final ModConfigSpec.DoubleValue DEFAULT_WEIGHT;
    public static final ModConfigSpec.DoubleValue EMPTY_HAND_WEIGHT;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> PIERCE_LEVELS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> ARMOR_HARDNESS;
    public static final ModConfigSpec.IntValue DEFAULT_ARMOR_HARDNESS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> FLAMMABLE_ARMOR;

    // --- Mob gear: what mobs are handed ---
    public static final List<ModConfigSpec.ConfigValue<List<? extends String>>> MOB_WEAPONS = new ArrayList<>();
    public static final List<ModConfigSpec.ConfigValue<List<? extends String>>> MOB_ARMOR = new ArrayList<>();
    public static final ModConfigSpec.ConfigValue<List<? extends String>> MOB_SHIELDS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> MOB_WEAK_SHIELDS;
    public static final ModConfigSpec.DoubleValue MOB_SHIELD_CHANCE;
    public static final ModConfigSpec.DoubleValue MOB_SHIELD_CHANCE_PER_TIER;
    public static final ModConfigSpec.IntValue MOB_WEAK_SHIELD_MAX_TIER;
    public static final ModConfigSpec.DoubleValue MOB_WEAK_SHIELD_CHANCE;
    public static final ModConfigSpec.DoubleValue SKELETON_MELEE_CHANCE;
    public static final ModConfigSpec.DoubleValue DROWNED_TRIDENT_CHANCE;
    public static final ModConfigSpec.DoubleValue DROWNED_TRIDENT_CHANCE_PER_TIER;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> AXE_ONLY_MOBS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> SWORD_ONLY_MOBS;
    public static final ModConfigSpec.DoubleValue ENCHANT_CHANCE;
    public static final ModConfigSpec.DoubleValue ENCHANT_CHANCE_PER_TIER;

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

        B.comment("Perfect parries: raise your shield, or your weapon into the strike, just as a hit lands.").push("parry");
        PERFECT_PARRY_TICKS = B.comment("How recently (ticks) the shield or weapon must have been raised when the hit lands. 0 turns perfect parries off.")
                .defineInRange("windowTicks", 4, 0, 40);
        PERFECT_PARRY_STUN_TICKS = B.comment("How long a perfectly parried mob is slowed. The parrier also gets a clash opening (see [clash]).")
                .defineInRange("stunTicks", 40, 0, 400);
        PARRY_FREEZE_RADIUS = B.comment("Radius (blocks) around the parrier in which time stops and players see the white flash.")
                .defineInRange("freezeRadius", 30.0, 0.0, 128.0);
        PARRY_FREEZE_TICKS = B.comment("How long time stops, in ticks (20 ticks = 1 s). Players are never frozen.")
                .defineInRange("freezeTicks", 5, 0, 100);
        B.pop();
    }

    static {
        B.comment("Which items are which kind of tool, and their physical properties.",
                "Item entries: an id (minecraft:iron_sword), a tag (#minecraft:axes) or a pattern (minecraft:netherite_*).",
                "Lists of entry=value use the first entry that matches.").push("equipment");
        MELEE_WEAPONS = list("meleeWeapons", "Weapons that trigger combat stance and can parry.",
                List.of("#minecraft:swords", "#minecraft:axes", "#c:tools/spear", "#c:tools/mace", "#c:tools/melee_weapon"));
        CLASH_TOOLS = list("clashTools", "Tools that can lock blades in a clash, in addition to melee weapons.",
                List.of("#minecraft:pickaxes", "#minecraft:shovels", "#minecraft:hoes"));
        BOWS = list("bows", "Bows that use the pull-back draw. They must behave like the vanilla bow.", List.of("#c:tools/bow"));
        SHIELDS = list("shields", "Shields that block directionally (they must also be able to block in vanilla).", List.of("#c:tools/shield"));
        BROKEN_SHIELDS = list("brokenShields", "Shields that count as broken: smaller cover, faster, knock the holder back.", List.of("directcombat:broken_shield"));
        SHIELD_SPLITTERS = list("shieldSplitters", "Tools that split shields with a hard hit.", List.of("#minecraft:axes"));
        WEIGHTS = valuedList("weights", "Base weight of held items. 1.0 is a sword. Heavier moves slower and hits harder.",
                List.of("#c:tools/mace=1.9", "#minecraft:axes=1.45", "#c:tools/spear=1.3", "#minecraft:pickaxes=1.25",
                        "#minecraft:swords=1.0", "#minecraft:shovels=0.95", "#minecraft:hoes=0.85",
                        "directcombat:broken_shield=0.65", "#c:tools/shield=1.2", "#c:tools/bow=0.9", "#c:tools/crossbow=0.9"));
        MATERIAL_WEIGHTS = valuedList("materialWeights", "Multiplier on the base weight by material.",
                List.of("minecraft:wooden_*=0.8", "minecraft:stone_*=1.1", "minecraft:golden_*=0.9",
                        "minecraft:diamond_*=1.05", "minecraft:netherite_*=1.2"));
        DEFAULT_WEIGHT = B.comment("Weight of any other held item.").defineInRange("defaultWeight", 0.75, 0.05, 20.0);
        EMPTY_HAND_WEIGHT = B.defineInRange("emptyHandWeight", 0.6, 0.05, 20.0);
        PIERCE_LEVELS = valuedList("pierceLevels", "How much armor a weapon (or the launcher of a projectile) punches through.",
                "It ignores every armor piece whose hardness is at or below this level.",
                List.of("#minecraft:pickaxes=2", "#c:tools/spear=2", "#c:tools/crossbow=2", "#minecraft:swords=1", "#minecraft:axes=1"));
        ARMOR_HARDNESS = idNumberList("armorHardness", "Hardness of armor materials, by armor material id.",
                List.of("minecraft:leather=1", "minecraft:gold=1", "minecraft:chain=2", "minecraft:turtle=2",
                        "minecraft:iron=3", "minecraft:diamond=4", "minecraft:armadillo=4", "minecraft:netherite=5"));
        DEFAULT_ARMOR_HARDNESS = B.comment("Hardness of armor materials not listed above.").defineInRange("defaultArmorHardness", 3, 0, 100);
        FLAMMABLE_ARMOR = B.comment("Armor material ids that catch fire.")
                .defineListAllowEmpty("flammableArmor", List.of("minecraft:leather"), () -> "minecraft:leather",
                        o -> o instanceof String str && net.minecraft.resources.ResourceLocation.tryParse(str) != null);
        B.pop();

        B.comment("What mobs are handed when they spawn. Pools are item=weight; higher weight is picked more often.").push("mobGear");
        List<List<String>> weapons = DefaultGear.weapons();
        List<List<String>> armor = DefaultGear.armor();
        for (int t = 0; t <= 5; t++) {
            MOB_WEAPONS.add(B.comment("Weapons for tier " + t + " mobs.")
                    .defineListAllowEmpty("tier" + t + "Weapons", weapons.get(t), () -> "minecraft:wooden_sword=1", ItemRules::validIdNumber));
            MOB_ARMOR.add(B.comment("Armor sets for tier " + t + " mobs: an item id prefix (minecraft:iron gives minecraft:iron_helmet, ...) = weight.")
                    .defineListAllowEmpty("tier" + t + "Armor", armor.get(t), () -> "minecraft:leather=1", ItemRules::validIdNumber));
        }
        MOB_SHIELDS = B.comment("Shields mobs carry.").defineListAllowEmpty("shields", List.of("minecraft:shield=1"), () -> "minecraft:shield=1", ItemRules::validIdNumber);
        MOB_WEAK_SHIELDS = B.comment("Shields low-tier mobs sometimes carry instead.").defineListAllowEmpty("weakShields", List.of("directcombat:broken_shield=1"), () -> "directcombat:broken_shield=1", ItemRules::validIdNumber);
        MOB_SHIELD_CHANCE = B.comment("Chance a shield-using mob gets a shield (mobs in the directcombat:shield_users entity tag).").defineInRange("shieldChance", 0.08, 0.0, 1.0);
        MOB_SHIELD_CHANCE_PER_TIER = B.defineInRange("shieldChancePerTier", 0.06, 0.0, 1.0);
        MOB_WEAK_SHIELD_MAX_TIER = B.comment("Highest tier that can get a weak shield.").defineInRange("weakShieldMaxTier", 1, -1, 5);
        MOB_WEAK_SHIELD_CHANCE = B.defineInRange("weakShieldChance", 0.35, 0.0, 1.0);
        SKELETON_MELEE_CHANCE = B.comment("Chance a skeleton trades its bow for a melee weapon.").defineInRange("skeletonMeleeChance", 0.25, 0.0, 1.0);
        DROWNED_TRIDENT_CHANCE = B.comment("Chance an unarmed drowned gets a trident.").defineInRange("drownedTridentChance", 0.08, 0.0, 1.0);
        DROWNED_TRIDENT_CHANCE_PER_TIER = B.defineInRange("drownedTridentChancePerTier", 0.03, 0.0, 1.0);
        AXE_ONLY_MOBS = B.comment("Entity types that only take axes from the weapon pool (if the pool has any).")
                .defineListAllowEmpty("axeOnlyMobs", List.of("minecraft:vindicator", "minecraft:piglin_brute"), () -> "minecraft:vindicator", o -> o instanceof String);
        SWORD_ONLY_MOBS = B.comment("Entity types that only take swords from the weapon pool (if the pool has any).")
                .defineListAllowEmpty("swordOnlyMobs", List.of("minecraft:vex"), () -> "minecraft:vex", o -> o instanceof String);
        ENCHANT_CHANCE = B.comment("Chance each piece of gear is enchanted.").defineInRange("enchantChance", 0.04, 0.0, 1.0);
        ENCHANT_CHANCE_PER_TIER = B.defineInRange("enchantChancePerTier", 0.08, 0.0, 1.0);
        B.pop();
    }

    private static ModConfigSpec.ConfigValue<List<? extends String>> list(String name, String comment, List<String> defaults) {
        return B.comment(comment).defineListAllowEmpty(name, defaults, () -> "minecraft:stick", ItemRules::validItemEntry);
    }

    private static ModConfigSpec.ConfigValue<List<? extends String>> valuedList(String name, String comment, List<String> defaults) {
        return B.comment(comment).defineListAllowEmpty(name, defaults, () -> "minecraft:stick=1", ItemRules::validValuedEntry);
    }

    private static ModConfigSpec.ConfigValue<List<? extends String>> valuedList(String name, String comment, String comment2, List<String> defaults) {
        return B.comment(comment, comment2).defineListAllowEmpty(name, defaults, () -> "minecraft:stick=1", ItemRules::validValuedEntry);
    }

    private static ModConfigSpec.ConfigValue<List<? extends String>> idNumberList(String name, String comment, List<String> defaults) {
        return B.comment(comment).defineListAllowEmpty(name, defaults, () -> "minecraft:leather=1", ItemRules::validIdNumber);
    }

    public static final ModConfigSpec SPEC = B.build();

    private DCConfig() {}
}
