package com.gamergaming.taczweaponblueprints.research.designer;
import com.gamergaming.taczweaponblueprints.progression.*;
import com.gamergaming.taczweaponblueprints.progression.project.*;
import com.gamergaming.taczweaponblueprints.research.catalog.*;
import com.gamergaming.taczweaponblueprints.capabilities.PlayerRecipeData;
import com.google.gson.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import net.minecraft.resources.ResourceLocation;
import static org.junit.jupiter.api.Assertions.*;

class DesignerProjectRegressionTest {
    final DesignerPropertiesSimulationTest fixtures = new DesignerPropertiesSimulationTest();
    @Test void classicTestUsesProjectRouteForDownstreamRewards(){
        var f=fixtures.fixture("split_merge");
        var c=f.context().capture();
        var p=f.project().upgradeCopy();
        var group=DesignerProjects.create(p,"project","weapons");
        group.getAsJsonObject("display").addProperty("name","Group");
        for(var name:List.of("root","left","right")) group.getAsJsonArray("grants").add(DesignerProjects.reference("blueprint","designer_fixture:"+name));
        group.add("cost",JsonParser.parseString("{\"points\":30,\"ingredients\":[]}"));
        var project=DesignerProjects.review(p,c,group,false).result();
        var candidate=DesignerResearchProperties.evaluate(project,f.context());
        var end=ResourceLocation.tryParse("designer_fixture:end");
        var state=new DesignerSimulation.State(Set.of(), c.json().getAsJsonObject("catalog").keySet(),Set.of(),DesignerSimulation.testSupplies(project,c),500,3,false,TreeResearchResultMode.DIRECT_LEARN,List.of());
        var result=DesignerSimulation.evaluate(candidate,f.context(),state,Optional.of(end));
        assertTrue(result.ready(), result.checks().toString());
        assertEquals(38, result.quote().orElseThrow().pointCost());
        assertEquals(4, result.unlocks().size());
        var after = DesignerSimulation.unlock(result, DesignerCapturedSettings.progression(c,candidate.profile()).currencyPolicy());
        assertTrue(after.learned().contains(end.toString()));
        var graph=DesignerProjects.resolve(candidate.snapshot(),f.context(),candidate.profile().toString());
        var path=ProjectPlanner.plan(graph,new PlayerRecipeData(),new ResearchNodeId(candidate.profile(),end),TreeResearchResultMode.DIRECT_LEARN,new ProjectPlanner.Rules((n,keys)->n.available(),n->false,id->null));
        assertEquals(path.orElseThrow().points(), result.quote().orElseThrow().pointCost());
    }
    @Test void onlyDisclosedEnabledProjectsCanBePurchased(){
        for(String kind:List.of("hidden","disabled","material","known","manual","stock")){
            var f=fixtures.fixture("single");
            var c=f.context().capture();
            var p=f.project().upgradeCopy();
            var node=DesignerProjects.create(p,"project","weapons");
            var name=p.draft().nodes().get(0).blueprintId().get();
            node.getAsJsonObject("display").addProperty("name","Project");
            node.getAsJsonArray("grants").add(DesignerProjects.reference("blueprint",name));
            node.add("cost",JsonParser.parseString("{\"points\":30,\"ingredients\":[]}"));
            if(kind.equals("disabled"))p=DesignerResearchProperties.change(p,p.draft().nodes().get(0).id(),DesignerResearchProperties.Field.RESEARCH,Optional.of(new JsonPrimitive(false))).result();
            if(kind.equals("hidden"))node.addProperty("visibility","hidden");
            if(kind.equals("manual"))node.addProperty("completion","manual");
            if(kind.equals("stock")){var root=p.json();root.getAsJsonObject("draft").getAsJsonObject("profile").getAsJsonObject("definition").addProperty("visibility","silhouette");p=ResearchDesignerProject.fromJson(root);}
            var proposal=DesignerProjects.review(p,c,node,false);
            var project=proposal.result();
            var known=kind.equals("manual")||kind.equals("known")?Set.of(name):Set.<String>of();
            var state=new DesignerSimulation.State(known,Set.of(name),Set.of(),DesignerSimulation.testSupplies(project,c),500,3,false,TreeResearchResultMode.DIRECT_LEARN,List.of());
            var r=DesignerProjectSimulation.test(project,c,node.get("id").getAsString(),new DesignerProjectSimulation.Input(state,Map.of(),ProjectKnowledge.EMPTY));
            assertEquals(Set.of("manual", "material").contains(kind), r.after().isPresent(), kind + r.notes());
            if (kind.equals("manual")) assertEquals(0, r.plan().orElseThrow().points());
        }
    }

