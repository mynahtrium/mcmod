package com.mynahtrium.directcombat.config;

import com.mynahtrium.directcombat.DirectCombat;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.neoforged.fml.event.config.ModConfigEvent;
import org.jetbrains.annotations.Nullable;

import java.util.*;

/**
 * The equipment and mob-gear config, parsed once and rebuilt whenever the config file changes.
 */
public final class Equipment {
    private static volatile Snapshot snapshot;

    /** Armor sets by id prefix ({@code minecraft:iron} → {@code minecraft:iron_helmet}, ...). */
    public record ArmorPool(List<String> prefixes, List<Double> weights) {
        @Nullable
        public Item pick(EquipmentSlot slot, RandomSource random) {
            double total = 0;
            List<Item> items = new ArrayList<>();
            List<Double> w = new ArrayList<>();
            for (int i = 0; i < prefixes.size(); i++) {
                Item item = piece(prefixes.get(i), slot);
                if (item == null) continue;
                items.add(item);
                w.add(weights.get(i));
                total += weights.get(i);
            }
            if (items.isEmpty()) return null;
            double roll = random.nextDouble() * total;
            for (int i = 0; i < items.size(); i++) {
                roll -= w.get(i);
                if (roll <= 0) return items.get(i);
            }
            return items.get(items.size() - 1);
        }

        @Nullable
        private static Item piece(String prefix, EquipmentSlot slot) {
            String suffix = switch (slot) {
                case HEAD -> "_helmet";
                case CHEST -> "_chestplate";
                case LEGS -> "_leggings";
                case FEET -> "_boots";
                default -> null;
            };
            ResourceLocation id = suffix == null ? null : ResourceLocation.tryParse(prefix + suffix);
            return id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
        }
    }

    public record Snapshot(
            List<ItemRules.Matcher> melee, List<ItemRules.Matcher> clashTools, List<ItemRules.Matcher> bows,
            List<ItemRules.Matcher> shields, List<ItemRules.Matcher> brokenShields, List<ItemRules.Matcher> splitters,
            List<ItemRules.Valued<Double>> weights, List<ItemRules.Valued<Double>> materialWeights,
            List<ItemRules.Valued<Integer>> pierce, Map<ResourceLocation, Integer> armorHardness,
            Set<ResourceLocation> flammableArmor,
            List<ItemRules.Pool> mobWeapons, List<ArmorPool> mobArmor, ItemRules.Pool mobShields, ItemRules.Pool mobWeakShields,
            Set<ResourceLocation> axeOnlyMobs, Set<ResourceLocation> swordOnlyMobs) {}

    private Equipment() {}

    public static Snapshot get() {
        Snapshot s = snapshot;
        if (s == null) {
            s = build();
            snapshot = s;
        }
        return s;
    }

    public static void onConfig(ModConfigEvent event) {
        if (event.getConfig().getSpec() == DCConfig.SPEC) snapshot = null;
    }

    private static Snapshot build() {
        List<ItemRules.Pool> weapons = new ArrayList<>();
        List<ArmorPool> armor = new ArrayList<>();
        for (int t = 0; t <= 5; t++) {
            weapons.add(ItemRules.pool(DCConfig.MOB_WEAPONS.get(t).get()));
            armor.add(armorPool(DCConfig.MOB_ARMOR.get(t).get()));
        }
        return new Snapshot(
                ItemRules.matchers(DCConfig.MELEE_WEAPONS.get()),
                ItemRules.matchers(DCConfig.CLASH_TOOLS.get()),
                ItemRules.matchers(DCConfig.BOWS.get()),
                ItemRules.matchers(DCConfig.SHIELDS.get()),
                ItemRules.matchers(DCConfig.BROKEN_SHIELDS.get()),
                ItemRules.matchers(DCConfig.SHIELD_SPLITTERS.get()),
                ItemRules.valued(DCConfig.WEIGHTS.get(), Double::parseDouble),
                ItemRules.valued(DCConfig.MATERIAL_WEIGHTS.get(), Double::parseDouble),
                ItemRules.valued(DCConfig.PIERCE_LEVELS.get(), v -> (int) Math.round(Double.parseDouble(v))),
                idNumbers(DCConfig.ARMOR_HARDNESS.get()),
                ids(DCConfig.FLAMMABLE_ARMOR.get()),
                weapons, armor,
                ItemRules.pool(DCConfig.MOB_SHIELDS.get()),
                ItemRules.pool(DCConfig.MOB_WEAK_SHIELDS.get()),
                ids(DCConfig.AXE_ONLY_MOBS.get()),
                ids(DCConfig.SWORD_ONLY_MOBS.get()));
    }

    private static ArmorPool armorPool(List<? extends String> entries) {
        List<String> prefixes = new ArrayList<>();
        List<Double> weights = new ArrayList<>();
        for (String entry : entries) {
            String[] p = entry.split("=");
            try {
                double w = p.length > 1 ? Double.parseDouble(p[1].trim()) : 1.0;
                if (w > 0) {
                    prefixes.add(p[0].trim());
                    weights.add(w);
                }
            } catch (NumberFormatException e) {
                DirectCombat.LOGGER.warn("Ignoring bad armor entry '{}' in the Direct Combat config", entry);
            }
        }
        return new ArmorPool(prefixes, weights);
    }

    private static Map<ResourceLocation, Integer> idNumbers(List<? extends String> entries) {
        Map<ResourceLocation, Integer> out = new HashMap<>();
        for (String entry : entries) {
            String[] p = entry.split("=");
            ResourceLocation id = ResourceLocation.tryParse(p[0].trim());
            try {
                if (id != null && p.length == 2) out.put(id, (int) Math.round(Double.parseDouble(p[1].trim())));
            } catch (NumberFormatException ignored) {
                DirectCombat.LOGGER.warn("Ignoring bad entry '{}' in the Direct Combat config", entry);
            }
        }
        return out;
    }

    private static Set<ResourceLocation> ids(List<? extends String> entries) {
        Set<ResourceLocation> out = new HashSet<>();
        for (String entry : entries) {
            ResourceLocation id = ResourceLocation.tryParse(entry.trim());
            if (id != null) out.add(id);
        }
        return out;
    }
}
