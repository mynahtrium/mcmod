package com.mynahtrium.directcombat.progression;

import com.mynahtrium.directcombat.DirectCombat;
import com.mynahtrium.directcombat.combat.WeaponProfile;
import com.mynahtrium.directcombat.config.DCConfig;
import com.mynahtrium.directcombat.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.monster.piglin.PiglinBrute;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * Every humanoid mob spawns carrying tools and items. How good they are depends on a tier built
 * from three slow-growing parts: distance from world spawn, world age, and the nearest player's
 * advancements. Creepers and other non-humanoid mobs are left alone.
 */
@EventBusSubscriber(modid = DirectCombat.MOD_ID)
public final class MobGear {
    /** Extra entity types that should be geared (they must be able to hold items). */
    public static final TagKey<EntityType<?>> GEARED = TagKey.create(Registries.ENTITY_TYPE, DirectCombat.id("geared"));
    /** Entity types that must never be geared, even if they would be by default. */
    public static final TagKey<EntityType<?>> NO_GEAR = TagKey.create(Registries.ENTITY_TYPE, DirectCombat.id("no_gear"));

    private static final String KEY_DONE = DirectCombat.MOD_ID + ":geared";
    private static final String KEY_TIER = DirectCombat.MOD_ID + ":tier";

    // Index = material step: 0 wood, 1 stone, 2 iron, 3 iron/diamond, 4 diamond, 5 netherite.
    private static final Item[] SWORDS = {Items.WOODEN_SWORD, Items.STONE_SWORD, Items.IRON_SWORD, Items.IRON_SWORD, Items.DIAMOND_SWORD, Items.NETHERITE_SWORD};
    private static final Item[] AXES = {Items.WOODEN_AXE, Items.STONE_AXE, Items.IRON_AXE, Items.IRON_AXE, Items.DIAMOND_AXE, Items.NETHERITE_AXE};
    private static final Item[] PICKAXES = {Items.WOODEN_PICKAXE, Items.STONE_PICKAXE, Items.IRON_PICKAXE, Items.IRON_PICKAXE, Items.DIAMOND_PICKAXE, Items.NETHERITE_PICKAXE};
    private static final Item[] SHOVELS = {Items.WOODEN_SHOVEL, Items.STONE_SHOVEL, Items.IRON_SHOVEL, Items.IRON_SHOVEL, Items.DIAMOND_SHOVEL, Items.NETHERITE_SHOVEL};
    private static final Item[] HOES = {Items.WOODEN_HOE, Items.STONE_HOE, Items.IRON_HOE, Items.IRON_HOE, Items.DIAMOND_HOE, Items.NETHERITE_HOE};
    private static final Item[] GOLD_TOOLS = {Items.GOLDEN_SWORD, Items.GOLDEN_AXE, Items.GOLDEN_PICKAXE, Items.GOLDEN_SHOVEL, Items.GOLDEN_HOE};
    private static final Item[][] DIAMOND_UPGRADE = {SWORDS, AXES, PICKAXES, SHOVELS, HOES};

    // [slot][material]: 0 leather, 1 chain/gold, 2 iron/chain, 3 iron/diamond, 4 diamond, 5 netherite.
    private static final Item[][] ARMOR = {
            {Items.LEATHER_HELMET, Items.CHAINMAIL_HELMET, Items.IRON_HELMET, Items.IRON_HELMET, Items.DIAMOND_HELMET, Items.NETHERITE_HELMET},
            {Items.LEATHER_CHESTPLATE, Items.CHAINMAIL_CHESTPLATE, Items.IRON_CHESTPLATE, Items.IRON_CHESTPLATE, Items.DIAMOND_CHESTPLATE, Items.NETHERITE_CHESTPLATE},
            {Items.LEATHER_LEGGINGS, Items.CHAINMAIL_LEGGINGS, Items.IRON_LEGGINGS, Items.IRON_LEGGINGS, Items.DIAMOND_LEGGINGS, Items.NETHERITE_LEGGINGS},
            {Items.LEATHER_BOOTS, Items.CHAINMAIL_BOOTS, Items.IRON_BOOTS, Items.IRON_BOOTS, Items.DIAMOND_BOOTS, Items.NETHERITE_BOOTS}};
    private static final Item[] GOLD_ARMOR = {Items.GOLDEN_HELMET, Items.GOLDEN_CHESTPLATE, Items.GOLDEN_LEGGINGS, Items.GOLDEN_BOOTS};
    private static final Item[] DIAMOND_ARMOR = {Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS};
    private static final Item[] CHAIN_ARMOR = {Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS};
    private static final EquipmentSlot[] ARMOR_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    /** Small things a mob might carry in its off hand, by minimum tier. */
    private static final Item[][] TRINKETS = {
            {Items.STICK, Items.TORCH, Items.BREAD, Items.ROTTEN_FLESH, Items.BONE, Items.FLINT, Items.COBBLESTONE, Items.APPLE, Items.WHEAT_SEEDS},
            {Items.COAL, Items.ARROW, Items.STRING, Items.COOKED_BEEF, Items.LEATHER, Items.CANDLE},
            {Items.IRON_INGOT, Items.GOLD_NUGGET, Items.LANTERN, Items.GOLDEN_CARROT, Items.REDSTONE},
            {Items.GOLD_INGOT, Items.EMERALD, Items.ENDER_PEARL, Items.LAPIS_LAZULI},
            {Items.DIAMOND, Items.GOLDEN_APPLE, Items.EXPERIENCE_BOTTLE},
            {Items.NETHERITE_SCRAP, Items.ENCHANTED_GOLDEN_APPLE}};

