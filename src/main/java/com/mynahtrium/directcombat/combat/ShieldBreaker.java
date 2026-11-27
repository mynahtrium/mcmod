package com.mynahtrium.directcombat.combat;

import com.mynahtrium.directcombat.item.BrokenShieldItem;
import com.mynahtrium.directcombat.registry.ModItems;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

/** Splits a shield in half when an axe hits it hard enough. */
public final class ShieldBreaker {
    private ShieldBreaker() {}

    /**
     * A whole shield becomes a broken shield and drops its fragment on the ground.
     * A shield that is already broken is destroyed.
     */
    public static void split(LivingEntity holder, InteractionHand hand, ItemStack shield) {
        if (!(holder.level() instanceof ServerLevel level)) return;
        ItemStack before = shield.copy();
        ItemStack result;
        if (shield.getItem() instanceof BrokenShieldItem) {
            result = ItemStack.EMPTY;
            level.playSound(null, holder.getX(), holder.getY(), holder.getZ(), SoundEvents.ITEM_BREAK, holderSource(holder), 1.0f, 0.8f);
        } else {
            result = shield.transmuteCopy(ModItems.BROKEN_SHIELD.get(), 1);
            result.setDamageValue(Math.min(shield.getDamageValue() / 2, result.getMaxDamage() - 1));
            ItemEntity fragment = holder.spawnAtLocation(new ItemStack(ModItems.SHIELD_FRAGMENT.get()), holder.getBbHeight() * 0.5f);
            if (fragment != null) {
                var r = holder.getRandom();
                fragment.setDeltaMovement((r.nextDouble() - 0.5) * 0.3, 0.3, (r.nextDouble() - 0.5) * 0.3);
                fragment.setDefaultPickUpDelay();
            }
            level.playSound(null, holder.getX(), holder.getY(), holder.getZ(), SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, holderSource(holder), 0.7f, 1.4f);
        }
        level.playSound(null, holder.getX(), holder.getY(), holder.getZ(), SoundEvents.SHIELD_BREAK, holderSource(holder), 1.0f, 1.0f);
        if (holder.isUsingItem()) holder.stopUsingItem();
        holder.setItemInHand(hand, result);
        level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, before),
                holder.getX(), holder.getY() + holder.getBbHeight() * 0.6, holder.getZ(), 14, 0.25, 0.25, 0.25, 0.1);
    }

    private static SoundSource holderSource(LivingEntity holder) {
        return holder instanceof net.minecraft.world.entity.player.Player ? SoundSource.PLAYERS : SoundSource.HOSTILE;
    }
}
