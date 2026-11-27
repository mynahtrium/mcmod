package com.mynahtrium.directcombat.progression;

import com.mynahtrium.directcombat.DirectCombat;
import com.mynahtrium.directcombat.combat.WeaponProfile;
import com.mynahtrium.directcombat.config.DCConfig;
import com.mynahtrium.directcombat.config.Equipment;
import com.mynahtrium.directcombat.config.ItemRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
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

    private static final EquipmentSlot[] ARMOR_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    /** Mobs that can carry a shield. */
    public static final TagKey<EntityType<?>> SHIELD_USERS = TagKey.create(Registries.ENTITY_TYPE, DirectCombat.id("shield_users"));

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
        Equipment.Snapshot gear = Equipment.get();

        // Main hand
        ItemStack main = mob.getMainHandItem();
        boolean ranged = main.getItem() instanceof ProjectileWeaponItem || main.getItem() instanceof TridentItem;
        boolean skeletonGoesMelee = mob instanceof AbstractSkeleton && !(mob instanceof WitherSkeleton) && ranged
                && r.nextFloat() < DCConfig.SKELETON_MELEE_CHANCE.get();
        if (mob instanceof Drowned && main.isEmpty()
                && r.nextFloat() < DCConfig.DROWNED_TRIDENT_CHANCE.get() + DCConfig.DROWNED_TRIDENT_CHANCE_PER_TIER.get() * tier) {
            setIfBetter(mob, EquipmentSlot.MAINHAND, enchantMaybe(level, new ItemStack(Items.TRIDENT), tier, r), true);
        } else if (!ranged || skeletonGoesMelee) {
            ItemStack weapon = pickWeapon(gear, mob, tier, r);
            if (!weapon.isEmpty()) setIfBetter(mob, EquipmentSlot.MAINHAND, enchantMaybe(level, weapon, tier, r), skeletonGoesMelee);
        } else {
            mob.setItemSlot(EquipmentSlot.MAINHAND, enchantMaybe(level, main.copy(), tier, r));
        }

        // Armor
        int pieces = Mth.clamp(tier + r.nextInt(3) - 1, 0, 4);
        if (tier == 0) pieces = r.nextFloat() < 0.45f ? 1 : 0;
        List<Integer> order = new ArrayList<>(List.of(0, 1, 2, 3));
        Collections.shuffle(order, new java.util.Random(r.nextLong()));
        Equipment.ArmorPool armorPool = gear.mobArmor().get(Mth.clamp(tier, 0, 5));
        for (int i = 0; i < pieces; i++) {
            EquipmentSlot slot = ARMOR_SLOTS[order.get(i)];
            Item piece = armorPool.pick(slot, r);
            if (piece != null) setIfBetter(mob, slot, enchantMaybe(level, new ItemStack(piece), tier, r), false);
        }

        // Off hand: a shield, or something it picked up on the way
        if (mob.getOffhandItem().isEmpty()) {
            boolean shieldUser = mob.getType().is(SHIELD_USERS) && !(mob.getMainHandItem().getItem() instanceof ProjectileWeaponItem);
            double shieldChance = DCConfig.MOB_SHIELD_CHANCE.get() + DCConfig.MOB_SHIELD_CHANCE_PER_TIER.get() * tier;
            Item shield = null;
            if (shieldUser && r.nextFloat() < shieldChance) {
                boolean weak = tier <= DCConfig.MOB_WEAK_SHIELD_MAX_TIER.get() && r.nextFloat() < DCConfig.MOB_WEAK_SHIELD_CHANCE.get();
                shield = (weak ? gear.mobWeakShields() : gear.mobShields()).pick(r, item -> true);
                if (shield == null) shield = gear.mobShields().pick(r, item -> true);
            }
            if (shield != null) mob.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(shield));
            else if (r.nextFloat() < 0.45f) mob.setItemSlot(EquipmentSlot.OFFHAND, pickTrinket(tier, r));
        }

        float hand = DCConfig.HAND_DROP_CHANCE.get().floatValue();
        float armorDrop = DCConfig.ARMOR_DROP_CHANCE.get().floatValue();
        mob.setDropChance(EquipmentSlot.MAINHAND, hand);
        mob.setDropChance(EquipmentSlot.OFFHAND, Math.min(1f, hand * 2.5f));
        for (EquipmentSlot slot : ARMOR_SLOTS) mob.setDropChance(slot, armorDrop);
    }

    /** A weapon from this tier's pool; some mobs only take axes or swords from it. */
    private static ItemStack pickWeapon(Equipment.Snapshot gear, Mob mob, int tier, RandomSource r) {
        ItemRules.Pool pool = gear.mobWeapons().get(Mth.clamp(tier, 0, 5));
        ResourceLocation type = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        Item item = null;
        if (gear.axeOnlyMobs().contains(type)) item = pool.pick(r, i -> i.builtInRegistryHolder().is(ItemTags.AXES));
        else if (gear.swordOnlyMobs().contains(type)) item = pool.pick(r, i -> i.builtInRegistryHolder().is(ItemTags.SWORDS));
        if (item == null) item = pool.pick(r, i -> true);
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    private static ItemStack pickTrinket(int tier, RandomSource r) {
        int band = Mth.clamp(tier - r.nextInt(tier + 1), 0, TRINKETS.length - 1);
        Item[] pool = TRINKETS[band];
        Item item = pool[r.nextInt(pool.length)];
        int count = item.getDefaultMaxStackSize() > 1 ? 1 + r.nextInt(Math.min(4, item.getDefaultMaxStackSize())) : 1;
        return new ItemStack(item, count);
    }

    private static ItemStack enchantMaybe(ServerLevel level, ItemStack stack, int tier, RandomSource r) {
        double chance = DCConfig.ENCHANT_CHANCE.get() + DCConfig.ENCHANT_CHANCE_PER_TIER.get() * tier;
        if (stack.isEmpty() || !stack.isEnchantable() || r.nextFloat() >= chance) return stack;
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
