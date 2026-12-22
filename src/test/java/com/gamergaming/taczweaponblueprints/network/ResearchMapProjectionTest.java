package com.gamergaming.taczweaponblueprints.network;

import static com.gamergaming.taczweaponblueprints.resource.research.ResearchBenchFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import com.gamergaming.taczweaponblueprints.capabilities.*;
import com.gamergaming.taczweaponblueprints.progression.TreeResearchResultMode;
import com.gamergaming.taczweaponblueprints.progression.fragment.BlueprintFragmentPolicy;
import com.gamergaming.taczweaponblueprints.progression.project.*;
import com.gamergaming.taczweaponblueprints.research.catalog.*;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchDomainAvailability;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeContract.Domain;
import java.util.*;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.*;

class ResearchMapProjectionTest {
    private static ResearchCatalogPublication catalog;
    private static final Set<ResourceLocation> ALL = Set.of(id("a"),id("b"),id("c"),id("d"),id("e"),id("classic"));
    private static final ProjectPlanner.Rules RULES = new ProjectPlanner.Rules((n,g) -> true,
            n -> false, key -> BlueprintFragmentPolicy.DISABLED);
    private final PlayerRecipeData data = new PlayerRecipeData();

    @BeforeAll static void boot() throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        catalog = mixed(true);
    }

    private ResearchMapProjection project(ResearchCatalogPublication publication, Set<ResourceLocation> disclosed) {
        return ResearchMapProjection.build(publication,new ProjectProgress(publication,data),disclosed,Map.of());
    }
    private ProjectPage.Tile find(ResearchMapProjection map, String path) {
        return map.tiles().stream().filter(tile -> tile.id().equals(id(path).toString())).findFirst().orElseThrow();
    }

    @Test void modeIsIndependentOfCurrentVisibility() throws Exception {
        assertFalse(classic().active().orElseThrow().typed());
        var only = projectsOnly();
        assertTrue(only.active().orElseThrow().typed());
        assertTrue(project(only,Set.of()).tiles().isEmpty());
        var map = project(only,ALL);
        assertEquals(2,map.tiles().size());
        assertEquals(6,map.tiles().stream().mapToLong(t -> t.rewards().size()).sum());
        assertTrue(ResearchMapProjection.build(only,new ProjectProgress(only,data),ALL,
                Map.of(Domain.WEAPONS, ResearchDomainAvailability.SERVER_DISABLED)).tiles().isEmpty());
    }

    @Test void hiddenAlternativeHasNoOwnerLinkNameCountOrChoice() {
        var visible = new HashSet<>(ALL);
        visible.remove(id("a"));
        var map = project(catalog,visible);
        assertFalse(map.visible().contains(node("fundamentals")));
        assertFalse(map.tiles().toString().contains("fundamentals"));
        var child = find(map,"member");
        assertEquals(1,child.links().size());
        var link = child.links().get(0);
        assertEquals(0,link.group());
        assertEquals(NodeRequirement.Type.PERMISSION,link.type());
        assertEquals("example:navigation",link.parent());
        var plan = ProjectPlanner.plan(catalog,data,node("member"),TreeResearchResultMode.DIRECT_LEARN,
                RULES.disclosedTo(visible::contains)).orElseThrow();
        assertEquals(15,plan.points());
        assertEquals(1,plan.choices().size());
        assertEquals(NodeRequirement.Type.PERMISSION,plan.choices().get(0).condition().type());
        assertEquals(0,map.edges().get(plan.choices().get(0)));
    }

    @Test void alternativeIdentityAndMemberCreditSurviveProjection() {
        data.addBlueprint("example:b");
        var map = project(catalog,ALL);
        var member = find(map,"member");
        assertEquals(2,member.links().size());
        assertEquals(1,member.links().stream().map(ProjectPage.Link::group).distinct().count());
        var plan = ProjectPlanner.plan(catalog,data,node("member"),TreeResearchResultMode.DIRECT_LEARN,RULES).orElseThrow();
        assertEquals(8,plan.points());
        var chosen = member.links().get(map.edges().get(plan.choices().get(0)));
        assertEquals(NodeRequirement.Type.BLUEPRINT,chosen.type());
        assertTrue(chosen.met());
        assertEquals("example:fundamentals",chosen.parent());
        assertFalse(member.links().stream().filter(l -> l.type()==NodeRequirement.Type.PERMISSION).findFirst().orElseThrow().met());
        assertEquals(ProjectProgress.Status.PARTIAL,find(map,"fundamentals").state());
    }

    @Test void targetOnlyKeepsPlacementAndOnlyChargesMissingGateSeparately() throws Exception {
        var map = project(mixed(false),ALL);
        assertFalse(find(map,"classic").links().get(0).required());
        var required = find(map,"advanced").links().stream().filter(ProjectPage.Link::required).toList();
        assertEquals(1,required.size());
        assertEquals(NodeRequirement.Type.GATE,required.get(0).type());
        assertEquals("example:workshop",required.get(0).parent());
    }

    @Test void directAndPhysicalRoutesCannotSilentlySwapActions() {
        var id = node("classic");
        var direct = ProjectPlanner.evaluate(catalog,data,id,TreeResearchResultMode.DIRECT_LEARN,RULES);
        assertEquals(38,direct.value().orElseThrow().points());
        var physical = Arrays.stream(TreeResearchResultMode.values()).filter(TreeResearchResultMode::createsPhysicalBlueprint)
                .findFirst().orElseThrow();
        var blocked = ProjectPlanner.evaluate(catalog,data,id,physical,RULES);
        assertEquals(ProjectPlanner.Failure.PREREQUISITE,blocked.failure().orElseThrow());
        data.addBlueprint("example:b");
        var quote = ProjectPlanner.evaluate(catalog,data,id,physical,RULES).value().orElseThrow();
        assertEquals(ProjectPlanner.Action.PRINT,quote.action());
        assertEquals(1,quote.steps().size());
        assertFalse(data.hasBlueprint("example:classic"));
    }
}
