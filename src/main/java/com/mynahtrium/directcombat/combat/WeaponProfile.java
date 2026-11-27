package com.mynahtrium.directcombat.combat;

import com.mynahtrium.directcombat.item.BrokenShieldItem;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.Tags;

/** Physical properties of held items: how heavy they are and what they can punch through. */
public final class WeaponProfile {
    private WeaponProfile() {}

    /** Relative mass. 1.0 is an iron sword. Heavier items move slower but hit harder per unit of speed. */
    public static float weight(ItemStack stack) {
        if (stack.isEmpty()) return 0.6f;
        Item item = stack.getItem();
        float base;
        if (item instanceof MaceItem) base = 1.9f;
        else if (item instanceof AxeItem) base = 1.45f;
        else if (item instanceof TridentItem) base = 1.3f;
        else if (item instanceof PickaxeItem) base = 1.25f;
        else if (item instanceof SwordItem) base = 1.0f;
        else if (item instanceof ShovelItem) base = 0.95f;
        else if (item instanceof HoeItem) base = 0.85f;
        else if (item instanceof BrokenShieldItem) base = 0.65f;
        else if (isShield(stack)) base = 1.2f;
        else if (item instanceof BowItem || item instanceof CrossbowItem) base = 0.9f;
        else base = 0.75f;
        if (item instanceof TieredItem tiered) base *= tierWeight(tiered.getTier());
        return base;
    }

    private static float tierWeight(Tier tier) {
        if (tier == Tiers.WOOD) return 0.8f;
        if (tier == Tiers.STONE) return 1.1f;
        if (tier == Tiers.GOLD) return 0.9f;
        if (tier == Tiers.DIAMOND) return 1.05f;
        if (tier == Tiers.NETHERITE) return 1.2f;
        return 1.0f;
    }

    public static boolean isMeleeWeapon(ItemStack stack) {
        Item item = stack.getItem();
        return item instanceof SwordItem || item instanceof AxeItem || item instanceof TridentItem
                || item instanceof MaceItem || stack.is(Tags.Items.MELEE_WEAPON_TOOLS);
    }

    public static boolean isBow(ItemStack stack) {
        return stack.getItem() instanceof BowItem;
    }

    public static boolean isShield(ItemStack stack) {
        return !stack.isEmpty() && stack.canPerformAction(ItemAbilities.SHIELD_BLOCK);
    }

    public static boolean isAxe(ItemStack stack) {
        return stack.getItem() instanceof AxeItem;
    }

    /** 0 = pierces nothing, 1 = leather/gold, 2 = also chainmail/turtle, 3 = also iron. */
    public static int pierceLevel(ItemStack stack) {
        Item item = stack.getItem();
        if (item instanceof PickaxeItem || item instanceof TridentItem || item instanceof CrossbowItem) return 2;
        if (item instanceof SwordItem || item instanceof AxeItem) return 1;
        return 0;
    }

    /** How hard an armor material is to punch through. Unknown modded materials count as iron. */
    public static int armorHardness(Holder<ArmorMaterial> material) {
        ArmorMaterial m = material.value();
        if (m == ArmorMaterials.LEATHER.value() || m == ArmorMaterials.GOLD.value()) return 1;
        if (m == ArmorMaterials.CHAIN.value() || m == ArmorMaterials.TURTLE.value()) return 2;
        if (m == ArmorMaterials.IRON.value()) return 3;
        if (m == ArmorMaterials.DIAMOND.value()) return 4;
        if (m == ArmorMaterials.NETHERITE.value()) return 5;
        if (m == ArmorMaterials.ARMADILLO.value()) return 4;
        return 3;
    }

    public static boolean isLeather(ItemStack stack) {
        return stack.getItem() instanceof ArmorItem armor && armor.getMaterial().value() == ArmorMaterials.LEATHER.value();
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
