package com.mynahtrium.directcombat.recipe;

import com.mynahtrium.directcombat.registry.ModItems;
import com.mynahtrium.directcombat.registry.ModRecipes;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** Broken shield + its fragment = a whole shield again, keeping banner patterns and enchantments. */
public class ShieldRepairRecipe extends CustomRecipe {
    public ShieldRepairRecipe(CraftingBookCategory category) {
        super(category);
    }

    private static ItemStack find(CraftingInput input, boolean wantBroken) {
        ItemStack broken = ItemStack.EMPTY;
        int fragments = 0;
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty()) continue;
            if (stack.is(ModItems.BROKEN_SHIELD.get())) {
                if (!broken.isEmpty()) return null;
                broken = stack;
            } else if (stack.is(ModItems.SHIELD_FRAGMENT.get())) {
                fragments++;
            } else {
                return null;
            }
        }
        if (broken.isEmpty() || fragments != 1) return null;
        return broken;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return find(input, true) != null;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        ItemStack broken = find(input, true);
        if (broken == null) return ItemStack.EMPTY;
        ItemStack shield = broken.transmuteCopy(Items.SHIELD, 1);
        // The broken shield has half the durability; scale its wear back up to the full shield.
        int wear = Math.min(broken.getDamageValue() * 2, shield.getMaxDamage() - 1);
        shield.setDamageValue(wear);
        return shield;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.SHIELD_REPAIR.get();
    }
}
