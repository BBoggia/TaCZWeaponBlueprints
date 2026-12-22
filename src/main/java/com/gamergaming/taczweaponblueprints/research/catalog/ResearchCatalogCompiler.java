package com.gamergaming.taczweaponblueprints.research.catalog;

import java.util.*;
import com.gamergaming.taczweaponblueprints.capabilities.PlayerProgressionLimits;
import com.gamergaming.taczweaponblueprints.item.BlueprintData;
import com.gamergaming.taczweaponblueprints.research.catalog.ResolvedResearchCatalog.Node;
import com.gamergaming.taczweaponblueprints.research.tree.automatic.tacz.AutomaticWeaponPlacementCandidateManager;
import com.gamergaming.taczweaponblueprints.resource.research.*;
import net.minecraft.resources.ResourceLocation;

/** Builds a complete candidate in local maps. No code here mutates player knowledge or the live graph. */
public final class ResearchCatalogCompiler {
    private ResearchCatalogCompiler() {}

    public static ResearchCatalogPublication compile(long revision, BlueprintResearchSnapshot snapshot,
            Map<ResourceLocation, BlueprintData> blueprints, BlueprintProgressionPolicySnapshot tiers,
            AutomaticWeaponPlacementCandidateManager.Publication automatic, ResearchCatalogInputs inputs,
            Optional<ResearchCatalogPublication> previous) {
        var research = snapshot.withDomainSettings(inputs.config().domainSettings());
        var recipes = ResearchRecipeIndex.resolve(blueprints, research.definitions(), inputs, previous);
        var profiles = new LinkedHashMap<ResourceLocation, ResolvedResearchCatalog>();
        var definitions = new HashMap<ResourceLocation, List<ResearchNodeDefinition>>();
        GroupedProfile.supported(research.definitions(), blueprints, inputs.blocked(), inputs.exempt(), true)
                .values().forEach(node ->
                definitions.computeIfAbsent(node.identity().profile(), ignored -> new ArrayList<>()).add(node));
        for (var profile : research.profiles().keySet()) {
            var classic = ClassicResearchAdapter.resolve(profile, research, blueprints, tiers, automatic, inputs);
            var explicit = definitions.getOrDefault(profile, List.of());
            var nodes = new ArrayList<Node>();
            var claimed = new HashSet<ResourceLocation>();
            for (var definition : explicit) {
                nodes.add(resolve(definition, classic, research, recipes, inputs));
                for (var grant : definition.grants()) {
                    if (grant.key().type() == UnlockKey.Type.BLUEPRINT) claimed.add(grant.key().id());
                }
            }
            classic.individuals().forEach((id, node) -> {
                if (!claimed.contains(id)) nodes.add(claimed.isEmpty() ? node : rebase(node, claimed));
            });
            var catalog = new ResolvedResearchCatalog(profile, classic.tree(),
                    classic.tree().map(research::authoredBranches).orElse(List.of()), classic.authority(), nodes);
            if (!explicit.isEmpty()) catalog = ResearchDependencies.validate(catalog);
            profiles.put(profile, catalog);
        }
        return new ResearchCatalogPublication(revision, inputs.config().activeProfileId(), profiles,
                recipes.bindings(), recipes.meanings(), recipes.unavailable(), recipes.managed());
    }

    // A legacy edge to a newly grouped blueprint still asks for that one member.
    private static Node rebase(Node node, Set<ResourceLocation> claimed) {
        var groups = node.requirements().stream().map(group -> group.stream().map(r -> claimed.contains(r.id())
                ? new NodeRequirement(NodeRequirement.Type.BLUEPRINT, r.id()) : r).toList()).toList();
        return new Node(node.identity(), node.category(), node.grants(), groups, node.cost(), node.tier(),
                node.visibility(), node.available(), node.classic(), node.definition());
    }

    private static Node resolve(ResearchNodeDefinition definition, ClassicResearchAdapter.Profile classic,
            BlueprintResearchSnapshot snapshot, ResearchRecipeIndex recipes, ResearchCatalogInputs inputs) {
        var id = definition.identity();
        var category = definition.placement().category();
        var domain = snapshot.domainPolicy(id.profile(), category);
        var profile = snapshot.profiles().get(id.profile());
        boolean available = definition.enabled() && domain.treeEnabled() && domain.researchEnabled()
                && profile.treeEnabled() && profile.researchEnabled() && profile.journalEnabled()
                && inputs.config().blueprintsEnabled() && inputs.config().researchEnabled() && inputs.config().journalEnabled();
        long total = 0;
        int level = 1;
        for (var grant : definition.grants()) {
            var key = grant.key();
            if (key.type() == UnlockKey.Type.PERMISSION) {
                if (!snapshot.definitions().unlocks().containsKey(key.id())) {
                    throw new IllegalArgumentException("Unknown permission " + key.id() + " in " + id);
                }
                if (definition.cost().isEmpty() && !definition.options().free()) throw new IllegalArgumentException("Permission requires explicit cost in " + id);
                if (recipes.unavailable().containsKey(key)) available = false;
                continue;
            }
            Node original = classic.individuals().get(key.id());
            if (original == null) throw new IllegalArgumentException("Unknown blueprint " + key.id() + " in " + id);
            if (original.category() != category) {
                throw new IllegalArgumentException("Contradictory category for " + key.id() + " in " + id);
            }
            if (original.classic().orElseThrow().blocked() || original.classic().orElseThrow().exempt()) available = false;
            if (definition.acquisitionOf(key) != ResearchNodeDefinition.Acquisition.BLUEPRINT_ONLY) {
                total += original.cost().points();
            }
            level = Math.max(level, original.tier());
        }
        if (definition.options().free()) total = 0;
        if (definition.cost().isEmpty() && total > PlayerProgressionLimits.MAX_RESEARCH_POINTS) {
            throw new IllegalArgumentException("Automatic price overflow in " + id);
        }
        BlueprintResearchCost cost = definition.cost().isPresent()
                ? inputs.config().researchCostMode().apply(definition.cost().orElseThrow())
                : new BlueprintResearchCost((int) total, List.of());
        long full = (long) cost.points() * definition.options().percent();
        long max = PlayerProgressionLimits.MAX_RESEARCH_POINTS;
        if (full > max * 100 || full * definition.options().copyPercent() > max * 10_000) {
            throw new IllegalArgumentException("Project price multiplier exceeds the supported maximum in " + id);
        }
        return new Node(id, category, definition.grants().stream().map(ResearchNodeDefinition.Grant::key).toList(),
                definition.requirements(), cost, definition.tier().orElse(level),
                // The undiscovered-item ceiling belongs to each player's Journal, not the shared node.
                definition.visibility().atMost(profile.visibility()),
                available,
                Optional.empty(), Optional.of(definition));
    }
}
