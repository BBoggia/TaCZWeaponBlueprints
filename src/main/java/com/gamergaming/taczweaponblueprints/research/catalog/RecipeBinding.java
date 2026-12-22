package com.gamergaming.taczweaponblueprints.research.catalog;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;

/** A recipe name alone cannot establish what a player knows. Output IDs are provider-specific. */
public record RecipeBinding(ResourceLocation recipe, UnlockKey unlock, Output output, boolean canonical) {
    public record Output(ResourceLocation provider, ResourceLocation id) {
        public Output {
            ResearchNodeId.checkId(provider);
            ResearchNodeId.checkId(id);
        }
    }

    public RecipeBinding {
        ResearchNodeId.checkId(recipe);
        Objects.requireNonNull(unlock);
        Objects.requireNonNull(output);
    }
}
