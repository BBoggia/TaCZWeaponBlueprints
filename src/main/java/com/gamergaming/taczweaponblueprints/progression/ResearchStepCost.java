package com.gamergaming.taczweaponblueprints.progression;

import java.util.*;
import com.gamergaming.taczweaponblueprints.resource.research.BlueprintResearchCost;
import net.minecraft.resources.ResourceLocation;

/** Attribution only. Inventory allocation belongs to the combined, paged quote. */
public record ResearchStepCost(int points, List<Part> materials) {
    public record Part(int index, int units) {
        public Part {
            if (index < 0 || units <= 0) throw new IllegalArgumentException("Invalid step material");
        }
    }

    public ResearchStepCost {
        materials = List.copyOf(materials);
        if (points < 0 || materials.size() > BlueprintResearchCost.MAX_INGREDIENT_TYPES)
            throw new IllegalArgumentException("Invalid step cost");
    }

    private record Predicate(Optional<ResourceLocation> tag, Set<ResourceLocation> items) {}

    public static List<ResearchStepCost> from(ResearchGuidanceSnapshot summary, ResearchPathUnlockPlanner.Plan plan) {
        if (!summary.routeAvailable()) return List.of();
        var indices = new HashMap<Predicate,Integer>();
        var ingredients = plan.quote().ingredients();
        for (int i = 0; i < ingredients.size(); i++) {
            var item = ingredients.get(i);
            indices.put(new Predicate(item.tag(), Set.copyOf(item.items())), i);
        }
        var steps = new ArrayList<ResearchStepCost>();
        for (var node : plan.nodes()) {
            var cost = node.policy().researchCost();
            var parts = new ArrayList<Part>();
            if (!node.costBypassed() && summary.costMode().itemsEnabled()) {
                for (var ingredient : cost.ingredients()) {
                    int index = indices.get(new Predicate(ingredient.tag(), Set.copyOf(ingredient.items())));
                    parts.add(new Part(index, ingredient.count()));
                }
            }
            int points = !node.costBypassed() && summary.costMode().pointsEnabled() ? cost.points() : 0;
            steps.add(new ResearchStepCost(points, parts));
        }
        return List.copyOf(steps);
    }

    public static void validate(ResearchGuidanceSnapshot summary, List<ResearchStepCost> steps) {
        if (steps.isEmpty()) return;
        if (summary == null || !summary.routeAvailable() || steps.size() != summary.purchaseIds().size())
            throw new IllegalArgumentException("Step count disagrees with review");
        long points = 0, units = 0;
        var counts = new HashMap<Integer,Long>();
        for (var step : steps) {
            points += step.points;
            for (var part : step.materials) {
                if (part.index >= summary.totalMaterialTypes()) throw new IllegalArgumentException("Unknown material");
                units += part.units;
                counts.merge(part.index, (long)part.units, Long::sum);
            }
        }
        if (points != summary.pointCost() || units != summary.totalMaterialUnits()
                || counts.size() != summary.totalMaterialTypes()) throw new IllegalArgumentException("Invalid review total");
        for (int i = 0; i < summary.materials().size(); i++)
            if (counts.get(i) != summary.materials().get(i).required()) throw new IllegalArgumentException("Invalid material total");
    }
}
