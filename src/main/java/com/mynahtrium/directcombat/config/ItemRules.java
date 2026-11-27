package com.mynahtrium.directcombat.config;

import com.mynahtrium.directcombat.DirectCombat;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Parses the item lists in the config.
 *
 * <p>An item entry is one of:
 * <ul>
 *   <li>{@code minecraft:iron_sword} – one item</li>
 *   <li>{@code #minecraft:axes} – every item in a tag</li>
 *   <li>{@code minecraft:netherite_*} – every item whose id matches the pattern ({@code *} = anything)</li>
 * </ul>
 * Value lists use {@code entry=value}; the first entry that matches an item wins.
 */
public final class ItemRules {
    private ItemRules() {}

    /** Matches items against one entry. */
    public record Matcher(String source, Predicate<Item> test) {
        public boolean matches(ItemStack stack) {
            return !stack.isEmpty() && test.test(stack.getItem());
        }
    }

    public record Valued<T>(Matcher matcher, T value) {}

    /** A weighted choice of concrete items, for mob gear pools. */
    public record Pool(List<Item> items, List<Double> weights, double total) {
        public static final Pool EMPTY = new Pool(List.of(), List.of(), 0);

        @Nullable
        public Item pick(RandomSource random, Predicate<Item> filter) {
            double sum = 0;
            for (int i = 0; i < items.size(); i++) if (filter.test(items.get(i))) sum += weights.get(i);
            if (sum <= 0) return null;
            double roll = random.nextDouble() * sum;
            for (int i = 0; i < items.size(); i++) {
                if (!filter.test(items.get(i))) continue;
                roll -= weights.get(i);
                if (roll <= 0) return items.get(i);
            }
            return items.get(items.size() - 1);
        }
    }

    @Nullable
    public static Matcher parseMatcher(String raw) {
        String s = raw.trim();
        if (s.isEmpty()) return null;
        if (s.startsWith("#")) {
            ResourceLocation id = ResourceLocation.tryParse(s.substring(1));
            if (id == null) return null;
            TagKey<Item> tag = TagKey.create(Registries.ITEM, id);
            return new Matcher(s, item -> item.builtInRegistryHolder().is(tag));
        }
        if (s.contains("*")) {
            String full = s.contains(":") ? s : "minecraft:" + s;
            Pattern pattern = Pattern.compile(Pattern.quote(full).replace("*", "\\E.*\\Q"));
            return new Matcher(s, item -> pattern.matcher(BuiltInRegistries.ITEM.getKey(item).toString()).matches());
        }
        ResourceLocation id = ResourceLocation.tryParse(s);
        if (id == null) return null;
        return new Matcher(s, item -> BuiltInRegistries.ITEM.getKey(item).equals(id));
    }

    public static List<Matcher> matchers(List<? extends String> entries) {
        List<Matcher> out = new ArrayList<>();
        for (String entry : entries) {
            Matcher m = parseMatcher(entry);
            if (m == null) DirectCombat.LOGGER.warn("Ignoring bad item entry '{}' in the Direct Combat config", entry);
            else out.add(m);
        }
        return out;
    }

    public static <T> List<Valued<T>> valued(List<? extends String> entries, java.util.function.Function<String, T> parse) {
        List<Valued<T>> out = new ArrayList<>();
        for (String entry : entries) {
            int eq = entry.lastIndexOf('=');
            Matcher m = eq > 0 ? parseMatcher(entry.substring(0, eq)) : null;
            T value = null;
            try {
                if (eq > 0) value = parse.apply(entry.substring(eq + 1).trim());
            } catch (RuntimeException ignored) {
            }
            if (m == null || value == null) DirectCombat.LOGGER.warn("Ignoring bad entry '{}' in the Direct Combat config (expected item=value)", entry);
            else out.add(new Valued<>(m, value));
        }
        return out;
    }

    @Nullable
    public static <T> T first(List<Valued<T>> rules, ItemStack stack) {
        for (Valued<T> rule : rules) if (rule.matcher().matches(stack)) return rule.value();
        return null;
    }

    public static boolean any(List<Matcher> matchers, ItemStack stack) {
        for (Matcher m : matchers) if (m.matches(stack)) return true;
        return false;
    }

    /** {@code namespace:id=weight} entries naming concrete items. Unknown items are skipped with a warning. */
    public static Pool pool(List<? extends String> entries) {
        List<Item> items = new ArrayList<>();
        List<Double> weights = new ArrayList<>();
        double total = 0;
        for (String entry : entries) {
            String[] parts = entry.split("=");
            ResourceLocation id = ResourceLocation.tryParse(parts[0].trim());
            double weight = 1.0;
            try {
                if (parts.length > 1) weight = Double.parseDouble(parts[1].trim());
            } catch (NumberFormatException e) {
                weight = -1;
            }
            Item item = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
            if (item == null || weight <= 0) {
                DirectCombat.LOGGER.warn("Ignoring bad pool entry '{}' in the Direct Combat config (expected item=weight)", entry);
                continue;
            }
            items.add(item);
            weights.add(weight);
            total += weight;
        }
        return items.isEmpty() ? Pool.EMPTY : new Pool(items, weights, total);
    }

    /** Validator for config lists: rejects entries that can't be parsed at all. */
    public static boolean validItemEntry(Object o) {
        return o instanceof String s && parseMatcher(s) != null;
    }

    public static boolean validValuedEntry(Object o) {
        if (!(o instanceof String s)) return false;
        int eq = s.lastIndexOf('=');
        if (eq <= 0 || parseMatcher(s.substring(0, eq)) == null) return false;
        try {
            Double.parseDouble(s.substring(eq + 1).trim());
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** {@code namespace:id=number} where the id is not checked against registries (armor materials, pool items). */
    public static boolean validIdNumber(Object o) {
        if (!(o instanceof String s)) return false;
        String[] parts = s.split("=");
        if (parts.length != 2 || ResourceLocation.tryParse(parts[0].trim()) == null) return false;
        try {
            Double.parseDouble(parts[1].trim());
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