    @Test void sparseCaptureKeepsCatalogEntriesOutsideTheAuthoredTree() {
        var raw = fixtures.fixture("single").context().capture().json();
        var context = contextOf(raw);
        var trees = context.getAsJsonObject("definitions").getAsJsonObject("research_tech_trees");
        for (var tree : trees.entrySet()) tree.getValue().getAsJsonObject().remove("weapon_placement_mode");
        for (var node : context.getAsJsonObject("resolved_nodes").entrySet())
            node.getValue().getAsJsonObject().remove("placement");
        var capture = ResearchDesignerCapture.create(UUID.randomUUID(), raw.getAsJsonObject("revisions"), context);
        var draft = ResearchDesignerConversion.createCustom(capture, "sparse", "Sparse").project();
        assertTrue(draft.draft().nodes().isEmpty());
        assertEquals(1, new DesignerCapturedContext(capture).catalog().size());
    }

    private static JsonObject contextOf(JsonObject raw) {
        var context = new JsonObject();
        for (var key : List.of("profile_id", "catalog_export_format", "definitions", "settings", "catalog",
                "resolved_nodes", "registry_facts", "dependencies", "conversion_notes", "context_completeness"))
            context.add(key, raw.get(key));
        return context;
    }

    @Test void itemsOnlyRejectsImplicitlyFreeProjectsAndMilestones(){
        var f=fixtures.fixture("single");
        var raw=f.context().capture().json();
        var ctx=contextOf(raw);
        ctx.getAsJsonObject("settings").getAsJsonObject("effective").getAsJsonObject("progression").addProperty("researchCostMode","ITEMS_ONLY");
        var capture=ResearchDesignerCapture.create(UUID.randomUUID(),raw.getAsJsonObject("revisions"),ctx);
        var p=ResearchDesignerConversion.createCustom(capture,"review","Review").project().upgradeCopy();
        var name=p.draft().nodes().get(0).blueprintId().get();
        for(var kind:List.of("project","milestone")){
            var n=DesignerProjects.create(p,kind,"weapons");
            n.getAsJsonObject("display").addProperty("name",kind);
            if(kind.equals("project"))n.getAsJsonArray("grants").add(DesignerProjects.reference("blueprint",name));
            var change=DesignerProjects.review(p,capture,n,false);
            var state=new DesignerSimulation.State(Set.of(),Set.of(name),Set.of(),List.of(),0,3,false,TreeResearchResultMode.DIRECT_LEARN,List.of());
            var r=DesignerProjectSimulation.test(change.result(),capture,n.get("id").getAsString(),new DesignerProjectSimulation.Input(state,Map.of(),ProjectKnowledge.EMPTY));
            assertTrue(r.after().isEmpty(), kind + r.notes());
            n.add("options", JsonParser.parseString("{\"free\":true}"));
            if (kind.equals("milestone")) n.getAsJsonObject("cost").addProperty("points", 0);
            var free = DesignerProjects.review(p, capture, n, false).result();
            var allowed = DesignerProjectSimulation.test(free, capture, n.get("id").getAsString(),
                    new DesignerProjectSimulation.Input(state, Map.of(), ProjectKnowledge.EMPTY));
            assertTrue(allowed.after().isPresent(), allowed.notes().toString());
            assertTrue(change.changes().stream().anyMatch(line -> line.contains("No active cost")), change.changes().toString());
        }
    }
    @Test void addingAParentRecomputesInheritedRequirements(){
        var f=fixtures.fixture("inclusive_or");
        var p=f.project().upgradeCopy();
        var c=f.context().capture();
        var n=DesignerProjects.create(p,"project","weapons");
        n.getAsJsonObject("display").addProperty("name","Branch");
        for(String bp:List.of("right","left"))n.getAsJsonArray("grants").add(DesignerProjects.reference("blueprint","designer_fixture:"+bp));
        var change=DesignerProjects.review(p,c,n,false);
        var grouped=change.result();
        var original=grouped.draft().projects().get(0).json();
        var edited=original.deepCopy();
        edited.getAsJsonArray("grants").add(DesignerProjects.reference("blueprint","designer_fixture:root"));
        var expanded = DesignerProjects.review(ResearchDesignerProject.fromJson(grouped.json()), c, edited, false, Optional.of(original)).result();
        var saved = expanded.draft().projects().get(0).json();
        assertTrue(saved.getAsJsonArray("requirements").isEmpty());
        var reduced = saved.deepCopy();
        reduced.getAsJsonArray("grants").remove(2);
        var restored = DesignerProjects.review(expanded,c,reduced,false,Optional.of(saved)).result();
        assertEquals(original,restored.draft().projects().get(0).json());
    }
}
