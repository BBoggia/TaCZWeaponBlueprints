package com.gamergaming.taczweaponblueprints.research.catalog;

import java.util.Optional;
import com.gamergaming.taczweaponblueprints.item.BlueprintData;
import net.minecraft.resources.ResourceLocation;

/** Common binding contract. Only blueprint sources can produce canonical legacy recipes. */
sealed interface ResearchRecipeProvider permits ResearchRecipeProvider.Blueprint, WorkbenchRoute {
    UnlockKey.Type kind();
    ResourceLocation presentation();
    Optional<RecipeBinding.Output> identity();

    default boolean canonical(ResourceLocation recipe) { return false; }
    default boolean accepts(RecipeBinding.Output expected) { return identity().filter(expected::equals).isPresent(); }

    default RecipeBinding bind(ResourceLocation recipe, UnlockKey key, RecipeBinding.Output expected) {
        if (kind() != key.type() || !accepts(expected))
            throw new IllegalArgumentException("Invalid research binding for " + recipe + " on " + presentation());
        return new RecipeBinding(recipe, key, expected, canonical(recipe));
    }

    record Blueprint(ResourceLocation presentation, BlueprintData data) implements ResearchRecipeProvider {
        @Override public UnlockKey.Type kind() { return UnlockKey.Type.BLUEPRINT; }
        @Override public boolean canonical(ResourceLocation recipe) { return recipe.equals(data.getRecipeId()); }
        @Override public Optional<RecipeBinding.Output> identity() {
            var provider = ResourceLocation.tryParse("tacz:" + data.getKind().serializedName());
            return Optional.of(new RecipeBinding.Output(provider, presentation));
        }
    }
}
