package com.gamergaming.taczweaponblueprints.research.catalog;

import java.util.*;
import com.gamergaming.taczweaponblueprints.research.catalog.ResolvedResearchCatalog.Node;

/** Check the mixed graph before publication, including cycles through a reward's owning node. */
final class ResearchDependencies {
    private final ResolvedResearchCatalog catalog;
    private final Set<ResearchNodeId> visiting = new HashSet<>();
    private final Map<ResearchNodeId, Path> paths = new HashMap<>();

    private record Path(int depth, boolean reachable, boolean available) {}

    private ResearchDependencies(ResolvedResearchCatalog catalog) {
        this.catalog = catalog;
    }

    static ResolvedResearchCatalog validate(ResolvedResearchCatalog catalog) {
        var check = new ResearchDependencies(catalog);
        var disabled = new HashSet<ResearchNodeId>();
        for (var node : catalog.nodes().values()) {
            if (node.definition().isEmpty()) continue;
            var path = check.visit(node, 1);
            if (node.available() && !path.available()) disabled.add(node.identity());
        }
        if (disabled.isEmpty()) return catalog;
        return new ResolvedResearchCatalog(catalog.profile(), catalog.tree(), catalog.branches(), catalog.authority(),
                catalog.nodes().values().stream().map(n -> disabled.contains(n.identity()) ? n.unavailable() : n).toList());
    }

    private Path visit(Node node, int depth) {
        var id = node.identity();
        var known = paths.get(id);
        if (known != null) return known;
        if (depth > 64) throw new IllegalArgumentException("Research dependency depth exceeds 64 at " + id);
        if (!visiting.add(id)) throw new IllegalArgumentException("Research dependency cycle through " + id);
        // Server toggles and missing optional providers can suspend a path without invalidating its definition.
        boolean reachable = node.definition().map(ResearchNodeDefinition::enabled).orElse(true);
        boolean available = node.available();
        int longest = 1;
        for (var group : node.requirements()) {
            boolean any = false;
            boolean usable = false;
            for (var ref : group) {
                var target = catalog.dependency(ref).orElse(null);
                if (target == null) {
                    if (node.classic().isPresent()) continue; // Legacy missing alternatives stay unresolved.
                    throw new IllegalArgumentException("Unknown research requirement " + ref + " in " + id);
                }
                if (target.identity().equals(id)) {
                    throw new IllegalArgumentException("Self-dependency through " + ref + " in " + id);
                }
                if (target.mandatory() != (ref.type() == NodeRequirement.Type.GATE)) {
                    throw new IllegalArgumentException("Use gate only for mandatory milestones in " + id + " for " + ref);
                }
                var dependency = visit(target, depth + 1);
                longest = Math.max(longest, dependency.depth() + 1);
                any |= dependency.reachable();
                // A learned blueprint may still satisfy a specific grant link if another
                // reward has suspended its owner's purchase route.
                usable |= dependency.available() || ref.type() == NodeRequirement.Type.BLUEPRINT;
            }
            reachable &= any;
            if (!catalog.authority().targetOnly() || group.get(0).type() == NodeRequirement.Type.GATE) {
                available &= usable;
            }
        }
        if (longest > 64) throw new IllegalArgumentException("Research dependency depth exceeds 64 at " + id);
        if (node.mandatory() && !reachable) throw new IllegalArgumentException("Unreachable mandatory milestone " + id);
        visiting.remove(id);
        var result = new Path(longest, reachable, available);
        paths.put(id, result);
        return result;
    }
}
