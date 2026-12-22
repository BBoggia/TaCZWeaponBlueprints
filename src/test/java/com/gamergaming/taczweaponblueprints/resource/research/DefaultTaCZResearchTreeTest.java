package com.gamergaming.taczweaponblueprints.resource.research;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import com.gamergaming.taczweaponblueprints.client.ResearchTechTreeLayout;
import com.gamergaming.taczweaponblueprints.client.ResearchTechTreeLayoutCatalog;
import com.gamergaming.taczweaponblueprints.client.ResearchTechTreeLayoutEngine;
import com.gamergaming.taczweaponblueprints.client.ResearchTechTreeLayoutPolicy;
import com.gamergaming.taczweaponblueprints.client.ResearchTechTreeProjectionBuilder;
import com.gamergaming.taczweaponblueprints.client.ResearchTechTreeProjectionCatalog;
import com.gamergaming.taczweaponblueprints.compat.fzzy_config.BlueprintConfig;
import com.gamergaming.taczweaponblueprints.research.catalog.GroupedProfile;
import com.gamergaming.taczweaponblueprints.research.catalog.ResearchDefinitions;
import com.gamergaming.taczweaponblueprints.research.catalog.ResearchNodeDefinition;
import com.gamergaming.taczweaponblueprints.research.catalog.ResearchCatalogCompiler;
import com.gamergaming.taczweaponblueprints.research.catalog.ResearchCatalogInputs;
import com.gamergaming.taczweaponblueprints.research.catalog.UnlockKey;
import com.gamergaming.taczweaponblueprints.item.BlueprintData;
import com.gamergaming.taczweaponblueprints.item.BlueprintKind;
import com.gamergaming.taczweaponblueprints.capabilities.PlayerRecipeData;
import com.gamergaming.taczweaponblueprints.progression.BlueprintProgressionConfigSnapshot;
import com.gamergaming.taczweaponblueprints.progression.ResearchDomainSettings;
import com.gamergaming.taczweaponblueprints.progression.ResearchDomainMode;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchDomainAvailability;
import com.gamergaming.taczweaponblueprints.progression.BlueprintLearningService;
import com.gamergaming.taczweaponblueprints.progression.BlueprintUnlockOrigin;
import com.gamergaming.taczweaponblueprints.progression.DuplicateBlueprintPolicy;
import com.gamergaming.taczweaponblueprints.progression.workbench.ResearchWorkbenchTier;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeContract;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeContract.AutomaticPlacementMode;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeContract.Domain;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeContract.PlacementOrigin;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeContract.Tier;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreePresentation;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeTopologyAudit;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeEconomyAudit;
import com.gamergaming.taczweaponblueprints.resource.award.ResearchPointAwardEconomyProjection;
import com.gamergaming.taczweaponblueprints.resource.award.ResearchPointAwardTrigger;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTreeBuilder;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTreeGraph;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTreePublication;
import com.gamergaming.taczweaponblueprints.research.tree.automatic.AutomaticWeaponPlacementPolicy.ReviewHandling;
import com.gamergaming.taczweaponblueprints.research.tree.automatic.AutomaticWeaponPlacementPolicy.PrerequisiteStrategy;
import com.gamergaming.taczweaponblueprints.research.tree.automatic.AutomaticWeaponPlacementPlan;
import com.gamergaming.taczweaponblueprints.research.tree.automatic.AutomaticWeaponPrerequisitePlan;
import com.gamergaming.taczweaponblueprints.research.tree.automatic.AutomaticWeaponPrerequisitePlanner;
import com.gamergaming.taczweaponblueprints.research.tree.automatic.AutomaticWeaponScoringModel;
import com.gamergaming.taczweaponblueprints.research.tree.automatic.WeaponCapabilityPackage;
import com.gamergaming.taczweaponblueprints.research.tree.automatic.WeaponCapabilityScore;
import com.gamergaming.taczweaponblueprints.research.tree.automatic.WeaponMechanicalReferenceCatalog;
import com.gamergaming.taczweaponblueprints.research.tree.automatic.WeaponMechanicalScore;
import com.gamergaming.taczweaponblueprints.research.tree.automatic.WeaponMechanicalScorer;
import com.gamergaming.taczweaponblueprints.research.tree.automatic.WeaponStatEvidence;
import com.gamergaming.taczweaponblueprints.research.tree.automatic.tacz.AutomaticWeaponCandidatePositioner;
import com.gamergaming.taczweaponblueprints.research.tree.automatic.tacz.AutomaticWeaponEvidenceSnapshot;
import com.gamergaming.taczweaponblueprints.research.tree.automatic.tacz.AutomaticWeaponPlacementCandidateClassifier;
import com.gamergaming.taczweaponblueprints.research.tree.automatic.tacz.AutomaticWeaponPlacementCandidateSnapshot;
import com.gamergaming.taczweaponblueprints.resource.research.BlueprintResearchTarget.MatchSpecificity;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import net.minecraft.resources.ResourceLocation;

class DefaultTaCZResearchTreeTest {
    private static final ResourceLocation PROFILE_ID = id("taczweaponblueprints:duplicate_recovery");
    private static final ResourceLocation TECH_TREE_ID = id("taczweaponblueprints:default");
    private static final ResourceLocation PREFERRED_ROOT_BLUEPRINT = id("tacz:glock_17");
    private static final ResourceLocation AUTOMATIC_ROOT_BLUEPRINT = id("tacz:m9a4");
    private static final Set<Integer> DEFAULT_POINT_TIERS = Set.of(2, 4, 6, 8, 10, 12);
    private static final Map<Tier, Integer> DEFAULT_POINTS_BY_TECH_TIER = Map.of(
            Tier.STARTER, 2,
            Tier.BASIC, 4,
            Tier.ESTABLISHED, 6,
            Tier.ADVANCED, 8,
            Tier.ELITE, 10,
            Tier.APEX, 12);
    private static final Set<ResourceLocation> OFFICIAL_GUNS = ids(
            "aa12", "ai_awp", "ak47", "aug", "b93r", "cz75", "db_long", "db_short", "deagle",
            "deagle_golden", "fn_evolys", "fn_fal", "g36k", "glock_17", "hk416d", "hk_g3",
            "hk_mk23", "hk_mp5a5", "kar98", "lonetrail", "m1014", "m107", "m16a1", "m16a4",
            "m1911", "m249", "m320", "m4a1", "m700", "m870", "m95", "m9a4", "minigun",
            "mk14", "p320", "p90", "qbz_191", "qbz_95", "rhino357", "rpg7", "rpk", "scar_h",
            "scar_l", "sks_tactical", "spas_12", "spr15hb", "springfield1873", "taurus500",
            "timeless50", "type_81", "ump45", "uzi", "vector45");

    @Test
    void packagedRulesCoverEveryPinnedTaCZ118RecipeExactlyOnce() throws Exception {
        BlueprintResearchSnapshot snapshot = packagedSnapshot();
        Set<ResourceLocation> guns = pinnedRecipeIds("fixtures/tacz-1.1.8-gun-recipes.txt");
        Set<ResourceLocation> attachments = pinnedRecipeIds(
                "fixtures/tacz-1.1.8-attachment-recipes.txt");
        Set<ResourceLocation> ammo = pinnedRecipeIds("fixtures/tacz-1.1.8-ammo-recipes.txt");
        Set<ResourceLocation> expected = new LinkedHashSet<>();
        expected.addAll(guns);
        expected.addAll(attachments);
        expected.addAll(ammo);
        Set<ResourceLocation> targets = new LinkedHashSet<>();
        for (BlueprintResearchRule rule : snapshot.rules().values()) {
            assertEquals(PROFILE_ID, rule.profile());
            if (!rule.target().exactOnly()) {
                continue;
            }
            var ingredients = rule.researchCost().orElseThrow().ingredients();
            assertTrue(ingredients.size() >= 2);
            assertTrue(ingredients.stream().flatMap(i -> i.items().stream())
                    .anyMatch(item -> item.equals(id("minecraft:iron_ingot"))
                            || item.equals(id("minecraft:copper_ingot"))));
            if (rule.priority() == 1) {
                assertEquals(JournalVisibility.PREVIEW, rule.visibility().orElseThrow());
                assertTrue(rule.target().blueprints().stream().noneMatch(expected::contains));
                continue;
            }
            assertTrue(rule.priority() == 99 || rule.priority() == 100);
            assertEquals(JournalVisibility.FULL, rule.visibility().orElseThrow());
            assertTrue(rule.treeEnabled().orElse(false));
            for (ResourceLocation target : rule.target().blueprints()) {
                assertTrue(expected.contains(target), () -> "unknown pinned target " + target);
                assertTrue(targets.add(target), () -> "duplicate default-tree target " + target);
            }
            rule.prerequisites().orElse(List.of()).forEach(prerequisite ->
                    assertTrue(expected.contains(prerequisite),
                            () -> "unknown default-tree prerequisite " + prerequisite));
        }
        assertEquals(expected, targets);
        assertEquals(OFFICIAL_GUNS, pinnedTaCZ118RecipeGuns());
        assertEquals(172, targets.size());
        var all = snapshot.rules().values().stream().filter(r -> r.target().exactOnly())
                .flatMap(r -> r.target().blueprints().stream()).toList();
        assertEquals(206, all.size());
        assertEquals(all.size(), Set.copyOf(all).size());

        BlueprintResearchRule gunFallback = snapshot.rules().get(
                id("taczweaponblueprints:fallback_guns"));
        assertEquals(JournalVisibility.PREVIEW, gunFallback.visibility().orElseThrow());
        assertTrue(gunFallback.treeEnabled().orElse(false));
        assertEquals(List.of(BlueprintKind.GUN),
                gunFallback.target().selector().orElseThrow().blueprintKinds());
        assertEquals(
                List.of(BlueprintKind.ATTACHMENT),
                snapshot.rules().get(id("taczweaponblueprints:fallback_attachments"))
                        .target().selector().orElseThrow().blueprintKinds());
        assertEquals(
                List.of(BlueprintKind.AMMO),
                snapshot.rules().get(id("taczweaponblueprints:fallback_ammo"))
                        .target().selector().orElseThrow().blueprintKinds());
    }

    @Test
    void classicMaterialsReflectEquipmentAndBenchTier() throws Exception {
        var snapshot = packagedSnapshot();
        Map<ResourceLocation, Map<ResourceLocation, Integer>> materials = new LinkedHashMap<>();
        for (var rule : snapshot.rules().values()) {
            if (!rule.target().exactOnly()) continue;
            var counts = new LinkedHashMap<ResourceLocation, Integer>();
            for (var ingredient : rule.researchCost().orElseThrow().ingredients()) {
                for (var item : ingredient.items()) counts.put(item, ingredient.count());
            }
            for (var blueprint : rule.target().blueprints()) materials.put(blueprint, counts);
        }
        var iron = id("minecraft:iron_ingot");
        assertEquals(1, materials.get(id("tacz:uzi")).get(iron));
        assertEquals(3, materials.get(id("tacz:ak47")).get(iron));
        assertEquals(6, materials.get(id("tacz:minigun")).get(iron));
        assertTrue(materials.get(id("tacz:minigun")).containsKey(id("minecraft:diamond")));
        assertTrue(materials.get(id("tacz:grip_rk6")).containsKey(id("minecraft:leather")));
        assertTrue(materials.get(id("tacz:scope_standard_8x")).containsKey(id("minecraft:glass")));
        assertEquals(Map.of(id("minecraft:copper_ingot"), 1, id("minecraft:gunpowder"), 1),
                materials.get(id("tacz:9mm")));
    }