    private MobGear() {}

    public static boolean canWearGear(Mob mob) {
        EntityType<?> type = mob.getType();
        if (type.is(NO_GEAR)) return false;
        return mob instanceof Zombie || mob instanceof AbstractSkeleton || mob instanceof AbstractPiglin
                || mob instanceof Vindicator || mob instanceof Pillager || mob instanceof Vex || type.is(GEARED);
    }

    public static int tierOf(Mob mob) {
        return mob.getPersistentData().getInt(KEY_TIER);
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof Mob mob)) return;
        if (!canWearGear(mob)) return;
        CompoundTag data = mob.getPersistentData();
        if (data.getBoolean(KEY_DONE)) return; // also gears mobs from world generation and older saves, once
        data.putBoolean(KEY_DONE, true);
        if (mob.isPersistenceRequired() && mob.hasCustomName()) return; // leave named pets/props alone
        int tier = rollTier(level, mob);
        data.putInt(KEY_TIER, tier);
        equip(level, mob, tier, mob.getRandom());
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        AdvancementCounter.forget(event.getEntity().getUUID());
    }

    /** The progression score, before randomness. Each whole number is one tier. */
    public static double score(ServerLevel level, double x, double z, Player nearest) {
        BlockPos spawn = level.getSharedSpawnPos();
        double distance = Math.sqrt(Mth.square(x - spawn.getX()) + Mth.square(z - spawn.getZ()));
        if (level.dimension() == Level.NETHER) distance *= 8.0; // a nether block is eight overworld blocks
        else if (level.dimension() == Level.END) distance = Math.max(distance, 1000.0);
        double days = level.getDayTime() / 24000.0;
        int advancements = nearest instanceof ServerPlayer sp ? AdvancementCounter.count(sp) : 0;
        return distance / DCConfig.BLOCKS_PER_TIER.get()
                + days / DCConfig.DAYS_PER_TIER.get()
                + advancements / DCConfig.ADVANCEMENTS_PER_TIER.get();
    }

    private static int rollTier(ServerLevel level, Mob mob) {
        RandomSource r = mob.getRandom();
        double score = score(level, mob.getX(), mob.getZ(), level.getNearestPlayer(mob, 128.0));
        double rolled = score * (0.65 + r.nextDouble() * 0.5);
        if (r.nextFloat() < 0.08f) rolled += 1.0; // the odd veteran
        return Mth.clamp(Mth.floor(rolled), 0, DCConfig.MAX_TIER.get());
    }

    private static void equip(ServerLevel level, Mob mob, int tier, RandomSource r) {
        // Main hand
        ItemStack main = mob.getMainHandItem();
        boolean ranged = main.getItem() instanceof ProjectileWeaponItem || main.getItem() instanceof TridentItem;
        boolean skeletonGoesMelee = mob instanceof AbstractSkeleton && !(mob instanceof WitherSkeleton) && ranged && r.nextFloat() < 0.25f;
        if (mob instanceof Drowned && main.isEmpty() && r.nextFloat() < 0.08f + 0.03f * tier) {
            setIfBetter(mob, EquipmentSlot.MAINHAND, enchantMaybe(level, new ItemStack(Items.TRIDENT), tier, r), true);
        } else if (!ranged || skeletonGoesMelee) {
            setIfBetter(mob, EquipmentSlot.MAINHAND, enchantMaybe(level, pickWeapon(mob, tier, r), tier, r), skeletonGoesMelee);
        } else {
            mob.setItemSlot(EquipmentSlot.MAINHAND, enchantMaybe(level, main.copy(), tier, r));
        }

        // Armor
        int pieces = Mth.clamp(tier + r.nextInt(3) - 1, 0, 4);
        if (tier == 0) pieces = r.nextFloat() < 0.45f ? 1 : 0;
        List<Integer> order = new ArrayList<>(List.of(0, 1, 2, 3));
        Collections.shuffle(order, new java.util.Random(r.nextLong()));
        for (int i = 0; i < pieces; i++) {
            int slot = order.get(i);
            ItemStack armor = new ItemStack(pickArmor(slot, tier, r));
            setIfBetter(mob, ARMOR_SLOTS[slot], enchantMaybe(level, armor, tier, r), false);
        }

        // Off hand: a shield, or something it picked up on the way
        if (mob.getOffhandItem().isEmpty()) {
            boolean shieldUser = (mob instanceof Zombie && !(mob instanceof Drowned)) || mob instanceof AbstractPiglin
                    || mob instanceof Vindicator || mob instanceof WitherSkeleton
                    || (mob instanceof AbstractSkeleton && !(mob.getMainHandItem().getItem() instanceof ProjectileWeaponItem));
            if (shieldUser && r.nextFloat() < 0.08f + 0.06f * tier) {
                Item shield = tier <= 1 && r.nextFloat() < 0.35f ? ModItems.BROKEN_SHIELD.get() : Items.SHIELD;
                mob.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(shield));
            } else if (r.nextFloat() < 0.45f) {
                mob.setItemSlot(EquipmentSlot.OFFHAND, pickTrinket(tier, r));
            }
        }

        float hand = DCConfig.HAND_DROP_CHANCE.get().floatValue();
        float armorDrop = DCConfig.ARMOR_DROP_CHANCE.get().floatValue();
        mob.setDropChance(EquipmentSlot.MAINHAND, hand);
        mob.setDropChance(EquipmentSlot.OFFHAND, Math.min(1f, hand * 2.5f));
        for (EquipmentSlot slot : ARMOR_SLOTS) mob.setDropChance(slot, armorDrop);
    }

    /** Material step for a tier: usually the tier itself, sometimes one below. */
    private static int material(int tier, RandomSource r) {
        int m = tier - (r.nextFloat() < 0.35f ? 1 : 0);
        return Mth.clamp(m, 0, 5);
    }

    private static ItemStack pickWeapon(Mob mob, int tier, RandomSource r) {
        int m = material(tier, r);
        int type;
        if (mob instanceof Vindicator || mob instanceof PiglinBrute) type = 1;
        else if (mob instanceof Vex) type = 0;
        else {
            int roll = r.nextInt(100);
            type = roll < 36 ? 0 : roll < 60 ? 1 : roll < 73 ? 2 : roll < 88 ? 3 : 4;
            if (tier >= 4 && r.nextFloat() < 0.04f) return new ItemStack(Items.MACE);
        }
        Item item = DIAMOND_UPGRADE[type][m];
        if ((m == 2 && r.nextFloat() < 0.25f) || (mob instanceof AbstractPiglin && m <= 3 && r.nextFloat() < 0.6f)) item = GOLD_TOOLS[type];
        if (m == 3 && r.nextFloat() < 0.5f) item = DIAMOND_UPGRADE[type][4];
        return new ItemStack(item);
    }

    private static Item pickArmor(int slot, int tier, RandomSource r) {
        int m = material(tier, r);
        if (m == 1 && r.nextFloat() < 0.4f) return GOLD_ARMOR[slot];
        if (m == 1 && r.nextFloat() < 0.3f) return ARMOR[slot][0];
        if (m == 2 && r.nextFloat() < 0.3f) return CHAIN_ARMOR[slot];
        if (m == 3 && r.nextFloat() < 0.45f) return DIAMOND_ARMOR[slot];
        return ARMOR[slot][m];
    }

    private static ItemStack pickTrinket(int tier, RandomSource r) {
        int band = Mth.clamp(tier - r.nextInt(tier + 1), 0, TRINKETS.length - 1);
        Item[] pool = TRINKETS[band];
        Item item = pool[r.nextInt(pool.length)];
        int count = item.getDefaultMaxStackSize() > 1 ? 1 + r.nextInt(Math.min(4, item.getDefaultMaxStackSize())) : 1;
        return new ItemStack(item, count);
    }

    private static ItemStack enchantMaybe(ServerLevel level, ItemStack stack, int tier, RandomSource r) {
        if (stack.isEmpty() || !stack.isEnchantable() || r.nextFloat() >= 0.04f + 0.08f * tier) return stack;
        var pool = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getTag(EnchantmentTags.ON_MOB_SPAWN_EQUIPMENT);
        return EnchantmentHelper.enchantItem(r, stack, 5 + tier * 5 + r.nextInt(6), level.registryAccess(), pool.isPresent() ? Optional.of(pool.get()) : Optional.empty());
    }

    /** Equips only if it is an upgrade, so spawn gear (a wither skeleton's sword, a piglin's crossbow) isn't downgraded. */
    private static void setIfBetter(Mob mob, EquipmentSlot slot, ItemStack candidate, boolean force) {
        ItemStack current = mob.getItemBySlot(slot);
        if (force || current.isEmpty() || rank(candidate) > rank(current)) mob.setItemSlot(slot, candidate);
    }

    private static int rank(ItemStack stack) {
        if (stack.isEmpty()) return -1;
        Item item = stack.getItem();
        if (item instanceof ArmorItem armor) return WeaponProfile.armorHardness(armor.getMaterial());
        if (item instanceof TieredItem tiered) {
            Tier t = tiered.getTier();
            if (t == Tiers.WOOD) return 0;
            if (t == Tiers.GOLD || t == Tiers.STONE) return 1;
            if (t == Tiers.IRON) return 2;
            if (t == Tiers.DIAMOND) return 4;
            if (t == Tiers.NETHERITE) return 5;
            return 2;
        }
        return item instanceof MaceItem ? 5 : 3; // bows, crossbows, tridents and the like are kept unless beaten
    }
}
