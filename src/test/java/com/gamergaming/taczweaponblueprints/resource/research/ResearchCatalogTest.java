package com.gamergaming.taczweaponblueprints.resource.research;

import static org.junit.jupiter.api.Assertions.*;
import static com.gamergaming.taczweaponblueprints.resource.research.BlueprintResearchDataManagerTest.resource;
import static com.gamergaming.taczweaponblueprints.resource.research.BlueprintResearchDataManagerTest.resourceManager;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;

import com.gamergaming.taczweaponblueprints.compat.fzzy_config.BlueprintConfig;
import com.gamergaming.taczweaponblueprints.item.BlueprintData;
import com.gamergaming.taczweaponblueprints.capabilities.BlueprintLearningMutation;
import com.gamergaming.taczweaponblueprints.capabilities.PlayerRecipeData;
import com.gamergaming.taczweaponblueprints.progression.BlueprintProgressionConfigSnapshot;
import com.gamergaming.taczweaponblueprints.progression.DuplicateBlueprintPolicy;
import com.gamergaming.taczweaponblueprints.research.catalog.*;
import com.gamergaming.taczweaponblueprints.research.tree.automatic.tacz.*;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.profiling.InactiveProfiler;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

public class ResearchCatalogTest {
    public static ResearchCatalogPublication fixture(java.util.function.Consumer<Map<String,String>> customize,
            boolean earlier) throws IOException {
        return fixture(customize, earlier, blueprints(), ALIASES);
    }

    static ResearchCatalogPublication fixture(java.util.function.Consumer<Map<String,String>> customize,
            boolean earlier, Map<ResourceLocation, BlueprintData> catalog,
            Map<ResourceLocation, ResourceLocation> aliases) throws IOException {
        var resources = files();
        customize.accept(resources);
        var research = prepare(resources);
        var tiers = BlueprintProgressionPolicyResolver.resolve(research, catalog, 1, 1, Map.of(),
                new BlueprintConfig().researchFeatureSnapshot());
        return ResearchCatalogCompiler.compile(1, research, catalog, tiers,
                AutomaticWeaponPlacementCandidateManager.INSTANCE.publication(),
                new ResearchCatalogInputs(inputs(OUTPUTS).config().withEarlierResearch(earlier), aliases, OUTPUTS,
                        ignored -> false, ignored -> false), Optional.empty());
    }

    private static final ResourceLocation PROFILE = id("classic");
    private static final Map<ResourceLocation, ResourceLocation> ALIASES = Map.of(id("alias"), id("a"));
    private static final RecipeBinding.Output COMPASS = new RecipeBinding.Output(
            ResourceLocation.tryParse("minecraft:crafting"), ResourceLocation.tryParse("minecraft:compass"));
    private static final Map<ResourceLocation, RecipeBinding.Output> OUTPUTS = Map.of(
            id("compass"), COMPASS, id("alternative"), COMPASS);
    private static final List<String> FILES = List.of("research_profiles/classic", "research_projects/fundamentals",
            "research_projects/advanced", "research_projects/workshop", "research_projects/member",
            "research_projects/navigation", "research_unlocks/navigation");

    @BeforeAll
    static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static ResourceLocation id(String path) { return ResourceLocation.tryParse("example:" + path); }
    private static ResearchNodeId node(String path) { return new ResearchNodeId(PROFILE, id(path)); }