    @Test
    void packagedTreeIsOneConnectedProgressionWithIncreasingCosts() throws Exception {
        BlueprintResearchSnapshot snapshot = packagedSnapshot();
        Map<ResourceLocation, BlueprintData> catalog = catalog(OFFICIAL_GUNS);
        AutomaticBaseline automatic = automaticBaseline(snapshot, catalog);
        ResearchTreePublication publication = ResearchTreeBuilder.buildPublication(
                catalog,
                snapshot,
                config(),
                new PlayerRecipeData(),
                ignored -> false,
                automatic.candidates(),
                automatic.prerequisites());
        ResearchTechTreeTopologyAudit.DomainAudit audit = ResearchTechTreeTopologyAudit.audit(
                        publication.graph(), publication.techTree())
                .domain(Domain.WEAPONS)
                .orElseThrow();

        assertEquals(OFFICIAL_GUNS.size(), audit.nodeCount());
        assertEquals(
                Set.of(AUTOMATIC_ROOT_BLUEPRINT),
                audit.rootIds(),
                automatic.prerequisites().omittedCandidates().toString());
        assertEquals(1, audit.componentCount());
        assertEquals(OFFICIAL_GUNS.size(), audit.reachableNodeCount());
        assertEquals(0, audit.unplacedPrerequisiteCount());

        Set<ResourceLocation> reachable = new LinkedHashSet<>();
        reachable.add(AUTOMATIC_ROOT_BLUEPRINT);
        boolean changed;
        do {
            changed = false;
            for (ResourceLocation target : OFFICIAL_GUNS) {
                if (!reachable.contains(target)
                        && reachable.containsAll(publication.graph().prerequisitesOf(target))) {
                    changed |= reachable.add(target);
                }
            }
        } while (changed);
        assertEquals(OFFICIAL_GUNS, reachable);

        for (ResourceLocation target : OFFICIAL_GUNS) {
            ResearchTreeGraph.Node targetNode = publication.graph().node(target).orElseThrow();
            for (ResourceLocation prerequisite : publication.graph().prerequisitesOf(target)) {
                ResearchTreeGraph.Node prerequisiteNode = publication.graph().node(prerequisite).orElseThrow();
                assertTrue(
                        targetNode.pointCost() >= prerequisiteNode.pointCost(),
                        () -> target + " must not cost less than prerequisite " + prerequisite);
            }
        }
    }

    @Test
    void packagedGroupsCoverEveryOfficialWeaponOnceInStableSidebarOrder() throws Exception {
        BlueprintResearchSnapshot snapshot = packagedSnapshot();
        assertEquals(7, snapshot.groups().size());
        assertEquals(
                List.of(10, 20, 30, 40, 50, 60, 70),
                snapshot.groupsForProfile(PROFILE_ID).stream()
                        .map(binding -> binding.definition().order())
                        .toList());

        Set<ResourceLocation> grouped = new LinkedHashSet<>();
        for (BlueprintResearchSnapshot.GroupBinding binding : snapshot.groupsForProfile(PROFILE_ID)) {
            ResearchTreeGroupDefinition group = binding.definition();
            for (ResourceLocation member : group.members()) {
                assertTrue(grouped.add(member), () -> "duplicate default group member " + member);
                assertEquals(
                        binding.groupId(),
                        snapshot.placementFor(PROFILE_ID, member).orElseThrow().groupId());
            }
            assertTrue(group.members().contains(group.icon()));
        }
        assertEquals(OFFICIAL_GUNS, grouped);

        BlueprintResearchDiagnostics.GroupAudit audit = BlueprintResearchDiagnostics.auditGroups(
                snapshot,
                catalog(OFFICIAL_GUNS),
                PROFILE_ID);
        assertEquals(7, audit.authoredGroupCount());
        assertEquals(OFFICIAL_GUNS.size(), audit.groupedCatalogCount());
        assertTrue(audit.fallbackBlueprintIds().isEmpty());
        assertTrue(audit.missingMemberIds().isEmpty());
        assertFalse(audit.hasProblems());
    }

    @Test
    void packagedGroupsRemainClassificationHintsWhileAutomaticScoresOwnProgression() throws Exception {
        BlueprintResearchSnapshot snapshot = packagedSnapshot();
        Map<ResourceLocation, BlueprintData> catalog = catalog(OFFICIAL_GUNS);
        AutomaticBaseline automatic = automaticBaseline(snapshot, catalog);
        Set<Integer> observedPointTiers = new LinkedHashSet<>();
        Set<ResourceLocation> authored = automatic.candidates().authoredBlueprintIds().stream()
                .map(DefaultTaCZResearchTreeTest::id)
                .collect(java.util.stream.Collectors.toSet());
        assertTrue(authored.isEmpty());

        for (BlueprintResearchSnapshot.GroupBinding binding : snapshot.groupsForProfile(PROFILE_ID)) {
            ResearchTreeGroupDefinition group = binding.definition();
            ResourceLocation firstMember = group.ranks().stream()
                    .filter(rank -> !rank.isEmpty())
                    .findFirst()
                    .orElseThrow()
                    .get(0);
            assertEquals(firstMember, group.icon());

            for (ResourceLocation member : group.members()) {
                ResearchTreeGroupPlacement placement = snapshot.placementFor(PROFILE_ID, member).orElseThrow();
                BlueprintResearchPolicyDefinition definition = BlueprintResearchPolicyResolver.definitionFor(
                        snapshot,
                        catalog,
                        PROFILE_ID,
                        member);
                observedPointTiers.add(definition.researchCost().points());
                assertTrue(DEFAULT_POINT_TIERS.contains(definition.researchCost().points()));
                var effective = ResearchTechTreePlacementResolver.resolveWithAutomatic(
                        snapshot,
                        TECH_TREE_ID,
                        member,
                        catalog.get(member),
                        automatic.candidates());
                assertTrue(effective.base().placement().isEmpty());
                assertEquals(PlacementOrigin.AUTOMATIC,
                        effective.effectiveOrigin().orElseThrow());
                var proposal = automatic.candidates().eligibleProposal(member).orElseThrow();
                assertEquals(
                        DEFAULT_POINTS_BY_TECH_TIER.get(proposal.position().tier()),
                        definition.researchCost().points(),
                        () -> "cost tier disagrees with capability score for " + member);
            }
        }

        assertEquals(Set.of(4, 6, 8, 10), observedPointTiers);
    }

    @Test
    void packagedPistolsReceiveBoundedAutomaticRoutesInsteadOfLegacyChains() throws Exception {
        BlueprintResearchSnapshot snapshot = packagedSnapshot();
        Map<ResourceLocation, BlueprintData> catalog = catalog(OFFICIAL_GUNS);
        AutomaticBaseline automatic = automaticBaseline(snapshot, catalog);
        ResearchTreePublication publication = ResearchTreeBuilder.buildPublication(
                catalog,
                snapshot,
                config(),
                new PlayerRecipeData(),
                ignored -> false,
                automatic.candidates(),
                automatic.prerequisites());

        ResearchTreeGroupDefinition pistols = snapshot.groupsForProfile(PROFILE_ID).stream()
                .filter(binding -> binding.groupId().equals(id("taczweaponblueprints:pistols")))
                .findFirst()
                .orElseThrow()
                .definition();
        assertEquals(13, pistols.members().size());
        for (ResourceLocation pistol : pistols.members()) {
            List<ResourceLocation> prerequisites = publication.graph().prerequisitesOf(pistol);
            if (pistol.equals(AUTOMATIC_ROOT_BLUEPRINT)) {
                assertTrue(prerequisites.isEmpty());
            } else {
                assertFalse(prerequisites.isEmpty(),
                        () -> "automatic pistol is disconnected: " + pistol);
                assertTrue(prerequisites.size() <= 2,
                        () -> "automatic pistol has too many prerequisite alternatives: " + pistol);
                assertTrue(automatic.prerequisites().requirementsFor(pistol).allOf().size() <= 2);
            }
        }
    }

    @Test
    void addonGunsUseAutomaticPlacementWhileRemainingExportable() throws Exception {
        BlueprintResearchSnapshot snapshot = packagedSnapshot();
        Map<ResourceLocation, BlueprintData> catalog = new LinkedHashMap<>(catalog(OFFICIAL_GUNS));
        ResourceLocation addon = id("example_pack:laser_rifle");
        catalog.put(addon, data(addon));

        AutomaticBaseline automatic = automaticBaseline(snapshot, catalog);
        assertTrue(automatic.candidates().eligibleProposal(addon).isPresent());
        assertFalse(automatic.prerequisites().requirementsFor(addon).allOf().isEmpty());
        ResearchTreePublication publication = ResearchTreeBuilder.buildPublication(
                catalog,
                snapshot,
                config(),
                new PlayerRecipeData(),
                ignored -> false,
                automatic.candidates(),
                automatic.prerequisites());
        ResearchTechTreeTopologyAudit.DomainAudit audit = ResearchTechTreeTopologyAudit.audit(
                        publication.graph(), publication.techTree())
                .domain(Domain.WEAPONS)
                .orElseThrow();
        assertEquals(OFFICIAL_GUNS.size() + 1, audit.nodeCount());
        assertEquals(Set.of(AUTOMATIC_ROOT_BLUEPRINT), audit.rootIds());
        assertEquals(1, audit.componentCount());
        assertEquals(audit.nodeCount(), audit.reachableNodeCount());

        BlueprintResearchPolicyDefinition definition = BlueprintResearchPolicyResolver.definitionFor(
                snapshot, catalog, PROFILE_ID, addon);
        assertEquals(id("taczweaponblueprints:fallback_guns"), definition.ruleId().orElseThrow());
        assertEquals(JournalVisibility.PREVIEW, definition.visibility());
        assertTrue(definition.treeEnabled());
        assertTrue(definition.prerequisites().isEmpty());

        String exported = BlueprintResearchCatalogExporter.export(snapshot, catalog, PROFILE_ID);
        assertTrue(exported.contains("\"blueprint\": \"example_pack:laser_rifle\""));
        assertTrue(exported.contains("\"catalog_size\": 54"));
        var exportRoot = com.google.gson.JsonParser.parseString(exported).getAsJsonObject();
        assertEquals(BlueprintResearchCatalogExporter.CURRENT_FORMAT,
                exportRoot.get("format").getAsInt());
        var presentation = exportRoot.getAsJsonObject("tech_tree_presentation");
        assertEquals("dynamic", presentation.get("band_mode").getAsString());
        assertEquals(3, presentation.get("ranks_per_band").getAsInt());
    }

    @Test
    void groupedKeepsClassicOwnershipAndDegradesOnlyTheAffectedBranch() throws Exception {
        var research = packagedSnapshot(true);
        var catalog = completePinnedCatalog();
        // The 1.1.8 fixture predates the final two rifle projects.
        assertEquals(14, GroupedProfile.supported(research.definitions(), catalog,
                ignored -> false, ignored -> false, false).size());
        for (var gun : ids("ak74m", "ak12", "mk18", "urgi")) catalog.put(gun, data(gun));
        var manager = com.gamergaming.taczweaponblueprints.research.tree.automatic.tacz
                .AutomaticWeaponPlacementCandidateManager.INSTANCE;
        try {
            assertTrue(manager.rebuild(research, 1, catalog, 1, packagedCapabilityEvidence(1)));
            var automatic = manager.publication();
            var tiers = BlueprintProgressionPolicyResolver.resolve(research, catalog, 1, 1,
                    automatic.snapshotsByTree(), new BlueprintConfig().researchFeatureSnapshot());
            var inputs = new ResearchCatalogInputs(config(), Map.of(), Map.of(), ignored -> false, ignored -> false);
            var publication = ResearchCatalogCompiler.compile(1, research, catalog, tiers, automatic, inputs,
                    java.util.Optional.empty());
            var classic = publication.active().orElseThrow();
            var grouped = publication.profiles().get(GroupedProfile.ID);
            assertFalse(research.hasProjects(PROFILE_ID));
            assertTrue(research.hasProjects(GroupedProfile.ID));
            assertEquals(classic.owners().keySet(), grouped.owners().keySet());
            assertEquals(16, grouped.nodes().values().stream().filter(n -> n.definition().isPresent()).count());
            var partial = new LinkedHashMap<>(catalog);
            partial.remove(ResourceLocation.tryParse("tacz:m9a4"));
            var supported = GroupedProfile.supported(research.definitions(), partial, inputs.blocked(), inputs.exempt(), false);
            assertEquals(supported, GroupedProfile.supported(research.definitions(), catalog,
                    "tacz:m9a4"::equals, inputs.exempt(), false));
            assertEquals(supported, GroupedProfile.supported(research.definitions(), catalog,
                    inputs.blocked(), id("tacz:m9a4")::equals, false));
            assertEquals(13, supported.size());
            assertTrue(supported.containsKey(ResourceLocation.tryParse("taczweaponblueprints:grouped/long_range")));
            assertFalse(supported.containsKey(ResourceLocation.tryParse("taczweaponblueprints:grouped/heavy_handguns")));
        } finally {
            manager.clear();
        }
    }

