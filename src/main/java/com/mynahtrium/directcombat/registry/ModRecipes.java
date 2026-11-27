package com.mynahtrium.directcombat.registry;

import com.mynahtrium.directcombat.DirectCombat;
import com.mynahtrium.directcombat.recipe.ShieldRepairRecipe;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModRecipes {
    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, DirectCombat.MOD_ID);

    public static final DeferredHolder<RecipeSerializer<?>, SimpleCraftingRecipeSerializer<ShieldRepairRecipe>> SHIELD_REPAIR =
            SERIALIZERS.register("shield_repair", () -> new SimpleCraftingRecipeSerializer<>(ShieldRepairRecipe::new));

    private ModRecipes() {}
}
