package com.gamergaming.taczweaponblueprints.research.catalog;

import java.util.*;
import net.minecraft.resources.ResourceLocation;

/** Immutable server evidence. An unrecognized component payload cannot be selected by item or tag. */
public record WorkbenchRoute(ResourceLocation item, Optional<RecipeBinding.Output> identity,
        Set<ResourceLocation> tags, Set<ResourceLocation> stations) implements ResearchRecipeProvider {
    public WorkbenchRoute {
        Objects.requireNonNull(item);
        Objects.requireNonNull(identity);
        tags = Set.copyOf(tags);
        stations = Set.copyOf(stations);
    }

    @Override public ResourceLocation presentation() { return item; }
    @Override public UnlockKey.Type kind() { return UnlockKey.Type.PERMISSION; }
    @Override public boolean accepts(RecipeBinding.Output expected) {
        if (!ResearchUnlockDefinition.TAG.equals(expected.provider())) return ResearchRecipeProvider.super.accepts(expected);
        return tags.contains(expected.id()) && identity
                .filter(o -> ResearchUnlockDefinition.CUSTOM.equals(o.provider())).isPresent();
    }
}