    @Test
    void compiledClassicCatalogPreservesTheShippedTreeAndIndependentSelectorTargets() throws Exception {
        var research = packagedSnapshot();
        var catalog = completePinnedCatalog();
        var manager = com.gamergaming.taczweaponblueprints.research.tree.automatic.tacz
                .AutomaticWeaponPlacementCandidateManager.INSTANCE;
        try {
            assertTrue(manager.rebuild(research, 1, catalog, 1, packagedCapabilityEvidence(1)));
            var automatic = manager.publication();
            var tiers = BlueprintProgressionPolicyResolver.resolve(research, catalog, 1, 1,
                    automatic.snapshotsByTree(), new BlueprintConfig().researchFeatureSnapshot());
            for (boolean earlier : List.of(true, false)) {
                var settings = config().withEarlierResearch(earlier);
                var inputs = new ResearchCatalogInputs(settings, Map.of(), Map.of(), ignored -> false, ignored -> false);
                var publication = ResearchCatalogCompiler.compile(1, research, catalog, tiers, automatic, inputs,
                        java.util.Optional.empty());
                var profile = publication.active().orElseThrow();
                assertEquals(catalog.size(), profile.nodes().size());
                assertEquals(catalog.size(), profile.owners().size());
                assertEquals(research.authoredBranches(TECH_TREE_ID), profile.branches());
                var original = ResearchTreeBuilder.buildPublication(catalog, research, settings, new PlayerRecipeData(),
                        ignored -> false, automatic.snapshotsByTree().get(TECH_TREE_ID),
                        automatic.prerequisitePlansByProfile().get(PROFILE_ID)).graph();
                var visible = profile.nodes().values().stream().filter(n -> n.classic().orElseThrow().treeEnabled()
                        && n.visibility().appearsInTree()).toList();
                assertEquals(original.nodes().size(), visible.size());
                var publicIds = new LinkedHashMap<ResourceLocation, ResourceLocation>();
                for (int i = 0; i < visible.size(); i++) {
                    var before = original.nodes().get(i);
                    var node = visible.get(i);
                    var id = node.identity().id();
                    var classic = node.classic().orElseThrow();
                    assertEquals(before.visibility(), node.visibility(), id.toString());
                    if (node.visibility().revealsIdentity()) assertEquals(before.blueprintId(), id);
                    publicIds.put(id, before.blueprintId());
                    assertEquals(List.of(UnlockKey.blueprint(id)), node.grants());
                    assertEquals(node.identity(), profile.owners().get(UnlockKey.blueprint(id)));
                    assertTrue(publication.bindings().get(catalog.get(id).getRecipeId()).canonical());
                    if (node.visibility().revealsResearchSummary() && classic.researchEnabled()) {
                        assertEquals(before.pointCost(), node.cost().points(), id.toString());
                        assertEquals(before.ingredientTypeCount(), node.cost().ingredients().size());
                    }
                }
                var edges = new LinkedHashSet<ResearchTreeGraph.Edge>();
                for (var node : visible) {
                    if (!node.classic().orElseThrow().researchEnabled()) continue;
                    for (var group : profile.purchaseRequirements(node.identity())) for (var ref : group) {
                        if (publicIds.containsKey(ref.id())) {
                            edges.add(new ResearchTreeGraph.Edge(publicIds.get(ref.id()), publicIds.get(node.identity().id())));
                        }
                    }
                }
                assertEquals(Set.copyOf(original.edges()), edges);
            }
        } finally {
            manager.clear();
        }
    }

    @Test
    void automaticWorkbenchTiersFollowTreeDepthWithAScoreFloor() throws Exception {
        BlueprintResearchSnapshot snapshot = packagedSnapshot();
        Map<ResourceLocation, BlueprintData> catalog = catalog(OFFICIAL_GUNS);
        AutomaticBaseline automatic = automaticBaseline(snapshot, catalog);

        BlueprintProgressionPolicySnapshot progression =
                BlueprintProgressionPolicyResolver.resolve(
                        snapshot,
                        catalog,
                        1L,
                        1L,
                        Map.of(TECH_TREE_ID, automatic.candidates()),
                        new BlueprintConfig().researchFeatureSnapshot());

        var diagnostics = progression.diagnosticsByProfile().get(PROFILE_ID);
        assertEquals(OFFICIAL_GUNS.size(), diagnostics.includedCount());
        assertEquals(0, diagnostics.omittedCount());
        assertTrue(diagnostics.researchTierCounts().get(ResearchWorkbenchTier.TIER_1) > 0);
        assertTrue(diagnostics.researchTierCounts().get(ResearchWorkbenchTier.TIER_2) > 0);
        assertTrue(diagnostics.researchTierCounts().get(ResearchWorkbenchTier.TIER_3) > 0);

        // Depth sets a rank's tier and a strong score can only raise it, review-flagged or not.
        var byScore = TieAwareWorkbenchTierAllocator.allocate(
                automatic.candidates().eligibleProposals().entrySet().stream().collect(
                        java.util.stream.Collectors.toMap(Map.Entry::getKey, entry -> entry.getValue().mechanicalScore())),
                AutomaticWorkbenchTierPercentiles.DEFAULT);
        Map<Integer, Integer> lowestByRank = new java.util.TreeMap<>();
        Map<ResourceLocation, Integer> levels = new LinkedHashMap<>();
        automatic.candidates().eligibleProposals().forEach((id, proposal) -> {
            ResolvedBlueprintProgressionPolicy policy = progression.policy(
                    PROFILE_ID, ResourceLocation.parse(id)).orElseThrow();
            // The M249 is pinned to Tier 2 by a bundled rule; every other weapon is tiered automatically.
            boolean pinned = id.equals("tacz:m249");
            assertEquals(
                    pinned ? ResolvedBlueprintProgressionPolicy.TierSource.EXACT_RULE
                            : ResolvedBlueprintProgressionPolicy.TierSource.AUTOMATIC_PERCENTILE,
                    policy.tierSource());
            assertTrue(policy.automaticPercentileBasisPoints().isPresent());
            assertEquals(proposal.reviewRequired(), policy.reviewRequired());
            int level = policy.researchWorkbenchTier().level();
            if (pinned) {
                assertEquals(2, level);
            }
            assertTrue(level >= byScore.get(id).tier().level(), id + " must not open below its score tier");
            lowestByRank.merge(proposal.progressionCoordinate().rank(), level, Math::min);
            levels.put(ResourceLocation.parse(id), level);
        });
        int previous = 0;
        for (int level : lowestByRank.values()) {
            assertTrue(level >= previous, "a deeper rank must never start at a lower workstation tier");
            previous = level;
        }
        // In the bundled tree no weapon sits behind a prerequisite that needs a higher bench than it does.
        automatic.prerequisites().requirementGroups().forEach((id, requirements) -> {
            for (var group : requirements.allOf()) {
                int easiest = group.anyOf().stream().filter(levels::containsKey).mapToInt(levels::get).min()
                        .orElse(0);
                assertTrue(easiest <= levels.get(id), id + " needs a lower bench than every way to reach it");
            }
        });
    }

    @Test
    void missingPreferredEntryPointRebasesTheTreeOntoTheNextAvailablePistol() throws Exception {
        BlueprintResearchSnapshot snapshot = packagedSnapshot();
        Map<ResourceLocation, BlueprintData> catalog = new LinkedHashMap<>(catalog(OFFICIAL_GUNS));
        catalog.remove(PREFERRED_ROOT_BLUEPRINT);
        ResourceLocation fallback = id("tacz:m9a4");

        BlueprintResearchPolicyResolver.EntryPointResolution resolution =
                BlueprintResearchPolicyResolver.entryPointResolution(snapshot, catalog, PROFILE_ID);
        assertTrue(resolution.usesFallback());
        assertEquals(PREFERRED_ROOT_BLUEPRINT, resolution.preferred().orElseThrow());
        assertEquals(fallback, resolution.resolved().orElseThrow());
        assertTrue(BlueprintResearchPolicyResolver.definitionFor(
                snapshot, catalog, PROFILE_ID, fallback).prerequisites().isEmpty());
        BlueprintResearchPolicy fallbackPolicy = BlueprintResearchPolicyResolver.resolve(
                snapshot,
                catalog,
                PROFILE_ID,
                fallback,
                new PlayerRecipeData(),
                ignored -> false);
        assertFalse(fallbackPolicy.automaticPrerequisitesAllowed(),
                "the resolved fallback must retain direct-entry ownership");

        AutomaticBaseline automatic = automaticBaseline(snapshot, catalog);
        ResearchTreePublication publication = ResearchTreeBuilder.buildPublication(
                catalog,
                snapshot,
                config(),
                new PlayerRecipeData(),
                ignored -> false,
                automatic.candidates(),
                automatic.prerequisites());
        ResearchTechTreeTopologyAudit.DomainAudit audit = ResearchTechTreeTopologyAudit.audit(
                        publication.graph(), publication.techTree())
                .domain(Domain.WEAPONS)
                .orElseThrow();
        assertEquals(Set.of(fallback), audit.rootIds());
        assertEquals(1, audit.componentCount());
        assertEquals(audit.nodeCount(), audit.reachableNodeCount());
        assertEquals(0, audit.unplacedPrerequisiteCount());
    }

    @Test
    void blockedPreferredEntryPointAlsoUsesTheNextSelectablePistol() throws Exception {
        BlueprintResearchSnapshot snapshot = packagedSnapshot();
        Map<ResourceLocation, BlueprintData> catalog = catalog(OFFICIAL_GUNS);
        ResourceLocation fallback = id("tacz:m9a4");

        assertEquals(
                fallback,
                BlueprintResearchPolicyResolver.entryPointResolution(
                        snapshot,
                        catalog,
                        PROFILE_ID,
                        PREFERRED_ROOT_BLUEPRINT.toString()::equals)
                        .resolved()
                        .orElseThrow());

        BlueprintResearchPolicy fallbackPolicy = BlueprintResearchPolicyResolver.resolve(
                snapshot,
                catalog,
                PROFILE_ID,
                fallback,
                new PlayerRecipeData(),
                PREFERRED_ROOT_BLUEPRINT.toString()::equals);
        assertTrue(fallbackPolicy.prerequisites().isEmpty());
        assertFalse(fallbackPolicy.automaticPrerequisitesAllowed(),
                "a live blocked fallback must suppress the static automatic overlay");

        AutomaticBaseline automatic = automaticBaseline(snapshot, catalog);
        ResearchTreePublication publication = ResearchTreeBuilder.buildPublication(
                catalog,
                snapshot,
                config(),
                new PlayerRecipeData(),
                PREFERRED_ROOT_BLUEPRINT.toString()::equals,
                automatic.candidates(),
                automatic.prerequisites());
        ResearchTechTreeTopologyAudit.DomainAudit audit = ResearchTechTreeTopologyAudit.audit(
                        publication.graph(), publication.techTree())
                .domain(Domain.WEAPONS)
                .orElseThrow();
        assertEquals(Set.of(fallback), audit.rootIds());
        assertEquals(1, audit.componentCount());
        assertEquals(audit.nodeCount(), audit.reachableNodeCount());
        assertTrue(publication.graph().edges().stream().noneMatch(edge ->
                edge.prerequisiteId().equals(PREFERRED_ROOT_BLUEPRINT)
                        || edge.dependentId().equals(PREFERRED_ROOT_BLUEPRINT)));
    }

