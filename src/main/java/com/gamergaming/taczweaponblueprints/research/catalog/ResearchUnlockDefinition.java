package com.gamergaming.taczweaponblueprints.research.catalog;

import java.util.List;
import net.minecraft.resources.ResourceLocation;

/** The resource ID names global knowledge. Tag membership may change only with explicit opt-in. */
public record ResearchUnlockDefinition(RecipeBinding.Output output, List<ResourceLocation> recipes, boolean optional,
        boolean dynamicTag, boolean enforceWhenDisabled, int craftingTier) {
    public static final ResourceLocation GRID = ResourceLocation.tryParse("minecraft:crafting");

    public boolean grid() { return GRID.equals(output.provider()); }

    public static final ResourceLocation MELEE = ResourceLocation.tryParse("lrtactical:melee");
    public static final ResourceLocation CUSTOM = ResourceLocation.tryParse("tacz:custom");
    public static final ResourceLocation VARIANT = ResourceLocation.tryParse("tacz:variant");
    public static final ResourceLocation TAG = ResourceLocation.tryParse("tacz:item_tag");

    public ResearchUnlockDefinition(RecipeBinding.Output output, List<ResourceLocation> recipes, boolean optional) {
        this(output, recipes, optional, false, false, 1);
    }

    public boolean workbench() {
        return MELEE.equals(output.provider()) || CUSTOM.equals(output.provider()) || VARIANT.equals(output.provider()) || TAG.equals(output.provider());
    }

    public ResearchUnlockDefinition {
        java.util.Objects.requireNonNull(output);
        recipes = List.copyOf(recipes);
        recipes.forEach(ResearchNodeId::checkId);
        boolean tag = TAG.equals(output.provider());
        if (MELEE.equals(output.provider()) && !optional)
            throw new IllegalArgumentException("LesRaisins melee permissions require optional=true");
        if (tag != dynamicTag || tag && !recipes.isEmpty())
            throw new IllegalArgumentException("Item tags require dynamic_tag=true and no recipe list");
        boolean grid = GRID.equals(output.provider());
        boolean custom = CUSTOM.equals(output.provider());
        boolean workstation = custom || tag || VARIANT.equals(output.provider()) || MELEE.equals(output.provider());
        if (craftingTier < 1 || craftingTier > 3 || !workstation && craftingTier != 1)
            throw new IllegalArgumentException("Crafting tiers apply only to Workbench recipes");
        if (enforceWhenDisabled && !grid && !workstation)
            throw new IllegalArgumentException("Unsupported crafting permission");
        if (recipes.isEmpty() && !(grid || tag || custom) || recipes.size() > 64
                || recipes.stream().distinct().count() != recipes.size()) {
            throw new IllegalArgumentException("Expected up to 64 distinct recipes or an item selector for " + output);
        }
    }
}
