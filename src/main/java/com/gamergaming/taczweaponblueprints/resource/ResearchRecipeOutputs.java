package com.gamergaming.taczweaponblueprints.resource;

import com.gamergaming.taczweaponblueprints.capabilities.PlayerProgressionLimits;
import com.gamergaming.taczweaponblueprints.research.catalog.RecipeBinding;
import com.gamergaming.taczweaponblueprints.research.catalog.ResearchDefinitions;
import com.gamergaming.taczweaponblueprints.research.catalog.ResearchUnlockDefinition;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/** Only vanilla static recipe implementations have a verifiable, plain output. */
public final class ResearchRecipeOutputs {
    private ResearchRecipeOutputs() {}

    static Map<ResourceLocation, RecipeBinding.Output> capture(ResearchDefinitions definitions) {
        if (definitions.unlocks().values().stream().noneMatch(ResearchUnlockDefinition::grid)) return Map.of();
        return grid(ServerLifecycleHooks.getCurrentServer());
    }

    public static Map<ResourceLocation, RecipeBinding.Output> grid(MinecraftServer server) {
        var outputs = new LinkedHashMap<ResourceLocation, RecipeBinding.Output>();
        for (var entry : server.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            var recipe = entry.value();
            if (!supported(recipe)) continue;
            var stack = recipe.getResultItem(server.registryAccess());
            if (!plain(stack)) continue;
            var item = BuiltInRegistries.ITEM.getKey(stack.getItem());
            var id = entry.id();
            if (id.toString().length() > PlayerProgressionLimits.MAX_RESOURCE_ID_LENGTH
                    || item.toString().length() > PlayerProgressionLimits.MAX_RESOURCE_ID_LENGTH) continue;
            outputs.put(id, new RecipeBinding.Output(ResearchUnlockDefinition.GRID, item));
        }
        return outputs;
    }

    public static boolean supported(CraftingRecipe recipe) {
        return (recipe.getClass() == ShapedRecipe.class || recipe.getClass() == ShapelessRecipe.class)
                && !recipe.isSpecial();
    }

    public static boolean plain(ItemStack stack) {
        return !stack.isEmpty() && stack.getComponentsPatch().isEmpty();
    }
}