    @Test
    void disabledTechDomainEntriesRemainDormantWhenPreferredContentIsMissing() throws Exception {
        BlueprintResearchSnapshot snapshot = weaponsOnlySnapshot();
        Map<ResourceLocation, BlueprintData> catalog = completePinnedCatalog();
        ResourceLocation attachmentRoot = id("tacz:grip_rk6");
        ResourceLocation attachmentFallback = id("tacz:sight_acro_pistol");
        ResourceLocation ammoRoot = id("tacz:9mm");
        ResourceLocation ammoFallback = id("tacz:22wmr");
        catalog.remove(attachmentRoot);
        catalog.remove(ammoRoot);

        List<BlueprintResearchPolicyResolver.EntryPointResolution> resolutions =
                BlueprintResearchPolicyResolver.entryPointResolutions(
                        snapshot, catalog, PROFILE_ID);
        assertEquals(3, resolutions.size());
        assertEquals(PREFERRED_ROOT_BLUEPRINT, resolutions.get(0).resolved().orElseThrow());
        assertEquals(attachmentRoot, resolutions.get(1).preferred().orElseThrow());
        assertTrue(resolutions.get(1).unavailable());
        assertEquals(ammoRoot, resolutions.get(2).preferred().orElseThrow());
        assertTrue(resolutions.get(2).unavailable());
        assertFalse(BlueprintResearchPolicyResolver.definitionFor(
                snapshot, catalog, PROFILE_ID, attachmentFallback).treeEnabled());
        assertFalse(BlueprintResearchPolicyResolver.definitionFor(
                snapshot, catalog, PROFILE_ID, ammoFallback).researchEnabled());

        AutomaticBaseline automatic = automaticBaseline(snapshot, catalog);
        ResearchTreePublication publication = ResearchTreeBuilder.buildPublication(
                catalog,
                snapshot,
                config(),
                new PlayerRecipeData(),
                ignored -> false,
                automatic.candidates(),
                automatic.prerequisites());
        ResearchTechTreeTopologyAudit.Audit topology = ResearchTechTreeTopologyAudit.audit(
                publication.graph(), publication.techTree());
        assertTrue(topology.allDomainsUnified());
        assertEquals(Set.of(AUTOMATIC_ROOT_BLUEPRINT),
                topology.domain(Domain.WEAPONS).orElseThrow().rootIds());
        assertEquals(1, topology.domain(Domain.WEAPONS).orElseThrow().componentCount());
        assertTrue(topology.domain(Domain.ATTACHMENTS).isEmpty());
        assertTrue(topology.domain(Domain.AMMO).isEmpty());
    }

    @Test
    void disabledTechDomainEntriesRemainUnavailableWhenPreferredContentIsBlocked() throws Exception {
        BlueprintResearchSnapshot snapshot = weaponsOnlySnapshot();
        Map<ResourceLocation, BlueprintData> catalog = completePinnedCatalog();
        Set<String> blocked = Set.of("tacz:grip_rk6", "tacz:9mm");

        List<BlueprintResearchPolicyResolver.EntryPointResolution> resolutions =
                BlueprintResearchPolicyResolver.entryPointResolutions(
                        snapshot, catalog, PROFILE_ID, blocked::contains);
        assertTrue(resolutions.get(1).unavailable());
        assertTrue(resolutions.get(2).unavailable());

        BlueprintResearchPolicy attachmentFallback = BlueprintResearchPolicyResolver.resolve(
                snapshot,
                catalog,
                PROFILE_ID,
                id("tacz:sight_acro_pistol"),
                new PlayerRecipeData(),
                blocked::contains);
        assertFalse(attachmentFallback.treeEnabled());
        assertFalse(attachmentFallback.researchEnabled());
        BlueprintResearchPolicy ammoDependent = BlueprintResearchPolicyResolver.resolve(
                snapshot,
                catalog,
                PROFILE_ID,
                id("tacz:45acp"),
                new PlayerRecipeData(),
                blocked::contains);
        assertFalse(ammoDependent.treeEnabled());
        assertFalse(ammoDependent.researchEnabled());
    }

    @Test
    void addonAmmoAndAttachmentsKeepAuthoredFallbacksWhenDisabled() throws Exception {
        BlueprintResearchSnapshot snapshot = weaponsOnlySnapshot();
        ResourceLocation ammo = id("example_pack:test_ammo");
        ResourceLocation attachment = id("example_pack:test_scope");
        Map<ResourceLocation, BlueprintData> catalog = new LinkedHashMap<>(catalog(OFFICIAL_GUNS));
        catalog.put(ammo, data(ammo, BlueprintKind.AMMO, "ammo"));
        catalog.put(attachment, data(attachment, BlueprintKind.ATTACHMENT, "scope"));

        for (ResourceLocation id : List.of(ammo, attachment)) {
            BlueprintResearchPolicyDefinition definition = BlueprintResearchPolicyResolver.definitionFor(
                    snapshot, catalog, PROFILE_ID, id);
            assertTrue(definition.journalEnabled());
            assertFalse(definition.treeEnabled());
            assertFalse(definition.researchEnabled());
            assertEquals(JournalVisibility.PREVIEW, definition.visibility());
            assertTrue(definition.prerequisites().isEmpty());
            assertEquals(4, definition.researchCost().points());
            assertEquals(2, definition.researchCost().ingredients().size());
        }
        assertEquals(
                id("taczweaponblueprints:fallback_ammo"),
                BlueprintResearchPolicyResolver.definitionFor(
                        snapshot, catalog, PROFILE_ID, ammo).ruleId().orElseThrow());
        assertEquals(
                id("taczweaponblueprints:fallback_attachments"),
                BlueprintResearchPolicyResolver.definitionFor(
                        snapshot, catalog, PROFILE_ID, attachment).ruleId().orElseThrow());
        assertEquals(
                id("taczweaponblueprints:ammo/general"),
                ResearchTechTreePlacementResolver.resolve(
                                snapshot, TECH_TREE_ID, ammo, catalog.get(ammo))
                        .placement()
                        .orElseThrow()
                        .lane());
        assertEquals(
                id("taczweaponblueprints:attachments/general"),
                ResearchTechTreePlacementResolver.resolve(
                                snapshot, TECH_TREE_ID, attachment, catalog.get(attachment))
                        .placement()
                        .orElseThrow()
                        .lane());
        assertEquals(OFFICIAL_GUNS.size(),
                BlueprintResearchDiagnostics.audit(
                        snapshot, catalog, PROFILE_ID).treeVisibleBlueprintCount());

        AutomaticBaseline automatic = automaticBaseline(snapshot, catalog);
        ResearchTreePublication publication = ResearchTreeBuilder.buildPublication(
                catalog,
                snapshot,
                config(),
                new PlayerRecipeData(),
                ignored -> false,
                automatic.candidates(),
                automatic.prerequisites());
        assertEquals(OFFICIAL_GUNS.size(), publication.graph().nodes().size());
        assertEquals(OFFICIAL_GUNS.size(), publication.legacyGraph().nodes().size());
        assertTrue(publication.presentation().membership(ammo).isEmpty());
        assertTrue(publication.presentation().membership(attachment).isEmpty());
        assertEquals(
                List.of(Domain.WEAPONS),
                publication.techTree().domains().stream()
                        .map(ResearchTechTreePresentation.DomainView::domain)
                        .toList());
    }

    @Test
    void disabledAmmoResearchStillAllowsPhysicalBlueprintLearning() throws Exception {
        BlueprintResearchSnapshot snapshot = weaponsOnlySnapshot();
        ResourceLocation ammo = id("tacz:45acp");
        Map<ResourceLocation, BlueprintData> catalog = completePinnedCatalog();
        PlayerRecipeData playerData = new PlayerRecipeData();
        BlueprintResearchPolicy policy = BlueprintResearchPolicyResolver.resolve(
                snapshot,
                catalog,
                PROFILE_ID,
                ammo,
                playerData,
                ignored -> false);

        assertFalse(policy.treeEnabled());
        assertFalse(policy.researchEnabled());
        BlueprintLearningService.Result result = BlueprintLearningService.learn(
                new BlueprintLearningService.Request(
                        BlueprintUnlockOrigin.PHYSICAL_BLUEPRINT,
                        ammo,
                        true,
                        snapshot.profiles().get(PROFILE_ID).reverseEngineering()
                                .physicalBlueprintLearningMode(),
                        false),
                playerData,
                ignored -> new BlueprintLearningService.LearningTarget(
                        ammo, catalog.get(ammo).getRecipeId()),
                ignored -> policy);

        assertTrue(result.successful());
        assertTrue(result.prerequisitesBypassed());
        assertTrue(playerData.hasBlueprint(ammo.toString()));
    }

    @Test
    void pinnedAmmoAndAttachmentPoliciesAreResearchableByDefault() throws Exception {
        BlueprintResearchSnapshot snapshot = packagedSnapshot();
        Set<ResourceLocation> attachments = pinnedRecipeIds(
                "fixtures/tacz-1.1.8-attachment-recipes.txt");
        Set<ResourceLocation> ammo = pinnedRecipeIds("fixtures/tacz-1.1.8-ammo-recipes.txt");
        Map<ResourceLocation, BlueprintData> catalog = new LinkedHashMap<>();
        attachments.forEach(value -> catalog.put(
                value, data(value, BlueprintKind.ATTACHMENT, "attachment")));
        ammo.forEach(value -> catalog.put(value, data(value, BlueprintKind.AMMO, "ammo")));
        Map<Domain, Map<Tier, Long>> observed = new LinkedHashMap<>();
        Map<Domain, Set<ResourceLocation>> roots = new LinkedHashMap<>();

        for (Map.Entry<ResourceLocation, BlueprintData> entry : catalog.entrySet()) {
            ResourceLocation blueprintId = entry.getKey();
            BlueprintResearchPolicyDefinition definition =
                    BlueprintResearchPolicyResolver.definitionFor(
                            snapshot, catalog, PROFILE_ID, blueprintId);
            ResearchTechTreePlacementResolver.Placement placement =
                    ResearchTechTreePlacementResolver.resolve(
                                    snapshot, TECH_TREE_ID, blueprintId, entry.getValue())
                            .placement()
                            .orElseThrow();
            assertTrue(definition.treeEnabled());
            assertTrue(definition.researchEnabled());
            assertEquals(JournalVisibility.FULL, definition.visibility());
            assertFalse(definition.requiresDiscovery());
            if (definition.prerequisites().isEmpty()) {
                roots.computeIfAbsent(placement.domain(), ignored -> new LinkedHashSet<>())
                        .add(blueprintId);
            } else {
                assertEquals(1, definition.prerequisites().size());
                ResourceLocation prerequisiteId = definition.prerequisites().get(0);
                BlueprintData prerequisiteData = catalog.get(prerequisiteId);
                assertTrue(prerequisiteData != null,
                        () -> "missing authored prerequisite " + prerequisiteId);
                ResearchTechTreePlacementResolver.Placement prerequisitePlacement =
                        ResearchTechTreePlacementResolver.resolve(
                                        snapshot, TECH_TREE_ID, prerequisiteId, prerequisiteData)
                                .placement()
                                .orElseThrow();
                assertEquals(placement.domain(), prerequisitePlacement.domain());
                assertTrue(ResearchTechTreeContract.tierTransitionAllowed(
                        prerequisitePlacement.tier(), placement.tier()));
                if (prerequisitePlacement.tier() == placement.tier()) {
                    assertTrue(prerequisitePlacement.order() < placement.order());
                }
            }
            assertEquals(DEFAULT_POINTS_BY_TECH_TIER.get(placement.tier()),
                    definition.researchCost().points());
            assertEquals(MatchSpecificity.EXACT, definition.specificity());
            observed.computeIfAbsent(placement.domain(), ignored -> new LinkedHashMap<>())
                    .merge(placement.tier(), 1L, Long::sum);
        }

        assertEquals(
                Map.of(
                        Tier.STARTER, 13L,
                        Tier.BASIC, 17L,
                        Tier.ESTABLISHED, 17L,
                        Tier.ADVANCED, 17L,
                        Tier.ELITE, 19L,
                        Tier.APEX, 12L),
                observed.get(Domain.ATTACHMENTS));
        assertEquals(
                Map.of(
                        Tier.STARTER, 3L,
                        Tier.BASIC, 5L,
                        Tier.ESTABLISHED, 5L,
                        Tier.ADVANCED, 4L,
                        Tier.ELITE, 5L,
                        Tier.APEX, 2L),
                observed.get(Domain.AMMO));
        assertEquals(
                Map.of(
                        Domain.ATTACHMENTS, Set.of(id("tacz:grip_rk6")),
                        Domain.AMMO, Set.of(id("tacz:9mm"))),
                roots);
    }

