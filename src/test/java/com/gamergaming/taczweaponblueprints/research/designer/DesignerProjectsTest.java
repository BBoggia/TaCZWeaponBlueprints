package com.gamergaming.taczweaponblueprints.research.designer;

import static org.junit.jupiter.api.Assertions.*;
import com.gamergaming.taczweaponblueprints.progression.TreeResearchResultMode;
import com.gamergaming.taczweaponblueprints.progression.project.ProjectKnowledge;
import com.gamergaming.taczweaponblueprints.research.designer.io.*;
import com.google.gson.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DesignerProjectsTest {
    @TempDir Path game;
    private final DesignerPropertiesSimulationTest fixtures = new DesignerPropertiesSimulationTest();

    @Test void meleePermissionsRoundTripWithoutBecomingBlueprints() throws Exception {
        var fixture = fixtures.fixture("single");
        var raw = fixture.context().capture().json();
        assertTrue(DesignerMelee.choices(fixture.project(), fixture.context().capture()).isEmpty());
        var context = new JsonObject();
        for (var key : List.of("profile_id", "catalog_export_format", "definitions", "settings", "catalog",
                "resolved_nodes", "registry_facts", "dependencies", "conversion_notes", "context_completeness"))
            context.add(key, raw.get(key));
        context.getAsJsonObject("registry_facts").add("workbench_routes", JsonParser.parseString("""
            {
              "lrtactical:melee/dagger": {"item":"lrtactical:melee","provider":"lrtactical:melee",
                "output":"lrtactical:dagger","tags":[],"stations":["lrtactical:smith_table"]},
              "lrtactical:melee/karambit": {"item":"lrtactical:melee","provider":"lrtactical:melee",
                "output":"lrtactical:karambit","tags":[],"stations":["lrtactical:smith_table"]},
              "lrtactical:unknown": {"item":"lrtactical:melee","tags":[],"stations":[]}
            }
            """));
        var capture = ResearchDesignerCapture.create(UUID.randomUUID(), raw.getAsJsonObject("revisions"), context);
        var draft = ResearchDesignerConversion.createCustom(capture,"tools","Tools").project().upgradeCopy();
        var choices = DesignerMelee.choices(draft,capture);
        assertEquals(2, choices.size());
        var node = group(draft);
        for (var choice : choices) node.getAsJsonArray("grants").add(DesignerProjects.reference("permission",choice.permission()));
        var project = DesignerProjects.review(draft,capture,node,false).result();
        var pack = ResearchDesignerExport.prepare(new ResearchDesignerSession(project).checkpoint(), Optional.of(capture));
        var snapshot = ResearchDesignerCompiler.decodeResources(ResearchDesignerExport.resources(DesignerArchive.read(pack.datapack())));
        assertEquals(2, snapshot.definitions().unlocks().size());
        for (var choice : choices) {
            var rule = snapshot.definitions().unlocks().get(net.minecraft.resources.ResourceLocation.tryParse(choice.permission()));
            assertTrue(rule.optional());
            assertEquals(choice.weapon(),rule.output().id().toString());
            assertEquals(choice.recipes().get(0),rule.recipes().get(0).toString());
        }
        var restored = ResearchDesignerExport.readProject(pack.projectBundle()).checkpoint().project();
        assertEquals(project, restored);
        assertEquals(draft, DesignerProjects.review(restored,capture,restored.draft().projects().get(0).json(),true).result());
    }

    private JsonObject group(ResearchDesignerProject p, String... rewards) {
        var node = DesignerProjects.create(p, "project", "weapons");
        node.getAsJsonObject("display").addProperty("name", "Field kits");
        for (String reward : rewards) node.getAsJsonArray("grants").add(DesignerProjects.reference("blueprint", "designer_fixture:" + reward));
        node.add("cost", JsonParser.parseString("""
                {"points":30,"ingredients":[{"items":["minecraft:iron_ingot"],"count":2}]}
                """));
        return node;
    }

    @Test void upgradeUndoRecoverySplitAndRoundTrip() throws Exception {
        var f = fixtures.fixture("split_merge");
        var store = new ResearchDesignerProjectStore(game);
        var original = new ResearchDesignerSession(f.project());
        store.save(original);
        var session = store.saveAs(original, true);
        var p = session.project();
        var capture = f.context().capture();
        assertNotEquals(f.project().projectId(), p.projectId());
        var node = group(p, "root", "left", "right");
        var proposal = DesignerProjects.review(p, capture, node, false);
        proposal.commit(session);
        assertThrows(IllegalStateException.class, () -> proposal.commit(session));
        session.undo();
        assertEquals(p, session.project());
        session.redo();
        store.save(session);
        var reopened = store.load(p.projectId()).session(false);
        assertEquals(session.project(), reopened.project());
        assertEquals(f.project(), store.load(f.project().projectId()).session(false).project());
        var pack = ResearchDesignerExport.prepare(reopened.checkpoint(), Optional.of(capture));
        var files = DesignerArchive.read(pack.datapack());
        var snapshot = ResearchDesignerCompiler.decodeResources(ResearchDesignerExport.resources(files));
        assertEquals(1, snapshot.definitions().projects().size());
        assertEquals(3, snapshot.definitions().projects().values().iterator().next().grants().size());
        assertEquals(reopened.project(), ResearchDesignerExport.readProject(pack.projectBundle()).checkpoint().project());
        DesignerProjects.review(reopened.project(), capture, node, true).commit(reopened);
        assertEquals(p, reopened.project());
    }

    @Test void ambiguousAlternativesAndDuplicateOwnersCannotCommit() {
        var f = fixtures.fixture("inclusive_or");
        var p = f.project().upgradeCopy();
        var c = f.context().capture();
        assertThrows(IllegalArgumentException.class, () -> DesignerProjects.review(p, c, group(p, "left", "end"), false));
        var next = DesignerProjects.review(p, c, group(p, "left", "right"), false).result();
        assertThrows(IllegalArgumentException.class, () -> DesignerProjects.review(next, c, group(next, "left", "support"), false));
        var cyclic = group(p, "root");
        var refs = new JsonArray();
        refs.add(DesignerProjects.reference("blueprint", "designer_fixture:left"));
        cyclic.getAsJsonArray("requirements").add(refs);
        assertThrows(IllegalArgumentException.class, () -> DesignerProjects.review(p, c, cyclic, false));
    }

    @Test void directAndPrintedPurchasesUseDetachedKnowledge() {
        var f = fixtures.fixture("split_merge");
        var p = f.project().upgradeCopy();
        var node = group(p, "root", "left", "right");
        node.addProperty("completion", "manual");
        var capture = f.context().capture();
        var next = DesignerProjects.review(p, capture, node, false).result();
        var known = Set.of("designer_fixture:root");
        for (var mode : TreeResearchResultMode.values()) {
            var state = new DesignerSimulation.State(known, f.context().capture().json().getAsJsonObject("catalog").keySet(),
                    Set.of(), DesignerSimulation.testSupplies(next, capture), 100, 3, false, mode, List.of());
            var input = new DesignerProjectSimulation.Input(state, Map.of("designer_fixture:left", 1), ProjectKnowledge.EMPTY);
            var result = DesignerProjectSimulation.test(next, capture, node.get("id").getAsString(), input);
            assertTrue(result.after().isPresent(), result.notes().toString());
            var after = result.after().orElseThrow();
            assertEquals(mode.learnsDirectly() ? 20 : 30, result.plan().orElseThrow().points());
            assertEquals(mode.learnsDirectly() ? 3 : 1, after.state().learned().size());
            assertEquals(mode.learnsDirectly() ? 1 : 0, after.knowledge().confirmations().size());
            assertEquals(mode.learnsDirectly() ? 0 : 1, after.state().outputs().size());
            assertEquals(known, state.learned());
        }
    }

    @Test void stockDefaultsRequireAnExplicitReversibleProfileChange() {
        var f = fixtures.fixture("single");
        var root = f.project().upgradeCopy().json();
        var profile = root.getAsJsonObject("draft").getAsJsonObject("profile").getAsJsonObject("definition");
        profile.addProperty("tree_enabled", false);
        profile.addProperty("visibility", "silhouette");
        var p = ResearchDesignerProject.fromJson(root);
        var session = new ResearchDesignerSession(p);
        assertTrue(DesignerProjects.needsProfileAccess(p));
        var proposal = DesignerProjects.profileAccess(p);
        proposal.commit(session);
        assertFalse(DesignerProjects.needsProfileAccess(session.project()));
        assertEquals(p.draft().nodes(), session.project().draft().nodes());
        session.undo();
        assertEquals(p, session.project());
    }

    @Test void milestoneLinksAndStableIdsCannotBeSilentlyReplaced() {
        var f = fixtures.fixture("single");
        var capture = f.context().capture();
        var p = f.project().upgradeCopy();
        for (boolean mandatory : List.of(true, false)) {
            var gate = DesignerProjects.create(p, "milestone", "weapons");
            gate.getAsJsonObject("display").addProperty("name", "Workshop");
            gate.addProperty("mandatory", mandatory);
            var first = DesignerProjects.review(p, capture, gate, false).result();
            assertThrows(IllegalArgumentException.class, () -> DesignerProjects.review(first, capture, gate, false));
            var child = group(first, "root");
            child.addProperty("kind", "individual");
            var group = new JsonArray();
            group.add(DesignerProjects.reference(mandatory ? "gate" : "node", gate.get("id").getAsString()));
            child.getAsJsonArray("requirements").add(group);
            var linked = DesignerProjects.review(first, capture, child, false).result();
            assertThrows(IllegalArgumentException.class, () -> DesignerProjects.review(linked, capture, gate, true));
            var edit = child.deepCopy();
            edit.getAsJsonArray("requirements").remove(0);
            var changed = DesignerProjects.review(linked, capture, edit, false, Optional.of(child)).result();
            assertEquals(1, DesignerProjects.review(changed, capture, gate, true).result().draft().projects().size());
        }
    }

    @Test void unavailableInventoryAndFutureFormatsAreSafe() {
        var f = fixtures.fixture("single");
        var p = f.project().upgradeCopy();
        var node = group(p, "root");
        var c = f.context().capture();
        var project = DesignerProjects.review(p, c, node, false).result();
        var input = new DesignerProjectSimulation.Input(DesignerSimulation.State.empty(TreeResearchResultMode.DIRECT_LEARN),
                Map.of(), ProjectKnowledge.EMPTY);
        var preview = DesignerProjectSimulation.test(project, c, node.get("id").getAsString(), input);
        assertTrue(preview.after().isEmpty());
        assertTrue(input.state().learned().isEmpty());
        var unknown = project.json();
        unknown.getAsJsonObject("draft").getAsJsonArray("projects").get(0).getAsJsonObject().addProperty("format", 99);
        assertTrue(ResearchDesignerProject.open(DesignerJson.bytes(unknown, DesignerJson.PROJECT_BYTES)).readOnly());
    }

    @Test void disablingReproductionDropsOnlyTheInactiveCopyPrice() throws Exception {
        var fixture = fixtures.fixture("split_merge");
        var draft = fixture.project().upgradeCopy();
        var capture = fixture.context().capture();
        var node = group(draft,"root","left","right");
        node.add("options",JsonParser.parseString("{reproduce:true,copy_percent:50,revision:2}"));
        var saved = DesignerProjects.review(draft,capture,node,false).result();
        var original = saved.draft().projects().get(0).json();
        var edit = original.deepCopy();
        var options = edit.getAsJsonObject("options");
        options.addProperty("reproduce",false);
        assertThrows(IllegalArgumentException.class,
                () -> DesignerProjects.review(saved,capture,edit,false,Optional.of(original)));
        DesignerProjects.setReproduction(options,false);
        assertFalse(options.has("copy_percent"));
        assertEquals(2,options.get("revision").getAsInt());
        DesignerProjects.review(saved,capture,edit,false,Optional.of(original));
        DesignerProjects.setReproduction(options,true);
        assertTrue(options.get("reproduce").getAsBoolean());
        assertFalse(options.has("copy_percent"));
    }

    @Test void creativePreviewRequiresApprovalFromServerAndProfile() {
        for (boolean server : List.of(false,true)) for (boolean profile : List.of(false,true)) {
            var fixture = fixtures.fixture("split_merge",server);
            var capture = fixture.context().capture();
            var root = fixture.project().upgradeCopy().json();
            root.getAsJsonObject("draft").getAsJsonObject("profile").getAsJsonObject("definition")
                    .addProperty("creative_bypasses_cost",profile);
            var project = ResearchDesignerProject.fromJson(root);
            var node = group(project,"root","left","right");
            var saved = DesignerProjects.review(project,capture,node,false).result();
            var state = new DesignerSimulation.State(Set.of(),capture.json().getAsJsonObject("catalog").keySet(),
                    Set.of(),DesignerSimulation.testSupplies(saved,capture),100,3,true,
                    TreeResearchResultMode.DIRECT_LEARN,List.of());
            var result = DesignerProjectSimulation.test(saved,capture,node.get("id").getAsString(),
                    new DesignerProjectSimulation.Input(state,Map.of(),ProjectKnowledge.EMPTY));
            assertTrue(result.after().isPresent(),result.notes().toString());
            var plan = result.plan().orElseThrow();
            assertEquals(server && profile ? 0 : 30,plan.points());
            assertEquals(server && profile,plan.materials().isEmpty());
        }
    }
}
