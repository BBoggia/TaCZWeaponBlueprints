package com.gamergaming.taczweaponblueprints.research.catalog;

import java.util.*;
import com.gamergaming.taczweaponblueprints.item.BlueprintData;
import net.minecraft.resources.ResourceLocation;

/** A missing optional route disables the whole permission, even if its other recipes still exist. */
record ResearchRecipeIndex(Map<ResourceLocation, RecipeBinding> bindings,
        Map<UnlockKey, RecipeBinding.Output> meanings, Map<UnlockKey, String> unavailable,
        Map<ResourceLocation, ResearchUnlockDefinition> managed) {
    static ResearchRecipeIndex resolve(Map<ResourceLocation, BlueprintData> blueprints, ResearchDefinitions definitions,
            ResearchCatalogInputs inputs, Optional<ResearchCatalogPublication> previous) {
        var recipes = new TreeMap<ResourceLocation, RecipeBinding>(Comparator.comparing(ResourceLocation::toString));
        var meanings = new HashMap<UnlockKey, RecipeBinding.Output>();
        previous.ifPresent(p -> meanings.putAll(p.meanings()));
        var unavailable = new LinkedHashMap<UnlockKey, String>();
        var aliases = new HashMap<>(inputs.aliases());
        blueprints.forEach((id, data) -> {
            if (!id.toString().equals(data.getBpId())) throw new IllegalArgumentException("Mismatched blueprint " + id);
            var owner = aliases.putIfAbsent(data.getRecipeId(), id);
            if (owner != null && !owner.equals(id)) {
                throw new IllegalArgumentException("Conflicting canonical recipe " + data.getRecipeId());
            }
        });
        aliases.forEach((recipe, id) -> {
            var data = blueprints.get(id);
            if (data == null) throw new IllegalArgumentException("Unknown blueprint " + id + " for alias " + recipe);
            var provider = new ResearchRecipeProvider.Blueprint(id, data);
            recipes.put(recipe, provider.bind(recipe, UnlockKey.blueprint(id), provider.identity().orElseThrow()));
        });
        var managed = new HashMap<ResourceLocation, ResearchUnlockDefinition>();
        var items = new HashMap<ResourceLocation, List<ResourceLocation>>();
        var grid = new HashMap<ResourceLocation, List<ResourceLocation>>();
        inputs.outputs().forEach((id, output) -> {
            if (ResearchUnlockDefinition.GRID.equals(output.provider()))
                grid.computeIfAbsent(output.id(), ignored -> new ArrayList<>()).add(id);
        });
        grid.values().forEach(list -> list.sort(Comparator.naturalOrder()));
        var tags = new HashMap<ResourceLocation, List<ResourceLocation>>();
        inputs.workbench().forEach((id, route) -> {
            items.computeIfAbsent(route.item(), ignored -> new ArrayList<>()).add(id);
            for (var tag : route.tags()) tags.computeIfAbsent(tag, ignored -> new ArrayList<>()).add(id);
        });
        items.values().forEach(list -> list.sort(Comparator.naturalOrder()));
        tags.values().forEach(list -> list.sort(Comparator.naturalOrder()));
        var claimed = new HashSet<>(recipes.keySet());
        definitions.unlocks().forEach((id, definition) -> {
            var key = UnlockKey.permission(id);
            var previousOutput = meanings.putIfAbsent(key, definition.output());
            if (previousOutput != null && !previousOutput.equals(definition.output())) {
                throw new IllegalArgumentException("Changed output or provider for permission " + id + ". Choose a new ID.");
            }
            // On recovery the live RecipeManager may still contain the rejected pack's results.
            boolean restoring = inputs.restoringCommittedDefinitions() && previousOutput != null;
            var selected = definition.recipes();
            if (selected.isEmpty()) {
                selected = (definition.grid() ? grid : definition.dynamicTag() ? tags : items).getOrDefault(definition.output().id(), List.of());
                if (selected.isEmpty()) {
                    String reason = "No supported " + (definition.grid() ? "crafting" : "Workbench") + " recipes for " + id;
                    if (!definition.optional() && !restoring) throw new IllegalArgumentException(reason);
                    unavailable.put(key, reason);
                }
                if (selected.size() > 4096) throw new IllegalArgumentException("Too many recipe routes for " + id);
            }
            for (var recipe : selected) {
                if (!claimed.add(recipe)) throw new IllegalArgumentException("Conflicting recipe " + recipe + " for " + id);
                if (definition.grid()) managed.put(recipe, definition);
                var actual = inputs.outputs().get(recipe);
                if (!definition.workbench() && inputs.workbench().containsKey(recipe)) {
                    // A formerly external route must never fall through as ordinary equipment.
                    managed.put(recipe, definition);
                    actual = null;
                }
                if (definition.workbench()) {
                    // Retain ownership even if any route is missing or an optional provider disappears.
                    managed.put(recipe, definition);
                    var route = inputs.workbench().get(recipe);
                    if (route == null || ResearchUnlockDefinition.MELEE.equals(definition.output().provider())
                            && route.identity().isEmpty() && ResearchUnlockDefinition.MELEE.equals(route.item())) actual = null;
                    else if (route.accepts(definition.output())) actual = definition.output();
                    else {
                        String reason = "Ambiguous or changed Workbench result for " + recipe + " of " + id;
                        if (!restoring) throw new IllegalArgumentException(reason);
                        unavailable.putIfAbsent(key, reason);
                        continue;
                    }
                }
                if (actual == null) {
                    String reason = "Missing provider " + definition.output().provider() + " or recipe " + recipe + " for " + id;
                    if (!definition.optional() && !restoring) throw new IllegalArgumentException(reason);
                    unavailable.putIfAbsent(key, reason);
                } else if (!actual.equals(definition.output())) {
                    String reason = "Unexpected provider or output for recipe " + recipe
                            + " of " + id + ", expected " + definition.output() + ", got " + actual;
                    if (!restoring) throw new IllegalArgumentException(reason);
                    unavailable.putIfAbsent(key, reason);
                }
            }
            if (!unavailable.containsKey(key)) {
                for (var recipe : selected) {
                    recipes.put(recipe, definition.workbench()
                            ? inputs.workbench().get(recipe).bind(recipe, key, definition.output())
                            : new RecipeBinding(recipe, key, definition.output(), false));
                }
            }
        });
        if (meanings.size() > 4096) throw new IllegalArgumentException("Too many distinct research permissions");
        return new ResearchRecipeIndex(recipes, meanings, unavailable, managed);
    }
}
