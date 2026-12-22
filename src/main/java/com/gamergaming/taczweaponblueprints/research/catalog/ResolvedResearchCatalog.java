package com.gamergaming.taczweaponblueprints.research.catalog;

import java.util.*;
import com.gamergaming.taczweaponblueprints.progression.ResearchPathAuthority;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeBranch;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeContract.Domain;
import com.gamergaming.taczweaponblueprints.resource.research.*;
import net.minecraft.resources.ResourceLocation;

/** Immutable structural graph for one profile. Discovery, ownership and payment are evaluated separately. */
public final class ResolvedResearchCatalog {
    public record Classic(Optional<ResearchTechTreePlacementResolver.EffectiveSelection> placement,
            boolean entryPoint, boolean requiresDiscovery, boolean journalEnabled, boolean treeEnabled,
            boolean researchEnabled, boolean blocked, boolean exempt, Optional<ResourceLocation> rule) {}

    public record Node(ResearchNodeId identity, Domain category, List<UnlockKey> grants,
            List<List<NodeRequirement>> requirements, BlueprintResearchCost cost, int tier,
            JournalVisibility visibility, boolean available, Optional<Classic> classic,
            Optional<ResearchNodeDefinition> definition) {
        public Node {
            grants = List.copyOf(grants);
            requirements = requirements.stream().map(List::copyOf).toList();
            if (classic.isPresent() == definition.isPresent() || tier < 1 || tier > 3) {
                throw new IllegalArgumentException("Invalid research node " + identity);
            }
        }

        Node unavailable() {
            return new Node(identity, category, grants, requirements, cost, tier, visibility, false, classic, definition);
        }

        /** The list and the detached player preview must disclose the same whole node. */
        public boolean visibleTo(java.util.function.Predicate<ResourceLocation> disclosed) {
            return visibility.revealsExactPolicy()
                    && (definition.isPresent() || classic.orElseThrow().treeEnabled())
                    && grants.stream().allMatch(k -> k.type() == UnlockKey.Type.PERMISSION || disclosed.test(k.id()));
        }

        public boolean mandatory() {
            return definition.map(ResearchNodeDefinition::mandatory).orElse(false);
        }
    }

    private final boolean typed;
    private final ResourceLocation profile;
    private final Optional<ResourceLocation> tree;
    private final List<ResearchTechTreeBranch> branches;
    private final ResearchPathAuthority authority;
    private final Map<ResearchNodeId, Node> nodes;
    private final Map<UnlockKey, ResearchNodeId> owners;
    private final Map<NodeRequirement, List<ResearchNodeId>> dependents;

    ResolvedResearchCatalog(ResourceLocation profile, Optional<ResourceLocation> tree,
            List<ResearchTechTreeBranch> branches, ResearchPathAuthority authority, Collection<Node> resolved) {
        this.profile = profile;
        this.tree = tree;
        this.branches = List.copyOf(branches);
        this.authority = authority;
        if (resolved.size() > 4096) throw new IllegalArgumentException("Too many research nodes in " + profile);
        var byId = new LinkedHashMap<ResearchNodeId, Node>();
        var byUnlock = new LinkedHashMap<UnlockKey, ResearchNodeId>();
        var reverse = new LinkedHashMap<NodeRequirement, List<ResearchNodeId>>();
        resolved.stream().sorted(Comparator.comparing(n -> n.identity().id().toString())).forEach(node -> {
            var id = node.identity();
            if (!profile.equals(id.profile()) || byId.putIfAbsent(id, node) != null) {
                throw new IllegalArgumentException("Conflicting research node " + id);
            }
            for (var key : node.grants()) {
                var previous = byUnlock.putIfAbsent(key, id);
                if (previous != null) throw new IllegalArgumentException("Duplicate owner of " + key + " in " + previous + " and " + id);
            }
            for (var group : node.requirements()) {
                for (var ref : group) reverse.computeIfAbsent(ref, ignored -> new ArrayList<>()).add(id);
            }
        });
        reverse.replaceAll((key, value) -> List.copyOf(value));
        typed = byId.values().stream().anyMatch(node -> node.definition().isPresent());
        nodes = Collections.unmodifiableMap(byId);
        owners = Collections.unmodifiableMap(byUnlock);
        dependents = Collections.unmodifiableMap(reverse);
    }

    public boolean typed() { return typed; }
    public ResourceLocation profile() { return profile; }
    public Optional<ResourceLocation> tree() { return tree; }
    public List<ResearchTechTreeBranch> branches() { return branches; }
    public ResearchPathAuthority authority() { return authority; }
    public Map<ResearchNodeId, Node> nodes() { return nodes; }
    public Map<UnlockKey, ResearchNodeId> owners() { return owners; }
    public Map<NodeRequirement, List<ResearchNodeId>> dependents() { return dependents; }

    /** Keep structural links for placement and validation even when purchases skip ordinary requirements. */
    public List<List<NodeRequirement>> purchaseRequirements(ResearchNodeId id) {
        var node = nodes.get(id);
        if (node == null) throw new IllegalArgumentException("Unknown node " + id);
        if (!authority.targetOnly()) return node.requirements();
        return node.requirements().stream()
                .filter(group -> group.get(0).type() == NodeRequirement.Type.GATE).toList();
    }

    public Optional<Node> dependency(NodeRequirement reference) {
        var id = reference.isUnlock() ? owners.get(reference.unlock()) : new ResearchNodeId(profile, reference.id());
        return Optional.ofNullable(nodes.get(id));
    }
}
