package com.mynahtrium.directcombat.progression;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Counts a player's completed advancements (recipe unlocks excluded), cached for 30 seconds. */
public final class AdvancementCounter {
    private static final int CACHE_TICKS = 600;
    private static final Map<UUID, long[]> CACHE = new HashMap<>();

    private AdvancementCounter() {}

    public static int count(ServerPlayer player) {
        long now = player.serverLevel().getGameTime();
        long[] cached = CACHE.get(player.getUUID());
        if (cached != null && now - cached[0] < CACHE_TICKS && now >= cached[0]) return (int) cached[1];
        int done = 0;
        for (AdvancementHolder holder : player.server.getAdvancements().getAllAdvancements()) {
            if (holder.value().display().isEmpty()) continue; // recipe unlocks and hidden roots
            if (player.getAdvancements().getOrStartProgress(holder).isDone()) done++;
        }
        CACHE.put(player.getUUID(), new long[]{now, done});
        return done;
    }

    public static void forget(UUID player) {
        CACHE.remove(player);
    }
}