    @Test
    void packagedDefaultPublishesOneConnectedWeaponProgression() throws Exception {
        BlueprintResearchSnapshot snapshot = packagedSnapshot();
        Map<ResourceLocation, BlueprintData> catalog = completePinnedCatalog();
        AutomaticBaseline automatic = automaticBaseline(snapshot, catalog);
        assertTrue(automatic.candidates().authoredBlueprintIds().isEmpty());
        assertEquals(53, automatic.candidates().eligibleProposals().size());
        assertTrue(automatic.candidates().excludedAutomaticCandidates().isEmpty());
        assertEquals(68, automatic.candidates().eligibleProposals()
                .get("tacz:rpk").mechanicalScore());
        assertEquals(Tier.ELITE, automatic.candidates().eligibleProposals()
                .get("tacz:rpk").position().tier());
        assertEquals(42, automatic.candidates().eligibleProposals()
                .get("tacz:m249").mechanicalScore());
        assertEquals(Tier.ESTABLISHED, automatic.candidates().eligibleProposals()
                .get("tacz:m249").position().tier());
        ResearchTreePublication publication = ResearchTreeBuilder.buildPublication(
                catalog,
                snapshot,
                config(),
                new PlayerRecipeData(),
                ignored -> false,
                automatic.candidates(),
                automatic.prerequisites());
        ResearchTechTreeTopologyAudit.Audit topology = ResearchTechTreeTopologyAudit.audit(
                publication.graph(), publication.techTree());
        assertTrue(topology.allDomainsUnified());
        ResearchTechTreeTopologyAudit.DomainAudit weapons =
                topology.domain(Domain.WEAPONS).orElseThrow();
        assertEquals(ResearchTechTreeContract.DEFAULT_WEAPON_COUNT, weapons.nodeCount());
        assertTrue(weapons.internalEdgeCount() >= weapons.nodeCount() - 1);
        assertEquals(Set.of(AUTOMATIC_ROOT_BLUEPRINT), weapons.rootIds());
        assertEquals(1, weapons.componentCount());
        assertEquals(weapons.nodeCount(), weapons.reachableNodeCount());
        assertEquals(0, weapons.boundaryPrerequisiteCount());
        assertEquals(0, weapons.unplacedPrerequisiteCount());
        assertEquals(1, weapons.rootIds().size());
        assertEquals(1, weapons.maximumPrerequisiteCount());
        assertTrue(weapons.maximumDependentCount() >= 2);
        assertTrue(weapons.maximumDepth() > 0);
        assertTrue(weapons.maximumRankPopulation() > 0);
        assertEquals(0, weapons.emptyRankCount(), () -> publication.techTree()
                .domain(Domain.WEAPONS).orElseThrow().lanes().stream()
                .flatMap(lane -> lane.members().stream())
                .collect(java.util.stream.Collectors.groupingBy(
                        ResearchTechTreePresentation.Member::rank,
                        java.util.TreeMap::new,
                        java.util.stream.Collectors.counting()))
                .toString());
        assertEquals(0, weapons.mergeCount());
        assertEquals(0, weapons.manualNodeCount());
        assertEquals(53, weapons.automaticNodeCount());
        assertFalse(topology.parentRetention().available());

        ResearchTechTreeEconomyAudit.DomainEconomy economy =
                ResearchTechTreeEconomyAudit.audit(
                                publication.graph(),
                                publication.techTree(),
                                new ResearchPointAwardEconomyProjection.Projection(
                                        12,
                                        3,
                                        218,
                                        Map.of(ResearchPointAwardTrigger.Type.INTEGRATION, 218)))
                        .domain(Domain.WEAPONS).orElseThrow();
        assertEquals(398, economy.fullTreeCost());
        assertEquals(1, economy.foundationCount());
        assertEquals(4, economy.foundationCost());
        assertTrue(economy.leafCount() > 0);
        assertTrue(economy.minimumLeafSinglePathCost() >= economy.foundationCost());
        assertTrue(economy.maximumLeafUnlockClosureCost()
                >= economy.maximumLeafSinglePathCost());
        assertEquals(weapons.mergeCount(), economy.andMergeCount());
        assertTrue(economy.minimumLeafSinglePathCost()
                <= economy.maximumLeafSinglePathCost());
        assertTrue(economy.maximumLeafSinglePathCost()
                <= economy.maximumLeafUnlockClosureCost());
        assertEquals(5_477, economy.finiteIncomeCoverageBasisPoints());
        assertEquals(ResearchTechTreeContract.DEFAULT_ATTACHMENT_COUNT,
                topology.domain(Domain.ATTACHMENTS).orElseThrow().nodeCount());
        assertEquals(ResearchTechTreeContract.DEFAULT_AMMO_COUNT,
                topology.domain(Domain.AMMO).orElseThrow().nodeCount());
    }

    @Test
    void serverCategorySettingsEnableBundledResearchWithoutChangingAuthoredData() throws Exception {
        var original = weaponsOnlySnapshot();
        var catalog = completePinnedCatalog();
        var enabled = original.withDomainSettings(new ResearchDomainSettings(
                ResearchDomainMode.ENABLED, ResearchDomainMode.ENABLED));
        for (var blueprint : List.of(id("tacz:45acp"), id("tacz:sight_acro_pistol"))) {
            var before = BlueprintResearchPolicyResolver.definitionFor(original, catalog, PROFILE_ID, blueprint);
            var after = BlueprintResearchPolicyResolver.definitionFor(enabled, catalog, PROFILE_ID, blueprint);
            assertFalse(before.treeEnabled());
            assertFalse(before.researchEnabled());
            assertTrue(after.treeEnabled());
            assertTrue(after.researchEnabled());
            assertEquals(before.researchCost(), after.researchCost());
            assertEquals(before.requirements(), after.requirements());
        }
        assertEquals(original.profiles(), enabled.profiles());
        assertEquals(original.rules(), enabled.rules());
        var restored = enabled.withDomainSettings(ResearchDomainSettings.PROFILE_DEFAULTS);
        assertFalse(BlueprintResearchPolicyResolver.definitionFor(
                restored, catalog, PROFILE_ID, id("tacz:45acp")).researchEnabled());

        var settings = new BlueprintConfig();
        settings.ammoResearch.accept(ResearchDomainMode.ENABLED);
        settings.attachmentResearch.accept(ResearchDomainMode.ENABLED);
        settings.onSyncServer();
        var config = settings.progressionSnapshot();
        var automatic = automaticBaseline(original, catalog);
        var tree = ResearchTreeBuilder.buildPublication(catalog, original, config,
                new PlayerRecipeData(), ignored -> false, automatic.candidates(), automatic.prerequisites());
        assertEquals(Set.of(Domain.WEAPONS, Domain.AMMO, Domain.ATTACHMENTS), tree.techTree().domains()
                .stream().map(ResearchTechTreePresentation.DomainView::domain).collect(java.util.stream.Collectors.toSet()));
        assertEquals(ResearchDomainAvailability.AVAILABLE, tree.availability(Domain.AMMO));
        settings.ammoResearch.accept(ResearchDomainMode.DISABLED);
        settings.onSyncServer();
        var disabled = ResearchTreeBuilder.buildPublication(catalog, original, settings.progressionSnapshot(),
                new PlayerRecipeData(), ignored -> false, automatic.candidates(), automatic.prerequisites());
        assertEquals(ResearchDomainAvailability.SERVER_DISABLED, disabled.availability(Domain.AMMO));
        assertTrue(disabled.techTree().domains().stream().noneMatch(d -> d.domain() == Domain.AMMO));
        assertEquals(ResearchDomainAvailability.AVAILABLE, disabled.availability(Domain.ATTACHMENTS));
    }

    @Test
    void packagedTechTreeDefinesDynamicBandsAndEnabledDomains() throws Exception {
        BlueprintResearchSnapshot snapshot = packagedSnapshot();
        BlueprintResearchProfile profile = snapshot.profiles().get(PROFILE_ID);
        assertEquals(BlueprintResearchProfile.ANALYZER_FORMAT, profile.format());
        assertEquals(
                com.gamergaming.taczweaponblueprints.progression.workbench.ResearchWorkbenchTier.TIER_2,
                profile.progression().fallbackTiers().researchTier());
        assertEquals(15, profile.progression().fragments().thresholds().get(
                com.gamergaming.taczweaponblueprints.progression.workbench.ResearchWorkbenchTier.TIER_3));
        assertEquals(BlueprintCraftingStrategy.Mode.AUTOMATIC_TIER,
                profile.crafting().automaticGuns().mode());
        assertEquals(BlueprintCraftingStrategy.Mode.DISABLED,
                profile.crafting().authoredOmittedGuns().mode());
        assertEquals(BlueprintCraftingStrategy.Mode.LINKED_WEAPON,
                profile.crafting().ammo().mode());
        assertEquals(BlueprintResearchProfile.DomainPolicy.ENABLED,
                profile.domainPolicy(Domain.WEAPONS));
        assertEquals(BlueprintResearchProfile.DomainPolicy.ENABLED,
                profile.domainPolicy(Domain.ATTACHMENTS));
        assertEquals(BlueprintResearchProfile.DomainPolicy.ENABLED,
                profile.domainPolicy(Domain.AMMO));
        assertEquals(TECH_TREE_ID, profile.techTree().orElseThrow());
        assertEquals(id("tacz:grip_rk6"),
                profile.techEntryPointCandidates().get(Domain.ATTACHMENTS).get(0));
        assertEquals(id("tacz:9mm"),
                profile.techEntryPointCandidates().get(Domain.AMMO).get(0));
        assertEquals(Set.of(TECH_TREE_ID), snapshot.techTrees().keySet());
        assertEquals(5, snapshot.techTreeEntryBundles().size());
        ResearchAutomaticPlacementProfile automatic = parseAutomaticPlacementProfile(Path.of(
                "src/main/resources/data/taczweaponblueprints/taczweaponblueprints/"
                        + "research_automatic_placement_profiles/default.json"));
        assertEquals(AutomaticPlacementMode.CONNECTED, automatic.mode());
        assertEquals(4, automatic.format());
        assertEquals(AutomaticWeaponScoringModel.CAPABILITY_V3,
                automatic.scoringModel());
        assertEquals(
                PrerequisiteStrategy.GROUPED_ROUTES_V1,
                automatic.prerequisiteStrategy());
        assertEquals(3, automatic.levelsPerTier());
        assertEquals(ReviewHandling.PLACE_CONNECTED, automatic.reviewHandling());
        assertTrue(automatic.placementPolicy().usesDynamicLayers());
        assertEquals(9, automatic.maxNodesPerRank());
        assertEquals(1, automatic.foundationCount());
        assertTrue(automatic.progressionBands().isEmpty());

        ResearchTechTreeDefinition tree = snapshot.techTrees().get(TECH_TREE_ID);
        assertEquals(2, tree.format());
        assertTrue(tree.usesAutomaticWeaponPlacement());
        assertEquals(ResearchTechTreeDefinition.WidthMode.DYNAMIC,
                tree.layout().widthMode());
        assertEquals(9, tree.layout().minNodesPerLayer());
        assertEquals(20, tree.layout().maxNodesPerLayer());
        assertEquals(ResearchTechTreeDefinition.BandMode.DYNAMIC,
                tree.bandPolicy().mode());
        assertEquals(3, tree.bandPolicy().ranksPerBand());
        assertTrue(tree.tiers().isEmpty());
        assertEquals(List.of(Domain.WEAPONS, Domain.ATTACHMENTS, Domain.AMMO), tree.domains().stream()
                .map(ResearchTechTreeDefinition.DomainDefinition::domain)
                .toList());
        for (ResearchTechTreeDefinition.DomainDefinition domain : tree.domains()) {
            assertEquals(Tier.BASIC, domain.fallbackTier());
            assertTrue(domain.lanes().stream().anyMatch(lane -> lane.id().equals(domain.fallbackLane())));
            assertTrue(domain.lanes().stream().map(ResearchTechTreeDefinition.LaneDefinition::order)
                    .distinct().count() == domain.lanes().size());
        }
    }

