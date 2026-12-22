package com.gamergaming.taczweaponblueprints.research.catalog;

import java.util.HashSet;
import java.util.LinkedHashMap;
import com.gamergaming.taczweaponblueprints.resource.research.BlueprintResearchIngredient;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeContract.Domain;
import com.gamergaming.taczweaponblueprints.resource.research.BlueprintResearchCost;
import com.gamergaming.taczweaponblueprints.resource.research.JournalVisibility;
import com.gamergaming.taczweaponblueprints.resource.research.ResearchRequirements;
import net.minecraft.resources.ResourceLocation;

/** Only explicit definitions use this schema. Classic rules continue through the original resolver. */
public record ResearchNodeDefinition(ResearchNodeId identity, Kind kind, Display display,
        Placement placement, List<Grant> grants, List<List<NodeRequirement>> requirements,
        Optional<BlueprintResearchCost> cost, Shares shares, Completion completion,
        Acquisition acquisition, JournalVisibility visibility, boolean enabled, boolean mandatory,
        Optional<Integer> tier, ProjectOptions options) {
    // Merge before applying cost channels or scaling. Overlapping predicates remain separate.
    private static BlueprintResearchCost normalize(BlueprintResearchCost cost) {
        record Part(List<ResourceLocation> items, Optional<ResourceLocation> tag) {}
        var amounts = new LinkedHashMap<Part,Integer>();
        for (var input : cost.ingredients()) {
            var part = new Part(input.items().stream().sorted().toList(), input.tag());
            amounts.merge(part, input.count(), Math::addExact);
        }
        return new BlueprintResearchCost(cost.points(), amounts.entrySet().stream()
                .map(e -> new BlueprintResearchIngredient(e.getKey().items(), e.getKey().tag(), e.getValue())).toList());
    }

    public static final int MAX_GRANTS = 64;
    public enum Kind { INDIVIDUAL, PROJECT, MILESTONE }
    public enum Shares { PROPORTIONAL, WEIGHTED, FIXED }
    public enum Completion { AUTOMATIC, MANUAL }
    public enum Acquisition { STANDARD, RESEARCH_ONLY, BLUEPRINT_ONLY }

    public record Grant(UnlockKey key, int weight, Optional<Acquisition> acquisition) {
        public Grant(UnlockKey key, int weight) { this(key, weight, Optional.empty()); }
        public Grant {
            Objects.requireNonNull(key);
            Objects.requireNonNull(acquisition);
            if (weight < 1 || weight > 1_000_000) throw new IllegalArgumentException("Invalid grant weight for " + key);
        }
    }

    public record Display(String name, ResourceLocation icon, String description) {
        public Display {
            ResearchNodeId.checkId(icon);
            if (name.isBlank() || name.length() > 128 || description.length() > 512) {
                throw new IllegalArgumentException("Invalid research display name or description");
            }
        }
    }

    public record Placement(Domain category, ResourceLocation branch, int rank) {
        public Placement {
            Objects.requireNonNull(category);
            ResearchNodeId.checkId(branch);
            if (rank < 0 || rank > 1_000_000) throw new IllegalArgumentException("Invalid research rank");
        }
    }

    public Acquisition acquisitionOf(UnlockKey key) {
        return grants.stream().filter(g -> g.key().equals(key)).findFirst()
                .orElseThrow().acquisition().orElse(acquisition);
    }

    public ResearchNodeDefinition {
        Objects.requireNonNull(identity);
        Objects.requireNonNull(kind);
        Objects.requireNonNull(display);
        Objects.requireNonNull(placement);
        cost = cost.map(ResearchNodeDefinition::normalize);
        Objects.requireNonNull(shares);
        Objects.requireNonNull(completion);
        Objects.requireNonNull(acquisition);
        Objects.requireNonNull(visibility);
        Objects.requireNonNull(options);
        grants = List.copyOf(grants);
        requirements = requirements.stream().map(List::copyOf).toList();
        boolean milestone = kind == Kind.MILESTONE;
        if (grants.size() > MAX_GRANTS || milestone != grants.isEmpty()
                || kind == Kind.INDIVIDUAL && grants.size() != 1
                || grants.stream().map(Grant::key).distinct().count() != grants.size()) {
            throw new IllegalArgumentException("Invalid or duplicate grants for " + identity);
        }
        if (tier.filter(t -> t < 1 || t > 3).isPresent()
                || mandatory && !milestone
                || milestone && (cost.isEmpty() || acquisition != Acquisition.STANDARD
                        || shares != Shares.FIXED || completion != Completion.MANUAL)
                || shares != Shares.WEIGHTED && grants.stream().anyMatch(g -> g.weight() != 1)
                || options.free() && cost.filter(c -> c.points() != 0 || !c.ingredients().isEmpty()).isPresent()
                || options.reproduce() && kind != Kind.PROJECT
                || grants.stream().anyMatch(g -> (acquisition != Acquisition.STANDARD
                        && g.acquisition().filter(a -> a != acquisition).isPresent())
                        || g.acquisition().orElse(acquisition) == Acquisition.BLUEPRINT_ONLY
                        && g.key().type() != UnlockKey.Type.BLUEPRINT)) {
            throw new IllegalArgumentException("Contradictory research modes for " + identity);
        }
        var seen = new HashSet<NodeRequirement>();
        if (requirements.size() > ResearchRequirements.MAX_GROUPS) {
            throw new IllegalArgumentException("Too many requirement groups for " + identity);
        }
        for (var group : requirements) {
            if (group.isEmpty() || group.stream().anyMatch(r -> !seen.add(r)
                    || r.type() == NodeRequirement.Type.GATE && group.size() != 1)
                    || seen.size() > ResearchRequirements.MAX_TOTAL_ALTERNATIVES) {
                throw new IllegalArgumentException("Empty, duplicate, oversized or ambiguous requirement for " + identity);
            }
        }
    }
}
