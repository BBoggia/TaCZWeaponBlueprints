package com.gamergaming.taczweaponblueprints.research.catalog;

import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;
import com.gamergaming.taczweaponblueprints.progression.BlueprintProgressionConfigSnapshot;
import net.minecraft.resources.ResourceLocation;

/** Short-lived server inputs. No world, recipe or player reference enters the publication. */
public record ResearchCatalogInputs(BlueprintProgressionConfigSnapshot config,
        Map<ResourceLocation, ResourceLocation> aliases, Map<ResourceLocation, RecipeBinding.Output> outputs,
        Predicate<String> blocked, Predicate<ResourceLocation> exempt, boolean restoringCommittedDefinitions,
        Map<ResourceLocation, WorkbenchRoute> workbench) {
    public ResearchCatalogInputs(BlueprintProgressionConfigSnapshot config,
            Map<ResourceLocation, ResourceLocation> aliases, Map<ResourceLocation, RecipeBinding.Output> outputs,
            Predicate<String> blocked, Predicate<ResourceLocation> exempt, boolean restoring) {
        this(config, aliases, outputs, blocked, exempt, restoring, Map.of());
    }

    public ResearchCatalogInputs(BlueprintProgressionConfigSnapshot config,
            Map<ResourceLocation, ResourceLocation> aliases, Map<ResourceLocation, RecipeBinding.Output> outputs,
            Predicate<String> blocked, Predicate<ResourceLocation> exempt) {
        this(config, aliases, outputs, blocked, exempt, false);
    }

    public ResearchCatalogInputs {
        Objects.requireNonNull(config);
        aliases = Map.copyOf(aliases);
        outputs = Map.copyOf(outputs);
        workbench = Map.copyOf(workbench);
        Objects.requireNonNull(blocked);
        Objects.requireNonNull(exempt);
    }
}