    @Test
    void packagedTechTreeCoversEveryPinnedTaCZ118RecipeExactlyOnce() throws Exception {
        BlueprintResearchSnapshot snapshot = packagedSnapshot();
        Set<ResourceLocation> guns = pinnedRecipeIds("fixtures/tacz-1.1.8-gun-recipes.txt");
        Set<ResourceLocation> attachments = pinnedRecipeIds("fixtures/tacz-1.1.8-attachment-recipes.txt");
        Set<ResourceLocation> ammo = pinnedRecipeIds("fixtures/tacz-1.1.8-ammo-recipes.txt");
        Map<ResourceLocation, Domain> expectedDomains = new LinkedHashMap<>();
        guns.forEach(value -> expectedDomains.put(value, Domain.WEAPONS));
        attachments.forEach(value -> expectedDomains.put(value, Domain.ATTACHMENTS));
        ammo.forEach(value -> expectedDomains.put(value, Domain.AMMO));
        assertEquals(172, expectedDomains.size());

        Set<ResourceLocation> exactTargets = new LinkedHashSet<>();
        int selectorFallbacks = 0;
        int exactWeaponFallbacks = 0;
        int authoredWeapons = 0;
        for (BlueprintResearchSnapshot.TechTreeEntryBinding binding
                : snapshot.techTreeEntriesFor(TECH_TREE_ID)) {
            ResearchTechTreeEntryBundle.Entry entry = binding.entry();
            if (!entry.target().exactOnly()) {
                selectorFallbacks++;
                assertEquals(0, binding.bundle().priority());
                assertEquals(ResearchTechTreeEntryBundle.LEGACY_FORMAT,
                        binding.bundle().format());
                assertTrue(entry.target().selector().isPresent());
                assertTrue(entry.fallback());
                assertTrue(entry.rating().isEmpty());
                continue;
            }
            assertEquals(1, entry.target().blueprints().size());
            ResourceLocation target = entry.target().blueprints().get(0);
            assertTrue(exactTargets.add(target), () -> "duplicate exact Tech Tree placement " + target);
            assertEquals(expectedDomains.get(target), entry.domain(),
                    () -> "wrong Tech Tree domain for " + target);
            if (entry.domain() == Domain.WEAPONS) {
                assertEquals(ResearchTechTreeEntryBundle.RANKED_FORMAT,
                        binding.bundle().format());
                assertTrue(entry.rank().isPresent(),
                        () -> "missing explicit weapon rank for " + target);
                if (entry.fallback()) {
                    exactWeaponFallbacks++;
                    assertEquals(0, binding.bundle().priority());
                    assertTrue(entry.rating().isEmpty(),
                            () -> "fallback weapon must not retain an authored rating: " + target);
                } else {
                    authoredWeapons++;
                    assertEquals(100, binding.bundle().priority());
                    assertTrue(entry.rating().isPresent(),
                            () -> "authored weapon is missing its review evidence: " + target);
                }
            } else {
                assertFalse(entry.fallback());
                assertEquals(100, binding.bundle().priority());
                assertEquals(ResearchTechTreeEntryBundle.LEGACY_FORMAT,
                        binding.bundle().format());
                assertTrue(entry.rank().isEmpty(),
                        () -> "dormant legacy placement unexpectedly has a rank for " + target);
                assertTrue(entry.rating().isEmpty(), () -> "non-weapon rating for " + target);
            }
        }
        assertEquals(expectedDomains.keySet(), exactTargets);
        assertEquals(3, selectorFallbacks);
        assertEquals(49, exactWeaponFallbacks);
        assertEquals(4, authoredWeapons);
    }

