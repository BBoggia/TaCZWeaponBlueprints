package com.gamergaming.taczweaponblueprints.client;

import java.util.*;
import java.util.function.Supplier;
import com.gamergaming.taczweaponblueprints.network.ProjectPage;
import com.gamergaming.taczweaponblueprints.research.catalog.NodeRequirement;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTreeGraph;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeContract.Domain;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreePresentation;
import net.minecraft.resources.ResourceLocation;

/** Only placement inputs may enter this cache. A new menu must obtain its own disclosure and offers. */
final class ResearchSheetGeometry {
    private record Individual(ResourceLocation id, String type, int tier, Object slot, Object visibility,
            List<Group> groups) {}
    private record Group(List<ResourceLocation> visible, int hidden, int external) {}
    private record Edge(int group, String parent, NodeRequirement.Type type, boolean required) {}
    private record Owner(String id, String branch, int rank, ProjectPage.Kind kind, int tier, List<Edge> links) {}
    private record Shape(Domain domain, TechTreeSheetLayout.Arrangement arrangement,
            Optional<ResearchTechTreePresentation.DomainView> view, List<?> bands, boolean mixed,
            List<Individual> individuals, List<Owner> owners, boolean roomy) {}
    private static Shape last;
    private static TechTreeSheetLayout geometry;

    static void clear() { last = null; geometry = null; }

    static TechTreeSheetLayout resolve(Domain domain, TechTreeSheetLayout.Arrangement arrangement,
            Optional<ResearchTechTreePresentation.DomainView> view, List<?> bands, ResearchTreeGraph graph,
            boolean mixed, Collection<ProjectPage.Tile> catalog, Supplier<TechTreeSheetLayout> build) {
        return resolve(domain, arrangement, view, bands, graph, mixed, catalog, false, build);
    }

    static TechTreeSheetLayout resolve(Domain domain, TechTreeSheetLayout.Arrangement arrangement,
            Optional<ResearchTechTreePresentation.DomainView> view, List<?> bands, ResearchTreeGraph graph,
            boolean mixed, Collection<ProjectPage.Tile> catalog, boolean roomy, Supplier<TechTreeSheetLayout> build) {
        var individuals = graph.nodes().stream().map(n -> new Individual(n.blueprintId(), n.itemType(),
                n.benchTier(), n.displaySlotId(), n.visibility(), graph.requirementGroupsOf(n.blueprintId()).stream()
                        .map(g -> new Group(g.visibleAlternativeIds(), g.hiddenAlternativeCount(),
                                g.externalAlternativeCount())).toList())).toList();
        var owners = catalog.stream().filter(t -> t.domain() == domain)
                .map(t -> new Owner(t.id(), t.branch(), t.rank(), t.kind(), t.tier(),
                        t.links().stream().map(l -> new Edge(l.group(), l.parent(), l.type(), l.required())).toList())).toList();
        var key = new Shape(domain, arrangement, view, bands, mixed, individuals, owners, roomy);
        if (!key.equals(last)) {
            geometry = build.get();
            last = key;
        }
        return geometry;
    }

    private ResearchSheetGeometry() {}
}