    private static Map<String, String> files() throws IOException {
        var files = new LinkedHashMap<String, String>();
        for (String file : FILES) {
            try (var stream = ResearchCatalogTest.class.getResourceAsStream(
                    "/research-projects/data/example/taczweaponblueprints/" + file + ".json")) {
                files.put(file, new String(Objects.requireNonNull(stream).readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return files;
    }

    private static BlueprintResearchSnapshot prepare(Map<String, String> files) {
        var resources = new LinkedHashMap<ResourceLocation, Resource>();
        files.forEach((file, json) -> resources.put(id("taczweaponblueprints/" + file + ".json"), resource(json)));
        return BlueprintResearchDataManager.INSTANCE.prepare(resourceManager(resources), InactiveProfiler.INSTANCE);
    }

    private static Map<ResourceLocation, BlueprintData> blueprints() {
        var catalog = new LinkedHashMap<ResourceLocation, BlueprintData>();
        for (String name : List.of("a", "b", "c", "d", "e", "classic")) {
            catalog.put(id(name), new BlueprintData(id(name).toString(), "example." + name, "tooltip",
                    id("recipe/" + name), null, "rifle", id("slot")));
        }
        return catalog;
    }

    public static BlueprintProgressionConfigSnapshot fixtureConfig() {
        return inputs(OUTPUTS).config();
    }

    private static ResearchCatalogInputs inputs(Map<ResourceLocation, RecipeBinding.Output> outputs) {
        var config = new BlueprintProgressionConfigSnapshot(true, true, true, JournalVisibility.FULL, true,
                DuplicateBlueprintPolicy.MANUAL_RECYCLING, false, 100, false, PROFILE);
        return new ResearchCatalogInputs(config, ALIASES, outputs, ignored -> false, ignored -> false);
    }

    private static ResearchCatalogPublication compile(BlueprintResearchSnapshot research,
            Map<ResourceLocation, BlueprintData> blueprints, Map<ResourceLocation, RecipeBinding.Output> outputs) {
        var tiers = BlueprintProgressionPolicyResolver.resolve(research, blueprints, 1, 1,
                Map.of(), new BlueprintConfig().researchFeatureSnapshot());
        return ResearchCatalogCompiler.compile(1, research, blueprints, tiers,
                AutomaticWeaponPlacementCandidateManager.INSTANCE.publication(), inputs(outputs), Optional.empty());
    }

    @Test
    void gridItemSelectionTracksSupportedRoutesAndKeepsExactAlternativesOpen() throws IOException {
        var extra = new HashMap<>(OUTPUTS);
        extra.put(id("third"), COMPASS);
        extra.put(id("other"), new RecipeBinding.Output(COMPASS.provider(), id("clock")));
        var resources = files();
        var exact = compile(prepare(resources), blueprints(), extra);
        assertEquals(OUTPUTS.keySet(), exact.grid().keySet());
        assertTrue(exact.gridItems().isEmpty());
        assertFalse(exact.bindings().containsKey(id("third")));
        resources.put("research_unlocks/navigation", """
                {"format":1,"provider":"minecraft:crafting","output":"minecraft:compass","enforce_when_disabled":true}
                """);
        var all = compile(prepare(resources), blueprints(), extra);
        assertEquals(Set.of(id("compass"), id("alternative"), id("third")), all.grid().keySet());
        assertEquals(Set.of(COMPASS.id()), all.gridItems());
        assertTrue(all.grid().get(id("third")).enforceWhenDisabled());
        assertEquals(UnlockKey.permission(id("navigation")), all.bindings().get(id("third")).unlock());
        roundTrip(ResearchDefinitionCodecs.UNLOCK, all.grid().get(id("third")));
        assertEquals(OUTPUTS.keySet(), compile(prepare(resources), blueprints(), OUTPUTS).grid().keySet());
    }

    @Test
    void gridSelectorsRejectTierAndCollisionAndReserveMissingOptionalRecipes() throws IOException {
        var resources = files();
        resources.put("research_unlocks/navigation", """
                {"format":1,"provider":"minecraft:crafting","output":"minecraft:compass",
                 "recipes":["example:compass","example:missing"],"optional":true}
                """);
        var missing = compile(prepare(resources), blueprints(), OUTPUTS);
        assertEquals(Set.of(id("compass"),id("missing")), missing.grid().keySet());
        assertFalse(missing.bindings().containsKey(id("compass")));
        assertThrows(IllegalArgumentException.class, () -> new ResearchUnlockDefinition(
                COMPASS, List.of(id("compass")), false, false, false, 2));
        resources.put("research_unlocks/duplicate", """
                {"format":1,"provider":"minecraft:crafting","output":"minecraft:compass"}
                """);
        assertThrows(IllegalArgumentException.class, () -> compile(prepare(resources), blueprints(), OUTPUTS));
    }

    private static <T> void roundTrip(Codec<T> codec, T definition) {
        var encoded = codec.encodeStart(JsonOps.INSTANCE, definition).result().orElseThrow();
        assertEquals(definition, codec.parse(JsonOps.INSTANCE, encoded).result().orElseThrow());
    }

    @Test
    void projectAndSpecificGrantHaveDifferentDependenciesAndStableOrdering() throws IOException {
        var resources = files();
        var snapshot = prepare(resources);
        snapshot.definitions().projects().values().forEach(n -> roundTrip(ResearchDefinitionCodecs.PROJECT, n));
        snapshot.definitions().unlocks().values().forEach(u -> roundTrip(ResearchDefinitionCodecs.UNLOCK, u));
        var publication = compile(snapshot, blueprints(), OUTPUTS);
        var graph = publication.active().orElseThrow();
        var project = graph.nodes().get(node("fundamentals"));
        assertEquals(List.of("a", "b", "c").stream().map(name -> UnlockKey.blueprint(id(name))).toList(), project.grants());
        assertEquals(30, project.cost().points());
        assertEquals(2, project.cost().ingredients().get(0).count());
        assertEquals(List.of(ResourceLocation.tryParse("minecraft:paper")), project.cost().ingredients().get(0).items());
        assertEquals(List.of(1, 1, 1), project.definition().orElseThrow().grants().stream()
                .map(ResearchNodeDefinition.Grant::weight).toList());
        assertTrue(project.available());
        assertFalse(graph.nodes().containsKey(node("b")));
        assertTrue(graph.nodes().get(node("workshop")).mandatory());
        assertTrue(graph.nodes().get(node("workshop")).grants().isEmpty());
        assertEquals(node("fundamentals"), graph.owners().get(UnlockKey.blueprint(id("b"))));
        assertEquals(List.of(node("member")), graph.dependents().get(new NodeRequirement(NodeRequirement.Type.BLUEPRINT, id("b"))));
        assertEquals(List.of(node("advanced")), graph.dependents().get(new NodeRequirement(NodeRequirement.Type.NODE, id("fundamentals"))));
        assertEquals(List.of(node("advanced")), graph.dependents().get(new NodeRequirement(NodeRequirement.Type.GATE, id("workshop"))));
        assertEquals(8, graph.nodes().get(node("member")).cost().points());
        assertTrue(graph.nodes().get(node("classic")).classic().isPresent());
        assertEquals(UnlockKey.blueprint(id("a")), publication.bindings().get(id("alias")).unlock());
        assertFalse(publication.bindings().get(id("alias")).canonical());
        assertTrue(publication.bindings().get(id("recipe/a")).canonical());
        assertNotEquals(UnlockKey.blueprint(id("a")), UnlockKey.permission(id("a")));
        assertThrows(UnsupportedOperationException.class, () -> graph.owners().clear());
        assertThrows(UnsupportedOperationException.class, () -> project.grants().clear());

        var reverse = new TreeMap<String, String>(Comparator.reverseOrder());
        reverse.putAll(resources);
        var shuffled = new TreeMap<ResourceLocation, BlueprintData>(Comparator.reverseOrder());
        shuffled.putAll(blueprints());
        var second = compile(prepare(reverse), shuffled, OUTPUTS);
        var other = second.active().orElseThrow();
        assertEquals(graph.nodes(), other.nodes());
        assertEquals(List.copyOf(graph.nodes().keySet()), List.copyOf(other.nodes().keySet()));
        assertEquals(graph.owners(), other.owners());
        assertEquals(graph.dependents(), other.dependents());
        assertEquals(publication.bindings(), second.bindings());
    }

    @Test
    void learningOneMemberKeepsTheProjectAndTheIndividualRequirementDistinct() throws IOException {
        var graph = compile(prepare(files()), blueprints(), OUTPUTS).active().orElseThrow();
        var knowledge = new PlayerRecipeData();
        assertTrue(knowledge.applyBlueprintLearning(
                BlueprintLearningMutation.Request.commit("example:b", "example:recipe/b")).committed());
        var specific = graph.purchaseRequirements(node("member")).get(0).get(0);
        var whole = graph.purchaseRequirements(node("advanced")).get(0).get(0);
        assertEquals(UnlockKey.blueprint(id("b")), specific.unlock());
        assertTrue(knowledge.getLearnedBlueprints().contains(specific.unlock().id().toString()));
        assertFalse(whole.isUnlock());
        var project = graph.dependency(whole).orElseThrow();
        assertSame(project, graph.dependency(specific).orElseThrow());
        assertEquals(List.of(UnlockKey.blueprint(id("a")), UnlockKey.blueprint(id("c"))),
                project.grants().stream().filter(g -> !knowledge.getLearnedBlueprints().contains(g.id().toString())).toList());
        assertEquals(30, project.cost().points()); // The shared definition stays independent of player knowledge.
    }

    @Test
    void invalidResourcesFailDuringPreparation() throws IOException {
        var resources = files();
        var path = "research_projects/fundamentals";
        var source = resources.get(path);
        for (var invalid : List.of(source.replace("example:a", "a"), source.replace("example:b", "example:a"),
                source.replace("example:a", "example:" + "x".repeat(260)), source.replace("Fundamentals", "a".repeat(129)),
                source.replace("\"format\": 1", "\"format\": 2"), source.replace("\"count\": 2", "\"count\": 1.1"),
                source.replace("\"format\": 1", "\"format\": 1, \"format\": 1"),
                source.replace("\"rank\": 0", "\"rank\": 0, \"other\": 0"))) {
            assertNotEquals(source, invalid);
            resources.put(path, invalid);
            assertThrows(RuntimeException.class, () -> prepare(resources), invalid);
        }
    }

    @Test
    void missingGrantsOwnersAndMixedCyclesCannotPublish() throws IOException {
        var resources = files();
        var missing = blueprints();
        missing.remove(id("b"));
        var error = assertThrows(IllegalArgumentException.class, () -> compile(prepare(resources), missing, OUTPUTS));
        assertTrue(error.getMessage().contains("example:b"), error::getMessage);
        var path = "research_projects/member";
        var source = resources.get(path);
        for (var invalid : List.of(source.replace("example:e", "example:a"), source.replace("example:b", "example:e"),
                source.replace("weapons", "ammo"), source.replace("example:b", "example:absent"))) {
            resources.put(path, invalid);
            assertThrows(IllegalArgumentException.class, () -> compile(prepare(resources), blueprints(), OUTPUTS), invalid);
        }
        resources.put(path, source.replace("example:b", "example:d"));
        var first = "research_projects/fundamentals";
        resources.put(first, resources.get(first).replace("\"requirements\": []",
                "\"requirements\": [[{\"type\":\"blueprint\",\"id\":\"example:e\"}]]"));
        assertTrue(assertThrows(IllegalArgumentException.class, () -> compile(prepare(resources), blueprints(), OUTPUTS))
                .getMessage().contains("cycle"));
    }

    @Test
    void mandatoryGatesAndGroupedRequirementsAreStrict() throws IOException {
        var resources = files();
        var path = "research_projects/workshop";
        resources.put(path, resources.get(path).replace("\"mandatory\": true", "\"mandatory\": true, \"enabled\": false"));
        assertTrue(assertThrows(IllegalArgumentException.class, () -> compile(prepare(resources), blueprints(), OUTPUTS))
                .getMessage().contains("Unreachable"));
        var json = JsonParser.parseString(files().get("research_projects/member")).getAsJsonObject();
        var groups = json.getAsJsonArray("requirements");
        groups.add(groups.get(0).deepCopy());
        assertTrue(ResearchDefinitionCodecs.PROJECT.parse(JsonOps.INSTANCE, json).error().isPresent());
        json.add("grants", new com.google.gson.JsonArray());
        groups.remove(1);
        assertTrue(ResearchDefinitionCodecs.PROJECT.parse(JsonOps.INSTANCE, json).error().isPresent());
    }

    @Test
    void optionalMissingProviderDisablesAllItsRoutesAndPreservesNodeIdentity() throws IOException {
        var resources = files();
        var partial = Map.of(id("compass"), COMPASS);
        assertThrows(IllegalArgumentException.class, () -> compile(prepare(resources), blueprints(), partial));
        var path = "research_unlocks/navigation";
        resources.put(path, resources.get(path).replace("\"format\": 1", "\"format\": 1, \"optional\": true"));
        var publication = compile(prepare(resources), blueprints(), partial);
        var key = UnlockKey.permission(id("navigation"));
        assertTrue(publication.unavailable().get(key).contains("example:alternative"));
        assertFalse(publication.bindings().containsKey(id("compass")));
        var node = publication.active().orElseThrow().nodes().get(node("navigation"));
        assertFalse(node.available());
        assertEquals(List.of(key), node.grants());
    }

    private static boolean rebuild(BlueprintProgressionPolicyManager manager, long revision,
            BlueprintResearchSnapshot snapshot, Map<ResourceLocation, RecipeBinding.Output> outputs) {
        var catalog = blueprints();
        return manager.rebuild(snapshot, revision, catalog, revision,
                AutomaticWeaponPlacementCandidateManager.INSTANCE.publication(),
                new AutomaticWeaponEvidenceManager.Publication(AutomaticWeaponEvidenceSnapshot.emptyForCatalog(revision),
                        revision, AutomaticWeaponEvidenceManager.PublicationState.READY),
                BlueprintProgressionPolicyResolverTest.associationPublication(catalog, revision),
                new BlueprintConfig().researchFeatureSnapshot(), () -> inputs(outputs));
    }

    @Test
    void recoverySuspendsOnlyUnsafePermissionsAndKeepsOtherNodesUsable() throws IOException {
        var snapshot = prepare(files());
        var catalog = blueprints();
        var original = compile(snapshot, catalog, OUTPUTS);
        var tiers = BlueprintProgressionPolicyResolver.resolve(snapshot, catalog, 1, 1,
                Map.of(), new BlueprintConfig().researchFeatureSnapshot());
        var automatic = AutomaticWeaponPlacementCandidateManager.INSTANCE.publication();
        var output = new RecipeBinding.Output(COMPASS.provider(), id("different"));
        for (var changed : List.of(Map.of(id("compass"), output, id("alternative"), COMPASS),
                Map.of(id("alternative"), COMPASS))) {
            var inputs = inputs(changed);
            var recovery = new ResearchCatalogInputs(inputs.config(), inputs.aliases(), changed,
                    inputs.blocked(), inputs.exempt(), true);
            assertThrows(IllegalArgumentException.class, () -> ResearchCatalogCompiler.compile(
                    2, snapshot, catalog, tiers, automatic, inputs, Optional.of(original)));
            assertThrows(IllegalArgumentException.class, () -> ResearchCatalogCompiler.compile(
                    2, snapshot, catalog, tiers, automatic, recovery, Optional.empty()));
            var restored = ResearchCatalogCompiler.compile(2, snapshot, catalog, tiers, automatic, recovery,
                    Optional.of(original));
            assertEquals(Set.of(UnlockKey.permission(id("navigation"))), restored.unavailable().keySet());
            assertFalse(restored.bindings().containsKey(id("alternative")));
            assertFalse(restored.bindings().containsKey(id("compass")));
            assertEquals(original.bindings().get(id("alias")), restored.bindings().get(id("alias")));
            assertFalse(restored.active().orElseThrow().nodes().get(node("navigation")).available());
            assertTrue(restored.active().orElseThrow().nodes().get(node("fundamentals")).available());
            var corrected = ResearchCatalogCompiler.compile(3, snapshot, catalog, tiers, automatic, inputs(OUTPUTS),
                    Optional.of(restored));
            assertEquals(original.bindings(), corrected.bindings());
            assertTrue(corrected.unavailable().isEmpty());
        }
    }

    @Test
    void changedOutputRetainsPreviousSnapshotAndRejectsStalePermissionsUntilCorrected() throws IOException {
        var manager = new BlueprintProgressionPolicyManager();
        var resources = files();
        var original = prepare(resources);
        assertTrue(rebuild(manager, 1, original, OUTPUTS), () -> manager.lastFailure().toString());
        var first = manager.publication();
        var graph = manager.catalogFor(first).orElseThrow();
        assertEquals(first.revision(), graph.revision());
        var changed = new RecipeBinding.Output(COMPASS.provider(), id("different"));
        var outputs = Map.of(id("compass"), changed, id("alternative"), COMPASS);
        assertFalse(rebuild(manager, 2, original, outputs));
        assertSame(first, manager.publication());
        assertTrue(manager.catalogFor(first).isEmpty());
        assertTrue(graph.verifiedBinding(id("compass"), changed).isEmpty());
        assertTrue(manager.lastFailure().orElseThrow().contains("example:compass"));

        var path = "research_unlocks/navigation";
        resources.put(path, resources.get(path).replace("minecraft:compass", "example:different"));
        assertFalse(rebuild(manager, 3, prepare(resources), Map.of(id("compass"), changed, id("alternative"), changed)));
        assertTrue(manager.lastFailure().orElseThrow().contains("Changed output"));
        assertTrue(rebuild(manager, 4, original, OUTPUTS));
        var next = manager.catalogFor(manager.publication()).orElseThrow();
        assertEquals(first.revision() + 1, next.revision());
        assertTrue(manager.catalogFor(first).isEmpty());
        assertEquals(UnlockKey.permission(id("navigation")), next.verifiedBinding(id("compass"), COMPASS).orElseThrow().unlock());
        assertEquals(next.bindings(), graph.bindings());
        manager.clear();
        assertTrue(manager.catalogFor(manager.publication()).isEmpty());
    }

    @Test
    void disabledResearchSuspendsValidGatesAndSkippingOrdinaryLinksKeepsMandatoryGates() throws IOException {
        var snapshot = prepare(files());
        var catalog = blueprints();
        var tiers = BlueprintProgressionPolicyResolver.resolve(snapshot, catalog, 1, 1,
                Map.of(), new BlueprintConfig().researchFeatureSnapshot());
        for (boolean enabled : List.of(true, false)) {
            var config = new BlueprintProgressionConfigSnapshot(true, true, true, JournalVisibility.SILHOUETTE,
                    enabled, DuplicateBlueprintPolicy.MANUAL_RECYCLING, false, 100, false, PROFILE)
                    .withEarlierResearch(false);
            var inputs = new ResearchCatalogInputs(config, Map.of(), OUTPUTS, ignored -> false, ignored -> false);
            var graph = ResearchCatalogCompiler.compile(1, snapshot, catalog, tiers,
                    AutomaticWeaponPlacementCandidateManager.INSTANCE.publication(), inputs, Optional.empty())
                    .active().orElseThrow();
            assertEquals(enabled, graph.nodes().get(node("workshop")).available());
            assertEquals(enabled, graph.nodes().get(node("advanced")).available());
            var advanced = graph.nodes().get(node("advanced"));
            assertEquals(JournalVisibility.FULL, advanced.visibility());
            assertFalse(advanced.visibleTo(ignored -> false));
            assertTrue(advanced.visibleTo(ignored -> true));
            assertTrue(graph.nodes().get(node("workshop")).visibleTo(ignored -> false));
            assertTrue(graph.nodes().get(node("navigation")).visibleTo(ignored -> false));
            assertEquals(2, graph.nodes().get(node("advanced")).requirements().size());
            assertEquals(List.of(List.of(new NodeRequirement(NodeRequirement.Type.GATE, id("workshop")))),
                    graph.purchaseRequirements(node("advanced")));
            assertTrue(graph.purchaseRequirements(node("member")).isEmpty());
        }
    }

    @Test
    void optionalRoutesPropagateThroughRequiredGroupsButKeepWorkingAlternatives() throws IOException {
        var resources = files();
        var unlock = "research_unlocks/navigation";
        resources.put(unlock, resources.get(unlock).replace("\"format\": 1", "\"format\": 1, \"optional\": true"));
        var path = "research_projects/member";
        var source = resources.get(path).replace("\"blueprint\",\n        \"id\": \"example:b\"",
                "\"permission\",\n        \"id\": \"example:navigation\"");
        assertNotEquals(resources.get(path), source);
        resources.put(path, source);
        var graph = compile(prepare(resources), blueprints(), Map.of()).active().orElseThrow();
        assertFalse(graph.nodes().get(node("member")).available());
        var json = JsonParser.parseString(source).getAsJsonObject();
        json.getAsJsonArray("requirements").get(0).getAsJsonArray()
                .add(JsonParser.parseString("{\"type\":\"blueprint\",\"id\":\"example:b\"}"));
        resources.put(path, json.toString());
        var alternate = compile(prepare(resources), blueprints(), Map.of()).active().orElseThrow();
        assertTrue(alternate.nodes().get(node("member")).available());
        assertFalse(alternate.nodes().get(node("navigation")).available());
    }

    @Test
    void duplicateNodeIdsOversizedGrantsAndRecipeAliasCollisionsAreRejected() throws IOException {
        var resources = files();
        var source = resources.get("research_projects/fundamentals");
        resources.put("research_projects/second", source);
        assertThrows(IllegalArgumentException.class, () -> prepare(resources));
        resources.remove("research_projects/second");
        var json = JsonParser.parseString(source).getAsJsonObject();
        var grants = json.getAsJsonArray("grants");
        for (int i = grants.size(); i <= ResearchNodeDefinition.MAX_GRANTS; i++) {
            var grant = grants.get(0).deepCopy().getAsJsonObject();
            grant.addProperty("id", "example:additional_" + i);
            grants.add(grant);
        }
        assertTrue(ResearchDefinitionCodecs.PROJECT.parse(JsonOps.INSTANCE, json).error().isPresent());
        var unlock = "research_unlocks/navigation";
        resources.put(unlock, resources.get(unlock).replace("example:compass", "example:alias"));
        var error = assertThrows(IllegalArgumentException.class,
                () -> compile(prepare(resources), blueprints(), Map.of(id("alias"), COMPASS, id("alternative"), COMPASS)));
        assertTrue(error.getMessage().contains("Conflicting recipe example:alias"), error::getMessage);
    }

    @Test
    void onlyCommittedPermissionMeaningsSurviveRemovalAndLateReloadFailures() throws IOException {
        var manager = new BlueprintProgressionPolicyManager();
        var resources = files();
        var classic = prepare(Map.of("research_profiles/classic", resources.get("research_profiles/classic")));
        assertTrue(rebuild(manager, 1, classic, Map.of()));
        var first = manager.publication();
        var rollback = manager.captureRollback();
        assertTrue(rebuild(manager, 2, prepare(resources), OUTPUTS));
        var provisional = manager.publication();
        rollback.run();
        assertSame(first, manager.publication());
        assertTrue(manager.catalogFor(first).isEmpty());
        assertTrue(manager.catalogFor(provisional).isEmpty());
        assertTrue(rebuild(manager, 3, classic, Map.of()));
        assertTrue(manager.publication().revision() > provisional.revision());

        var path = "research_unlocks/navigation";
        var changed = new RecipeBinding.Output(COMPASS.provider(), id("changed"));
        var corrected = files();
        corrected.put(path, corrected.get(path).replace("minecraft:compass", "example:changed"));
        assertTrue(rebuild(manager, 4, prepare(corrected), Map.of(id("compass"), changed, id("alternative"), changed)));
        assertTrue(rebuild(manager, 5, classic, Map.of()));
        assertFalse(rebuild(manager, 6, prepare(resources), OUTPUTS));
        assertTrue(manager.lastFailure().orElseThrow().contains("Changed output"));
    }

    @Test
    void undiscoveredCapIsAppliedPerProjectMemberWithoutOpeningClassicEntries() throws IOException {
        var research = prepare(files());
        var catalog = blueprints();
        var project = compile(research,catalog,OUTPUTS).active().orElseThrow().nodes().get(node("fundamentals"));
        for (var cap : List.of(JournalVisibility.NAME,JournalVisibility.HIDDEN)) {
            var settings = new BlueprintProgressionConfigSnapshot(true,true,true,cap,true,
                    DuplicateBlueprintPolicy.MANUAL_RECYCLING,false,100,false,PROFILE);
            var player = new PlayerRecipeData();
            player.discoverBlueprint("example:classic");
            for (int count = 0; count <= 3; count++) {
                if (count > 0) player.discoverBlueprint("example:" + "abc".charAt(count - 1));
                var journal = com.gamergaming.taczweaponblueprints.journal.BlueprintJournalBuilder.build(
                        catalog,research,settings,player,ignored -> false);
                var disclosed = journal.entries().stream().filter(entry -> entry.visibility().revealsExactPolicy())
                        .flatMap(entry -> entry.blueprintId().stream()).toList();
                assertEquals(count,disclosed.size());
                assertEquals(count == 3,project.visibleTo(disclosed::contains));
                var policies = DetachedResearchEvaluation.resolve(research,catalog,settings,PROFILE,player,
                        ignored -> false,ignored -> false,null).structuralResolver();
                for (var key : catalog.keySet())
                    assertEquals(disclosed.contains(key),policies.apply(key).visibility().revealsExactPolicy(),key.toString());
                assertEquals(cap,policies.apply(id("classic")).visibility());
            }
        }
    }
}