    @Test
    void packagedTaCZ118ProgressionHasAStableSemanticFingerprint() throws Exception {
        BlueprintResearchSnapshot snapshot = packagedSnapshot();
        Map<ResourceLocation, BlueprintData> catalog = completePinnedCatalog();
        StringBuilder manifest = new StringBuilder();
        catalog.keySet().stream().sorted().forEach(blueprintId -> {
            ResearchTechTreePlacementResolver.Placement placement =
                    ResearchTechTreePlacementResolver.resolve(
                                    snapshot,
                                    TECH_TREE_ID,
                                    blueprintId,
                                    catalog.get(blueprintId))
                            .placement()
                            .orElseThrow();
            BlueprintResearchPolicyDefinition policy =
                    BlueprintResearchPolicyResolver.definitionFor(
                            snapshot, catalog, PROFILE_ID, blueprintId);
            manifest.append(blueprintId)
                    .append('|').append(placement.domain())
                    .append('|').append(placement.lane())
                    .append('|').append(placement.tier())
                    .append('|').append(placement.level())
                    .append('|').append(placement.order())
                    .append('|').append(policy.researchCost().points())
                    .append('|').append(policy.prerequisites().stream()
                            .map(ResourceLocation::toString)
                            .collect(java.util.stream.Collectors.joining(",")))
                    .append('\n');
        });
        String fingerprint = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(
                        manifest.toString().getBytes(StandardCharsets.UTF_8)));
        assertEquals(
                "bb42ed60ba45d1307117f196eca2fb80dc4bef6ac504a52d6c5f2a39bf35bae9",
                fingerprint);
    }

    @Test
    void packagedAutomaticWeaponTopologyHasAStableFingerprint() throws Exception {
        BlueprintResearchSnapshot snapshot = packagedSnapshot();
        ResearchTreePublication publication = packagedPublication(snapshot);
        Map<ResourceLocation, Integer> ranks = publication.techTree().domain(Domain.WEAPONS)
                .orElseThrow()
                .lanes().stream()
                .flatMap(lane -> lane.members().stream())
                .collect(java.util.stream.Collectors.toMap(
                        ResearchTechTreePresentation.Member::nodeId,
                        ResearchTechTreePresentation.Member::rank));
        StringBuilder manifest = new StringBuilder();
        OFFICIAL_GUNS.stream().sorted().forEach(blueprintId -> {
            manifest.append(blueprintId)
                    .append('|').append(ranks.get(blueprintId))
                    .append('|').append(publication.graph().prerequisitesOf(blueprintId).stream()
                            .map(ResourceLocation::toString)
                            .sorted()
                            .collect(java.util.stream.Collectors.joining(",")))
                    .append('\n');
        });
        String fingerprint = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(
                        manifest.toString().getBytes(StandardCharsets.UTF_8)));
        assertEquals(
                ResearchTechTreeContract.DEFAULT_WEAPON_TOPOLOGY_FINGERPRINT,
                fingerprint);
    }

    @Test
    void packagedTechTreePublishesAllThreeDomains()
            throws Exception {
        BlueprintResearchSnapshot snapshot = packagedSnapshot();
        ResearchTreePublication publication = packagedPublication(snapshot);

        assertEquals(ResearchTechTreeContract.DEFAULT_CONTENT_TOTAL, publication.graph().nodes().size());
        assertEquals(OFFICIAL_GUNS.size(), publication.legacyGraph().nodes().size());
        assertEquals(OFFICIAL_GUNS.size(), publication.presentation().groups().stream()
                .flatMap(group -> group.members().stream())
                .count());
        assertTrue(publication.techTree().available());
        assertEquals(TECH_TREE_ID, publication.techTree().treeId().orElseThrow());
        assertEquals(ResearchTechTreeContract.DEFAULT_CONTENT_TOTAL, publication.techTree().memberCount());
        assertEquals(List.of(Domain.WEAPONS, Domain.ATTACHMENTS, Domain.AMMO),
                publication.techTree().domains().stream()
                        .map(value -> value.domain())
                        .toList());
        assertEquals(
                Map.of(Domain.WEAPONS, 53L, Domain.ATTACHMENTS, 95L, Domain.AMMO, 24L),
                publication.techTree().domains().stream().collect(
                        java.util.stream.Collectors.toMap(
                                ResearchTechTreePresentation.DomainView::domain,
                                domain -> domain.lanes().stream()
                                        .mapToLong(lane -> lane.members().size())
                                        .sum())));
        assertEquals(OFFICIAL_GUNS,
                publication.techTree().domains().get(0).lanes().stream()
                        .flatMap(lane -> lane.members().stream())
                        .map(member -> member.nodeId())
                        .collect(java.util.stream.Collectors.toSet()));
    }

    @Test
    void packagedTechTreeLayoutFitsAllThreeDomains() throws Exception {
        ResearchTreePublication publication = packagedPublication(packagedSnapshot());
        ResearchTechTreeProjectionCatalog projections =
                ResearchTechTreeProjectionBuilder.build(publication);
        assertTrue(projections.relationships().isEmpty(),
                "independently researchable default domains must not publish fake cross-domain links");
        ResearchTechTreeLayoutCatalog layouts = ResearchTechTreeLayoutEngine.layoutCatalog(
                projections, ResearchTechTreeLayoutPolicy.DEFAULT);

        assertEquals(List.of(Domain.WEAPONS, Domain.ATTACHMENTS, Domain.AMMO), layouts.domains());
        ResearchTechTreeLayout weapons = layouts.layout(Domain.WEAPONS).orElseThrow();
        assertEquals(OFFICIAL_GUNS.size(), weapons.graphLayout().nodes().size());
        assertEquals(95, layouts.layout(Domain.ATTACHMENTS).orElseThrow().graphLayout().nodes().size());
        assertEquals(24, layouts.layout(Domain.AMMO).orElseThrow().graphLayout().nodes().size());
        assertEquals(1, projections.projection(Domain.WEAPONS).orElseThrow()
                .presentation().lanes().size());
        assertTrue(weapons.graphLayout().groupRegions().isEmpty());
        assertTrue(weapons.tiers().isEmpty());
        assertFalse(weapons.bands().isEmpty());
        assertTrue(weapons.portals().isEmpty());
        for (Domain domain : layouts.domains()) {
            ResearchTechTreeLayout layout = layouts.layout(domain).orElseThrow();
            Set<ResourceLocation> members = publication.techTree().domain(domain).orElseThrow()
                    .lanes().stream()
                    .flatMap(lane -> lane.members().stream())
                    .map(ResearchTechTreePresentation.Member::nodeId)
                    .collect(java.util.stream.Collectors.toSet());
            for (var edge : publication.graph().edges()) {
                if (!members.contains(edge.prerequisiteId())
                        || !members.contains(edge.dependentId())) {
                    continue;
                }
                assertTrue(
                        layout.graphLayout().position(edge.prerequisiteId()).orElseThrow().y()
                                > layout.graphLayout().position(edge.dependentId()).orElseThrow().y(),
                        () -> "packaged Tech Tree edge must rise from "
                                + edge.prerequisiteId() + " to " + edge.dependentId());
            }
        }
    }

    @Test
    void exactPlacementsBeatConservativeAddonFallbacks() throws Exception {
        BlueprintResearchSnapshot snapshot = packagedSnapshot();
        ResourceLocation official = id("tacz:glock_17");
        ResearchTechTreePlacementResolver.Placement officialPlacement =
                ResearchTechTreePlacementResolver.resolve(
                                snapshot, TECH_TREE_ID, official, data(official))
                        .placement()
                        .orElseThrow();
        assertEquals(MatchSpecificity.EXACT, officialPlacement.specificity());
        assertEquals(PlacementOrigin.EXACT, officialPlacement.origin());
        assertEquals(id("taczweaponblueprints:weapons/handguns"), officialPlacement.lane());
        assertEquals(Tier.STARTER, officialPlacement.tier());
        assertEquals(100, officialPlacement.priority());

        List<BlueprintData> addons = List.of(
                data(id("example_pack:laser_rifle"), BlueprintKind.GUN, "gun"),
                data(id("example_pack:test_scope"), BlueprintKind.ATTACHMENT, "scope"),
                data(id("example_pack:test_ammo"), BlueprintKind.AMMO, "ammo"));
        List<Domain> domains = List.of(Domain.WEAPONS, Domain.ATTACHMENTS, Domain.AMMO);
        List<ResourceLocation> fallbackLanes = List.of(
                id("taczweaponblueprints:weapons/general"),
                id("taczweaponblueprints:attachments/general"),
                id("taczweaponblueprints:ammo/general"));
        for (int index = 0; index < addons.size(); index++) {
            BlueprintData addon = addons.get(index);
            ResearchTechTreePlacementResolver.Placement placement =
                    ResearchTechTreePlacementResolver.resolve(
                                    snapshot, TECH_TREE_ID, addon.getRecipeId(), addon)
                            .placement()
                            .orElseThrow();
            assertEquals(MatchSpecificity.SELECTOR, placement.specificity());
            assertEquals(PlacementOrigin.LEGACY_FALLBACK, placement.origin());
            assertEquals(domains.get(index), placement.domain());
            assertEquals(fallbackLanes.get(index), placement.lane());
            assertEquals(Tier.BASIC, placement.tier());
            assertEquals(0, placement.priority());
        }
    }

    @Test
    void reviewedWeaponEvidenceFeedsAutomaticPlacementForEveryWeapon()
            throws Exception {
        BlueprintResearchSnapshot snapshot = packagedSnapshot();
        var appealDocument = JsonParser.parseString(Files.readString(
                Path.of("src/authoring/resources/tacz-1.1.8-appeal-ratings.json"),
                StandardCharsets.UTF_8)).getAsJsonObject();
        var appealRatings = appealDocument.getAsJsonObject("ratings");
        assertEquals(OFFICIAL_GUNS.size(), appealRatings.size());
        Map<ResourceLocation, BlueprintData> catalog = catalog(OFFICIAL_GUNS);
        AutomaticBaseline automatic = automaticBaseline(snapshot, catalog);
        Set<ResourceLocation> authored = automatic.candidates().authoredBlueprintIds().stream()
                .map(DefaultTaCZResearchTreeTest::id)
                .collect(java.util.stream.Collectors.toSet());
        assertTrue(authored.isEmpty());
        assertEquals(53, automatic.candidates().eligibleProposals().size());

        int dormantReviewedPlacements = 0;
        for (ResourceLocation gun : OFFICIAL_GUNS) {
            var reviewed = appealRatings.getAsJsonObject(gun.toString());
            assertTrue(reviewed != null, () -> "missing reviewed appeal rating for " + gun);
            assertFalse(reviewed.get("reason").getAsString().isBlank());
            ResearchTechTreePlacementResolver.Placement fallbackOrAuthored =
                    ResearchTechTreePlacementResolver.resolve(
                                    snapshot, TECH_TREE_ID, gun, data(gun))
                            .placement()
                            .orElseThrow();
            if (fallbackOrAuthored.rating().isPresent()) {
                dormantReviewedPlacements++;
                assertEquals(
                        reviewed.get("score").getAsInt(),
                        fallbackOrAuthored.rating().orElseThrow().appeal(),
                        () -> "dormant reviewed evidence drift for " + gun);
            }
            var effective = ResearchTechTreePlacementResolver.resolveWithAutomatic(
                    snapshot,
                    TECH_TREE_ID,
                    gun,
                    catalog.get(gun),
                    automatic.candidates());
            assertTrue(effective.base().placement().isEmpty());
            var proposal = effective.automaticProposal().orElseThrow();
            assertEquals(ResearchTechTreeContract.CAPABILITY_FORMULA_VERSION,
                    proposal.formulaVersion());
            assertEquals(ResearchTechTreeContract.CAPABILITY_REFERENCE_VERSION,
                    proposal.referenceVersion());
        }
        assertEquals(4, dormantReviewedPlacements);
    }

    @Test
    void exampleDatapackUsesTheProductionCodecs() throws Exception {
        Path root = Path.of("examples/research-tree-datapack/data/example/taczweaponblueprints");
        BlueprintResearchProfile profile = BlueprintResearchProfile.CODEC.parse(
                        JsonOps.INSTANCE,
                        JsonParser.parseString(Files.readString(
                                root.resolve("research_profiles/custom_progression.json"),
                                StandardCharsets.UTF_8)))
                .result()
                .orElseThrow();
        Map<ResourceLocation, BlueprintResearchRule> rules = new LinkedHashMap<>();
        Path rulesRoot = root.resolve("research_rules");
        try (Stream<Path> paths = Files.walk(rulesRoot)) {
            paths.filter(path -> path.toString().endsWith(".json"))
                    .sorted()
                    .forEach(path -> rules.put(
                            id("example:" + rulesRoot.relativize(path).toString()
                                    .replace('\\', '/')
                                    .replace(".json", "")),
                            parseRule(path)));
        }
        Map<ResourceLocation, ResearchTreeGroupDefinition> groups = new LinkedHashMap<>();
        Path groupsRoot = root.resolve("research_tree_groups");
        try (Stream<Path> paths = Files.walk(groupsRoot)) {
            paths.filter(path -> path.toString().endsWith(".json"))
                    .sorted()
                    .forEach(path -> groups.put(
                            id("example:" + groupsRoot.relativize(path).toString()
                                    .replace('\\', '/')
                                    .replace(".json", "")),
                            parseGroup(path)));
        }
        ResearchTechTreeDefinition techTree = parseTechTree(
                root.resolve("research_tech_trees/dynamic_weapons.json"));
        Map<ResourceLocation, ResearchTechTreeEntryBundle> entries = Map.of(
                id("example:dynamic_weapons"),
                parseTechTreeEntryBundle(root.resolve(
                        "research_tech_tree_entries/dynamic_weapons.json")),
                id("example:fallback_guns"),
                parseTechTreeEntryBundle(root.resolve(
                        "research_tech_tree_entries/fallback_guns.json")));
        ResearchAutomaticPlacementProfile automatic = parseAutomaticPlacementProfile(
                root.resolve("research_automatic_placement_profiles/dynamic_weapons.json"));
        BlueprintResearchSnapshot snapshot = BlueprintResearchSnapshot.create(
                Map.of(),
                Map.of(id("example:custom_progression"), profile),
                rules,
                groups,
                Map.of(id("example:dynamic_weapons"), techTree),
                entries,
                Map.of(id("example:dynamic_weapons"), automatic));
        assertEquals(2, profile.format());
        assertEquals(BlueprintResearchProfile.DomainPolicy.ENABLED,
                profile.domainPolicy(Domain.WEAPONS));
        assertEquals(new BlueprintResearchProfile.DomainPolicy(false, false),
                profile.domainPolicy(Domain.ATTACHMENTS));
        assertEquals(new BlueprintResearchProfile.DomainPolicy(false, false),
                profile.domainPolicy(Domain.AMMO));
        assertEquals(3, snapshot.rules().size());
        assertEquals(1, snapshot.groups().size());
        assertEquals(2, snapshot.techTreeEntryBundles().size());
        assertEquals(2, techTree.format());
        assertEquals(9, techTree.layout().maxNodesPerLayer());
        assertEquals(2, automatic.format());
        assertTrue(automatic.placementPolicy().usesDynamicLayers());
        assertEquals(0, snapshot.techTreeProgressionFor(
                id("example:custom_progression"),
                id("example_guns:starter_pistol")).orElseThrow().rank());
        assertEquals(1, snapshot.techTreeProgressionFor(
                id("example:custom_progression"),
                id("example_guns:advanced_pistol")).orElseThrow().rank());
        assertEquals(
                id("example:pistols"),
                snapshot.placementFor(
                        id("example:custom_progression"),
                        id("example_guns:advanced_pistol"))
                        .orElseThrow()
                        .groupId());
    }

    private static ResearchTreePublication packagedPublication(
            BlueprintResearchSnapshot snapshot) throws IOException {
        Map<ResourceLocation, BlueprintData> catalog = completePinnedCatalog();
        AutomaticBaseline automatic = automaticBaseline(snapshot, catalog);
        return ResearchTreeBuilder.buildPublication(
                catalog,
                snapshot,
                config(),
                new PlayerRecipeData(),
                ignored -> false,
                automatic.candidates(),
                automatic.prerequisites());
    }

    private static AutomaticBaseline automaticBaseline(
            BlueprintResearchSnapshot snapshot,
            Map<ResourceLocation, BlueprintData> catalog) throws IOException {
        long catalogRevision = 1L;
        long researchRevision = 1L;
        ResearchAutomaticPlacementProfile profile = snapshot
                .automaticPlacementProfileForTree(TECH_TREE_ID)
                .orElseThrow();
        AutomaticWeaponPlacementCandidateSnapshot candidates =
                AutomaticWeaponCandidatePositioner.position(
                        AutomaticWeaponPlacementCandidateClassifier.classify(
                                snapshot,
                                researchRevision,
                                catalog,
                                catalogRevision,
                                packagedCapabilityEvidence(catalogRevision),
                                profile),
                        snapshot.techTrees().get(TECH_TREE_ID));
        AutomaticWeaponPrerequisitePlan prerequisites =
                new AutomaticWeaponPrerequisitePlanner().plan(
                        snapshot,
                        catalog,
                        PROFILE_ID,
                        candidates);
        return new AutomaticBaseline(candidates, prerequisites);
    }

    private static AutomaticWeaponEvidenceSnapshot packagedCapabilityEvidence(
            long catalogRevision) throws IOException {
        var fixture = JsonParser.parseReader(new InputStreamReader(
                java.util.Objects.requireNonNull(
                        DefaultTaCZResearchTreeTest.class.getClassLoader().getResourceAsStream(
                                "fixtures/tacz-1.1.8-capability-v3-scores.json")),
                StandardCharsets.UTF_8)).getAsJsonObject();
        Map<String, WeaponStatEvidence> evidenceByBlueprint = new LinkedHashMap<>();
        Map<String, WeaponMechanicalScore> mechanicalScores = new LinkedHashMap<>();
        Map<String, WeaponCapabilityScore> capabilityScores = new LinkedHashMap<>();
        WeaponMechanicalReferenceCatalog mechanicalReference =
                WeaponMechanicalReferenceCatalog.bundled();
        WeaponMechanicalScorer mechanicalScorer = new WeaponMechanicalScorer();
        for (var element : fixture.getAsJsonArray("weapons")) {
            var weapon = element.getAsJsonObject();
            String blueprintId = weapon.get("blueprint").getAsString();
            String archetype = weapon.get("archetype").getAsString();
            WeaponStatEvidence evidence = new WeaponStatEvidence(
                    blueprintId,
                    archetype,
                    null, null, null, null, null, null, null, null, null, null,
                    null, null, null, null, null, null, null, null, null,
                    "unknown",
                    false,
                    false,
                    List.of());
            evidenceByBlueprint.put(blueprintId, evidence);
            mechanicalScores.put(
                    blueprintId,
                    mechanicalScorer.score(evidence, mechanicalReference.reference()));

            EnumMap<WeaponCapabilityPackage, Integer> packageScores =
                    new EnumMap<>(WeaponCapabilityPackage.class);
            var packages = weapon.getAsJsonObject("packages");
            for (WeaponCapabilityPackage capabilityPackage : WeaponCapabilityPackage.values()) {
                if (packages.has(capabilityPackage.serializedName())) {
                    packageScores.put(
                            capabilityPackage,
                            packages.get(capabilityPackage.serializedName()).getAsInt());
                }
            }
            EnumMap<WeaponCapabilityPackage, Integer> packageConfidence =
                    new EnumMap<>(WeaponCapabilityPackage.class);
            packageScores.keySet().forEach(capabilityPackage ->
                    packageConfidence.put(capabilityPackage, 100));
            int progressionScore = weapon.get("score").getAsInt();
            capabilityScores.put(
                    blueprintId,
                    new WeaponCapabilityScore(
                            evidence,
                            progressionScore,
                            progressionScore,
                            packageScores.getOrDefault(WeaponCapabilityPackage.HANDLING, 0),
                            packageScores.getOrDefault(WeaponCapabilityPackage.VERSATILITY, 0),
                            100,
                            ResearchTechTreeContract.CAPABILITY_FORMULA_VERSION,
                            ResearchTechTreeContract.CAPABILITY_REFERENCE_VERSION,
                            packageScores,
                            packageConfidence,
                            Map.of(),
                            Map.of(),
                            Map.of(),
                            List.of()));
        }
        Set<String> referenceIds = new LinkedHashSet<>(evidenceByBlueprint.keySet());
        return new AutomaticWeaponEvidenceSnapshot(
                catalogRevision,
                mechanicalReference.referenceVersion(),
                mechanicalReference.sourceVersion(),
                evidenceByBlueprint.size(),
                mechanicalReference.blueprintIds().size(),
                referenceIds.size(),
                referenceIds,
                evidenceByBlueprint,
                mechanicalScores,
                capabilityScores,
                Map.of(),
                AutomaticWeaponPlacementPlan.EMPTY,
                AutomaticWeaponPlacementPlan.EMPTY);
    }

    private record AutomaticBaseline(
            AutomaticWeaponPlacementCandidateSnapshot candidates,
            AutomaticWeaponPrerequisitePlan prerequisites) {
    }

    private static BlueprintProgressionConfigSnapshot config() {
        return new BlueprintProgressionConfigSnapshot(
                true,
                true,
                true,
                JournalVisibility.FULL,
                true,
                DuplicateBlueprintPolicy.MANUAL_RECYCLING,
                false,
                100,
                false,
                PROFILE_ID);
    }

    private static BlueprintResearchSnapshot packagedSnapshot() throws Exception {
        return packagedSnapshot(false);
    }

    private static BlueprintResearchSnapshot packagedSnapshot(boolean grouped) throws Exception {
        return packagedSnapshot(grouped, true);
    }

    private static BlueprintResearchSnapshot weaponsOnlySnapshot() throws Exception {
        return packagedSnapshot(false, false);
    }

    private static BlueprintResearchSnapshot packagedSnapshot(boolean grouped, boolean useDefaults) throws Exception {
        BlueprintResearchProfile profile;
        try (var stream = DefaultTaCZResearchTreeTest.class.getClassLoader().getResourceAsStream(
                "data/taczweaponblueprints/taczweaponblueprints/research_profiles/duplicate_recovery.json")) {
            assert stream != null;
            var json = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            if (!useDefaults) {
                for (String name : List.of("ammo", "attachments")) {
                    var domain = json.getAsJsonObject("domain_policies").getAsJsonObject(name);
                    domain.addProperty("tree_enabled", false);
                    domain.addProperty("research_enabled", false);
                }
            }
            profile = BlueprintResearchProfile.CODEC.parse(JsonOps.INSTANCE, json)
                    .result()
                    .orElseThrow();
        }
        Map<ResourceLocation, BlueprintResearchRule> rules = new LinkedHashMap<>();
        Path root = Path.of(
                "src/main/resources/data/taczweaponblueprints/taczweaponblueprints/research_rules");
        try (Stream<Path> paths = Files.walk(root)) {
            paths.filter(path -> path.toString().endsWith(".json"))
                    .filter(path -> grouped || !path.startsWith(root.resolve("grouped")))
                    .sorted()
                    .forEach(path -> rules.put(ruleId(root, path), parseRule(path)));
        }
        Map<ResourceLocation, ResearchTreeGroupDefinition> groups = new LinkedHashMap<>();
        Path groupsRoot = Path.of(
                "src/main/resources/data/taczweaponblueprints/taczweaponblueprints/research_tree_groups");
        try (Stream<Path> paths = Files.walk(groupsRoot)) {
            paths.filter(path -> path.toString().endsWith(".json"))
                    .sorted()
                    .forEach(path -> groups.put(groupId(groupsRoot, path), parseGroup(path)));
        }
        Map<ResourceLocation, ResearchTechTreeDefinition> techTrees = new LinkedHashMap<>();
        Path techTreesRoot = Path.of(
                "src/main/resources/data/taczweaponblueprints/taczweaponblueprints/research_tech_trees");
        try (Stream<Path> paths = Files.walk(techTreesRoot)) {
            paths.filter(path -> path.toString().endsWith(".json"))
                    .sorted()
                    .forEach(path -> techTrees.put(resourceId(techTreesRoot, path), parseTechTree(path)));
        }
        Map<ResourceLocation, ResearchTechTreeEntryBundle> techTreeEntryBundles = new LinkedHashMap<>();
        Path entriesRoot = Path.of(
                "src/main/resources/data/taczweaponblueprints/taczweaponblueprints/research_tech_tree_entries");
        try (Stream<Path> paths = Files.walk(entriesRoot)) {
            paths.filter(path -> path.toString().endsWith(".json"))
                    .sorted()
                    .forEach(path -> techTreeEntryBundles.put(
                            resourceId(entriesRoot, path),
                            parseTechTreeEntryBundle(path)));
        }
        Map<ResourceLocation, ResearchAutomaticPlacementProfile> automaticProfiles =
                new LinkedHashMap<>();
        Path automaticRoot = Path.of(
                "src/main/resources/data/taczweaponblueprints/taczweaponblueprints/"
                        + "research_automatic_placement_profiles");
        try (Stream<Path> paths = Files.walk(automaticRoot)) {
            paths.filter(path -> path.toString().endsWith(".json"))
                    .sorted()
                    .forEach(path -> automaticProfiles.put(
                            resourceId(automaticRoot, path),
                            parseAutomaticPlacementProfile(path)));
        }
        var profiles = new LinkedHashMap<ResourceLocation, BlueprintResearchProfile>();
        profiles.put(PROFILE_ID, profile);
        if (grouped) {
            var file = root.resolveSibling("research_profiles").resolve("grouped.json");
            profiles.put(GroupedProfile.ID, BlueprintResearchProfile.CODEC.parse(
                    JsonOps.INSTANCE, JsonParser.parseString(Files.readString(file))).result().orElseThrow());
        }
        var snapshot = BlueprintResearchSnapshot.create(Map.of(), profiles, rules, groups,
                techTrees, techTreeEntryBundles, automaticProfiles);
        if (!grouped) return snapshot;
        var projects = new LinkedHashMap<ResourceLocation, ResearchNodeDefinition>();
        var directory = root.resolveSibling("research_projects");
        try (var paths = Files.walk(directory)) {
            for (var file : paths.filter(path -> path.toString().endsWith(".json")).sorted().toList()) {
                projects.put(resourceId(directory, file), ResearchDefinitionCodecs.PROJECT.parse(
                        JsonOps.INSTANCE, JsonParser.parseString(Files.readString(file))).result().orElseThrow());
            }
        }
        return snapshot.withDefinitions(new ResearchDefinitions(projects, Map.of()));
    }

    private static BlueprintResearchRule parseRule(Path path) {
        try {
            return BlueprintResearchRule.CODEC.parse(
                            JsonOps.INSTANCE,
                            JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)))
                    .result()
                    .orElseThrow();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not read " + path, exception);
        }
    }

    private static ResearchTreeGroupDefinition parseGroup(Path path) {
        try {
            return ResearchTreeGroupDefinition.CODEC.parse(
                            JsonOps.INSTANCE,
                            JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)))
                    .result()
                    .orElseThrow();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not read " + path, exception);
        }
    }

    private static ResearchTechTreeDefinition parseTechTree(Path path) {
        try {
            return ResearchTechTreeDefinition.CODEC.parse(
                            JsonOps.INSTANCE,
                            JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)))
                    .result()
                    .orElseThrow();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not read " + path, exception);
        }
    }

    private static ResearchTechTreeEntryBundle parseTechTreeEntryBundle(Path path) {
        try {
            return ResearchTechTreeEntryBundle.CODEC.parse(
                            JsonOps.INSTANCE,
                            JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)))
                    .result()
                    .orElseThrow();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not read " + path, exception);
        }
    }

    private static ResearchAutomaticPlacementProfile parseAutomaticPlacementProfile(Path path) {
        try {
            return ResearchAutomaticPlacementProfile.CODEC.parse(
                            JsonOps.INSTANCE,
                            JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)))
                    .result()
                    .orElseThrow();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not read " + path, exception);
        }
    }

    private static ResourceLocation ruleId(Path root, Path path) {
        String relative = root.relativize(path).toString().replace('\\', '/');
        return id("taczweaponblueprints:"
                + relative.substring(0, relative.length() - ".json".length()));
    }

    private static ResourceLocation groupId(Path root, Path path) {
        return resourceId(root, path);
    }

    private static ResourceLocation resourceId(Path root, Path path) {
        String relative = root.relativize(path).toString().replace('\\', '/');
        return id("taczweaponblueprints:"
                + relative.substring(0, relative.length() - ".json".length()));
    }

    private static Map<ResourceLocation, BlueprintData> catalog(Set<ResourceLocation> ids) {
        Map<ResourceLocation, BlueprintData> catalog = new LinkedHashMap<>();
        ids.stream().sorted().forEach(id -> catalog.put(id, data(id)));
        return catalog;
    }

    private static Map<ResourceLocation, BlueprintData> completePinnedCatalog() throws IOException {
        Map<ResourceLocation, BlueprintData> catalog = new LinkedHashMap<>(catalog(OFFICIAL_GUNS));
        pinnedRecipeIds("fixtures/tacz-1.1.8-attachment-recipes.txt").forEach(value ->
                catalog.put(value, data(value, BlueprintKind.ATTACHMENT, "attachment")));
        pinnedRecipeIds("fixtures/tacz-1.1.8-ammo-recipes.txt").forEach(value ->
                catalog.put(value, data(value, BlueprintKind.AMMO, "ammo")));
        return catalog;
    }

    private static BlueprintData data(ResourceLocation id) {
        return data(id, BlueprintKind.GUN, "gun");
    }

    private static BlueprintData data(ResourceLocation id, BlueprintKind kind, String itemType) {
        return new BlueprintData(
                id.toString(),
                "item." + id.getNamespace() + "." + id.getPath(),
                "tooltip." + id.getNamespace() + "." + id.getPath(),
                id,
                null,
                itemType,
                id,
                kind);
    }

    private static Set<ResourceLocation> pinnedTaCZ118RecipeGuns() throws IOException {
        return pinnedRecipeIds("fixtures/tacz-1.1.8-gun-recipes.txt");
    }

    private static Set<ResourceLocation> pinnedRecipeIds(String resource) throws IOException {
        try (var stream = DefaultTaCZResearchTreeTest.class.getClassLoader().getResourceAsStream(
                resource)) {
            assert stream != null;
            return new LinkedHashSet<>(new java.io.BufferedReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .lines()
                    .filter(line -> !line.isBlank() && !line.startsWith("#"))
                    .map(DefaultTaCZResearchTreeTest::id)
                    .toList());
        }
    }

    private static Set<ResourceLocation> ids(String... paths) {
        Set<ResourceLocation> ids = new LinkedHashSet<>();
        Stream.of(paths).map(path -> id("tacz:" + path)).forEach(ids::add);
        return Set.copyOf(ids);
    }

    private static List<List<ResourceLocation>> ranks(String encodedRanks) {
        return Stream.of(encodedRanks.split("\\|", -1))
                .map(rank -> rank.isEmpty()
                        ? List.<ResourceLocation>of()
                        : Stream.of(rank.split(","))
                                .map(path -> id("tacz:" + path))
                                .toList())
                .toList();
    }

    private static ResourceLocation id(String value) {
        return ResourceLocation.tryParse(value);
    }
}
