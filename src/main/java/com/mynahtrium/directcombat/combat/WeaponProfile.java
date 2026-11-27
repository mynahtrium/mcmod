package com.mynahtrium.directcombat.combat;

import com.mynahtrium.directcombat.config.DCConfig;
import com.mynahtrium.directcombat.config.Equipment;
import com.mynahtrium.directcombat.config.ItemRules;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.ItemAbilities;

/**
 * Physical properties of held items: what kind of tool they are, how heavy, and what they punch
 * through. Everything here comes from the {@code [equipment]} section of the common config.
 */
public final class WeaponProfile {
    private WeaponProfile() {}

    /** Relative mass. 1.0 is a sword. Heavier items move slower but hit harder per unit of speed. */
    public static float weight(ItemStack stack) {
        if (stack.isEmpty()) return DCConfig.EMPTY_HAND_WEIGHT.get().floatValue();
        Equipment.Snapshot eq = Equipment.get();
        Double base = ItemRules.first(eq.weights(), stack);
        Double material = ItemRules.first(eq.materialWeights(), stack);
        double w = (base != null ? base : DCConfig.DEFAULT_WEIGHT.get()) * (material != null ? material : 1.0);
        return (float) Math.max(0.05, w);
    }

    public static boolean isMeleeWeapon(ItemStack stack) {
        return ItemRules.any(Equipment.get().melee(), stack);
    }

    /** Melee weapons plus the extra clash tools. */
    public static boolean canClash(ItemStack stack) {
        return isMeleeWeapon(stack) || ItemRules.any(Equipment.get().clashTools(), stack);
    }

    /** Bows using the pull-back draw. The draw hooks vanilla bow release, so it must be a bow underneath. */
    public static boolean isBow(ItemStack stack) {
        return stack.getItem() instanceof BowItem && ItemRules.any(Equipment.get().bows(), stack);
    }

    public static boolean isShield(ItemStack stack) {
        return !stack.isEmpty() && stack.canPerformAction(ItemAbilities.SHIELD_BLOCK) && ItemRules.any(Equipment.get().shields(), stack);
    }

    public static boolean isBrokenShield(ItemStack stack) {
        return ItemRules.any(Equipment.get().brokenShields(), stack);
    }

    /** Can split shields with a hard hit. */
    public static boolean isAxe(ItemStack stack) {
        return ItemRules.any(Equipment.get().splitters(), stack);
    }

    /** Armor at or below this hardness is ignored. 0 pierces nothing. */
    public static int pierceLevel(ItemStack stack) {
        Integer level = ItemRules.first(Equipment.get().pierce(), stack);
        return level == null ? 0 : level;
    }

    public static int armorHardness(Holder<ArmorMaterial> material) {
        Integer h = material.unwrapKey().map(k -> Equipment.get().armorHardness().get(k.location())).orElse(null);
        return h != null ? h : DCConfig.DEFAULT_ARMOR_HARDNESS.get();
    }

    /** Armor that catches fire (leather by default). */
    public static boolean isLeather(ItemStack stack) {
        return stack.getItem() instanceof ArmorItem armor
                && armor.getMaterial().unwrapKey().map(k -> Equipment.get().flammableArmor().contains(k.location())).orElse(false);
    }

    /** Fraction (0..1) of the target's armor points that this pierce level ignores. */
    public static float piercedArmorFraction(LivingEntity target, int pierceLevel) {
        if (pierceLevel <= 0) return 0f;
        float total = 0f, pierced = 0f;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() != EquipmentSlot.Type.HUMANOID_ARMOR) continue;
            ItemStack stack = target.getItemBySlot(slot);
            if (!(stack.getItem() instanceof ArmorItem armor)) continue;
            float def = armor.getDefense();
            total += def;
            if (armorHardness(armor.getMaterial()) <= pierceLevel) pierced += def;
        }
        return total <= 0f ? 0f : pierced / total;
    }
}
