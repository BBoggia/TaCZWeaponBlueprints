package com.gamergaming.taczweaponblueprints.network;

import java.util.*;
import com.gamergaming.taczweaponblueprints.network.ProjectPage.*;
import com.gamergaming.taczweaponblueprints.progression.project.*;
import com.gamergaming.taczweaponblueprints.research.catalog.*;
import com.gamergaming.taczweaponblueprints.research.catalog.ResolvedResearchCatalog.Node;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchDomainAvailability;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeContract.Domain;
import net.minecraft.resources.ResourceLocation;

/** The only conversion from private node definitions to player-facing tiles and route links. */
record ResearchMapProjection(List<Tile> tiles, Set<ResearchNodeId> visible, Map<ProjectPlanner.Choice,Integer> edges) {
    static ResearchMapProjection build(ResearchCatalogPublication catalog, ProjectProgress progress,
            Set<ResourceLocation> disclosed, Map<Domain,ResearchDomainAvailability> domains) {
        var graph = catalog.active().orElseThrow();
        var nodes = graph.nodes().values().stream()
                .filter(n -> domains.getOrDefault(n.category(), ResearchDomainAvailability.AVAILABLE)
                        == ResearchDomainAvailability.AVAILABLE)
                .filter(n -> n.definition().map(ResearchNodeDefinition::enabled).orElse(true))
                .filter(n -> n.visibleTo(disclosed::contains))
                .filter(n -> n.grants().stream().noneMatch(k -> k.type() == UnlockKey.Type.PERMISSION
                        && catalog.permissionOutput(k).isEmpty()))
                .toList();
        var visible = nodes.stream().map(Node::identity).collect(java.util.stream.Collectors.toUnmodifiableSet());
        var tiles = new ArrayList<Tile>();
        var edges = new HashMap<ProjectPlanner.Choice,Integer>();
        for (var node : nodes) {
            var def = node.definition();
            var links = new ArrayList<Link>();
            int group = 0;
            for (int original = 0; original < node.requirements().size(); original++) {
                int before = links.size();
                for (var ref : node.requirements().get(original)) {
                    var parent = graph.dependency(ref).orElse(null);
                    // Never serialize a placeholder count or an ordinal hole for a hidden alternative.
                    if (parent == null || !visible.contains(parent.identity())) continue;
                    int member = ref.isUnlock() ? parent.grants().indexOf(ref.unlock()) : -1;
                    boolean required = !graph.authority().targetOnly() || ref.type() == NodeRequirement.Type.GATE;
                    edges.put(new ProjectPlanner.Choice(node.identity(), original, ref), links.size());
                    links.add(new Link(group, ref.type(), parent.identity().id().toString(), member,
                            required, progress.satisfies(ref)));
                }
                if (links.size() > before) group++;
            }
            var rewards = node.grants().stream().map(key -> {
                boolean known = progress.knows(key);
                var display = key.type() == UnlockKey.Type.PERMISSION ? catalog.permissionOutput(key).map(output -> {
                    var provider = output.provider();
                    var kind = ResearchUnlockDefinition.MELEE.equals(provider) ? OutputKind.MELEE
                            : ResearchUnlockDefinition.TAG.equals(provider) ? OutputKind.TAG
                            : ResearchUnlockDefinition.VARIANT.equals(provider) ? OutputKind.VARIANT : OutputKind.ITEM;
                    return new Display(kind,Optional.of(output.id()));
                }).orElse(Display.NONE) : Display.NONE;
                return new Reward(key, known, !known && ProjectProgress.acquisition(node,key)
                        == ResearchNodeDefinition.Acquisition.BLUEPRINT_ONLY, display);
            }).toList();
            tiles.add(new Tile(node.identity().id().toString(), def.map(d -> d.display().name()).orElse(""),
                    def.map(d -> d.display().icon().toString()).orElse("minecraft:paper"), node.category(),
                    def.map(d -> d.placement().branch().toString()).orElse(""),
                    def.map(d -> d.placement().rank()).orElse(0),
                    def.map(d -> Kind.valueOf(d.kind().name())).orElse(Kind.CLASSIC),
                    progress.state(node).status(), node.tier(), rewards, links));
        }
        return new ResearchMapProjection(List.copyOf(tiles), visible, Map.copyOf(edges));
    }
}
