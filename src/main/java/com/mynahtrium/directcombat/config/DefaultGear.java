package com.mynahtrium.directcombat.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Default mob gear pools. A tier mostly uses its own material and sometimes the one below, so the
 * weights below blend two material steps (65% / 35%).
 */
final class DefaultGear {
    private DefaultGear() {}

    private static final String[] TYPES = {"sword", "axe", "pickaxe", "shovel", "hoe"};
    private static final int[] TYPE_WEIGHT = {36, 24, 13, 15, 12};

    /** Material mix (material → share in %) for each tier. */
    private static final String[][] WEAPON_MIX = {
            {"wooden=100"},
            {"stone=65", "wooden=35"},
            {"iron=49", "golden=16", "stone=35"},
            {"iron=59", "diamond=32", "golden=9"},
            {"diamond=82", "iron=18"},
            {"netherite=65", "diamond=35"}};

    private static final String[][] ARMOR_MIX = {
            {"leather=100"},
            {"leather=47", "chainmail=27", "golden=26"},
            {"iron=46", "chainmail=34", "golden=14", "leather=6"},
            {"iron=61", "diamond=29", "chainmail=10"},
            {"diamond=81", "iron=19"},
            {"netherite=65", "diamond=35"}};

    static List<List<String>> weapons() {
        List<List<String>> tiers = new ArrayList<>();
        for (int t = 0; t < WEAPON_MIX.length; t++) {
            Map<String, Integer> pool = new LinkedHashMap<>();
            for (String mix : WEAPON_MIX[t]) {
                String[] p = mix.split("=");
                int share = Integer.parseInt(p[1]);
                for (int i = 0; i < TYPES.length; i++) {
                    pool.merge("minecraft:" + p[0] + "_" + TYPES[i], share * TYPE_WEIGHT[i], Integer::sum);
                }
            }
            if (t >= 4) pool.put("minecraft:mace", 400);
            List<String> out = new ArrayList<>();
            pool.forEach((item, weight) -> out.add(item + "=" + weight));
            tiers.add(out);
        }
        return tiers;
    }

    static List<List<String>> armor() {
        List<List<String>> tiers = new ArrayList<>();
        for (String[] mix : ARMOR_MIX) {
            List<String> out = new ArrayList<>();
            for (String m : mix) out.add("minecraft:" + m);
            tiers.add(out);
        }
        return tiers;
    }
}
