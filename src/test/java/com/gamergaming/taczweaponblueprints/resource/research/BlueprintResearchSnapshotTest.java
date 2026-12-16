package com.gamergaming.taczweaponblueprints.resource.research;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStreamReader;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

import com.gamergaming.taczweaponblueprints.resource.loot.BlueprintCatalogSelector;
import com.gamergaming.taczweaponblueprints.resource.loot.BlueprintLootTag;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import net.minecraft.resources.ResourceLocation;

class BlueprintResearchSnapshotTest {
    @Test void activationDistinguishesLoadedFromServingAndPreservesSourceOnCategoryChange() {
        var source = new BlueprintResearchSnapshot.Sources(Map.of(profileId(), "file/first.zip"), Map.of());
        var original = snapshot(Map.of()).withResearchData(ResearchDataSnapshot.EMPTY, source);
        var changed = original.withDomainSettings(new com.gamergaming.taczweaponblueprints.progression.ResearchDomainSettings(
                com.gamergaming.taczweaponblueprints.progression.ResearchDomainMode.ENABLED,
                com.gamergaming.taczweaponblueprints.progression.ResearchDomainMode.DISABLED));
        assertEquals(source, changed.sources());
        var current = com.gamergaming.taczweaponblueprints.villager.stock.StockReloadBarrier.Outcome.CURRENT;
        var missing = ResearchProfileStatus.resolve("test:missing", changed, current, true, true, false);
        assertEquals(ResearchProfileStatus.State.MISSING, missing.state());
        assertEquals(false, missing.loaded());
        var id = profileId().toString();
        var waiting = ResearchProfileStatus.resolve(id, changed, current, true, true, false);
        assertTrue(waiting.loaded());
        assertEquals(ResearchProfileStatus.State.UNAVAILABLE, waiting.state());
        assertEquals(ResearchProfileStatus.State.NO_TREE,
                ResearchProfileStatus.resolve(id, changed, current, true, true, true).state());
        assertEquals(ResearchProfileStatus.State.DISABLED,
                ResearchProfileStatus.resolve(id, changed, current, false, true, true).state());
    }

    @Test void rollbackIdTracksOnlyChangesWithinOneServerLifetime() {
        var current = com.gamergaming.taczweaponblueprints.villager.stock.StockReloadBarrier.Outcome.CURRENT;
        try {
            ResearchProfileStatus.clearHistory();
            ResearchProfileStatus.recordSelection("test:first");
            ResearchProfileStatus.recordSelection("test:second");
            ResearchProfileStatus.recordSelection("test:second");
            assertEquals(Optional.of("test:first"), ResearchProfileStatus.resolve("test:second",
                    BlueprintResearchSnapshot.EMPTY, current, true, true, false).previous());
        } finally { ResearchProfileStatus.clearHistory(); }
        assertTrue(ResearchProfileStatus.resolve("test:second",
                BlueprintResearchSnapshot.EMPTY, current, true, true, false).previous().isEmpty());
    }

    @Test
    void validatesProfilesReferencesTagsAndDirectEconomy() {
        BlueprintResearchRule dormant = rule(
                target(List.of(id("missing:optional_blueprint")), List.of(), false),
                0,
                Optional.empty(),
                Optional.of(2),
                Optional.empty());
        assertDoesNotThrow(() -> BlueprintResearchSnapshot.create(
                Map.of(),
                Map.of(profileId(), profile()),
                Map.of(id("test:dormant"), dormant)));

        assertThrows(
                IllegalArgumentException.class,
                () -> BlueprintResearchSnapshot.create(
                        Map.of(),
                        Map.of(),
                        Map.of(id("test:missing_profile"), dormant)));

        BlueprintResearchRule missingTag = rule(
                target(List.of(), List.of(id("test:missing")), false),
                0,
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
        assertThrows(
                IllegalArgumentException.class,
                () -> BlueprintResearchSnapshot.create(
                        Map.of(),
                        Map.of(profileId(), profile()),
                        Map.of(id("test:missing_tag"), missingTag)));

        BlueprintResearchRule unprofitable = rule(
                target(List.of(id("test:item")), List.of(), false),
                0,
                Optional.of(new BlueprintResearchCost(3, List.of())),
                Optional.of(3),
                Optional.empty());
        assertThrows(
                IllegalArgumentException.class,
                () -> BlueprintResearchSnapshot.create(
                        Map.of(),
                        Map.of(profileId(), profile()),
                        Map.of(id("test:profit"), unprofitable)));

        BlueprintResearchRule negativeProgrammaticValue = rule(
                target(List.of(id("test:item")), List.of(), false),
                0,
                Optional.empty(),
                Optional.of(-1),
                Optional.empty());
        assertThrows(
                IllegalArgumentException.class,
                () -> BlueprintResearchSnapshot.create(
                        Map.of(),
                        Map.of(profileId(), profile()),
                        Map.of(id("test:negative"), negativeProgrammaticValue)));

        assertThrows(
                IllegalArgumentException.class,
                () -> BlueprintResearchSnapshot.create(
                        Map.of(id("test:empty"), new BlueprintLootTag(1, List.of())),
                        Map.of(profileId(), profile()),
                        Map.of()));

        BlueprintCatalogSelector oversizedSelector = new BlueprintCatalogSelector(
                IntStream.rangeClosed(0, BlueprintCatalogSelector.MAX_TERMS)
                        .mapToObj(index -> "namespace" + index)
                        .toList(),
                List.of(),
                List.of(),
                List.of(),
                1.0F);
        BlueprintResearchRule programmaticSelector = rule(
                new BlueprintResearchTarget(List.of(), List.of(), Optional.of(oversizedSelector)),
                0,
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
        assertThrows(
                IllegalArgumentException.class,
                () -> BlueprintResearchSnapshot.create(
                        Map.of(),
                        Map.of(profileId(), profile()),
                        Map.of(id("test:oversized_selector"), programmaticSelector)));

        BlueprintResearchIngredient invalidProgrammaticIngredient = new BlueprintResearchIngredient(
                List.of(id("minecraft:paper")),
                Optional.of(id("forge:paper")),
                1);
        BlueprintResearchProfile invalidProgrammaticProfile = new BlueprintResearchProfile(
                1,
                true,
                JournalVisibility.SILHOUETTE,
                true,
                true,
                false,
                1,
                new BlueprintResearchCost(8, List.of(invalidProgrammaticIngredient)),
                false,
                false);
        assertThrows(
                IllegalArgumentException.class,
                () -> BlueprintResearchSnapshot.create(
                        Map.of(),
                        Map.of(profileId(), invalidProgrammaticProfile),
                        Map.of()));
    }

    @Test
    void rejectsSelfReferencesCyclesAndExcessiveDepth() {
        BlueprintResearchRule self = rule(
                target(List.of(id("test:a")), List.of(), false),
                0,
                Optional.empty(),
                Optional.empty(),
                Optional.of(List.of(id("test:a"))));
        assertThrows(
                IllegalArgumentException.class,
                () -> snapshot(Map.of(id("test:self"), self)));

        BlueprintResearchRule aToB = rule(
                target(List.of(id("test:a")), List.of(), false),
                0,
                Optional.empty(),
                Optional.empty(),
                Optional.of(List.of(id("test:b"))));
        BlueprintResearchRule bToA = rule(
                target(List.of(id("test:b")), List.of(), false),
                0,
                Optional.empty(),
                Optional.empty(),
                Optional.of(List.of(id("test:a"))));
        assertThrows(
                IllegalArgumentException.class,
                () -> snapshot(Map.of(id("test:a_rule"), aToB, id("test:b_rule"), bToA)));

        Map<ResourceLocation, BlueprintResearchRule> deep = new LinkedHashMap<>();
        for (int index = 0; index <= BlueprintResearchSnapshot.MAX_PREREQUISITE_DEPTH; index++) {
            ResourceLocation current = id("test:depth_" + index);
            Optional<List<ResourceLocation>> next = index == BlueprintResearchSnapshot.MAX_PREREQUISITE_DEPTH
                    ? Optional.empty()
                    : Optional.of(List.of(id("test:depth_" + (index + 1))));
            deep.put(id("test:rule_" + index), rule(
                    target(List.of(current), List.of(), false),
                    0,
                    Optional.empty(),
                    Optional.empty(),
                    next));
        }
        assertThrows(IllegalArgumentException.class, () -> snapshot(deep));
    }

    @Test
    void shadowedPrerequisiteRulesDoNotCreateFalseCycles() {
        BlueprintResearchRule selected = rule(
                target(List.of(id("test:a")), List.of(), false),
                100,
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
        BlueprintResearchRule shadowed = rule(
                target(List.of(id("test:a")), List.of(), false),
                0,
                Optional.empty(),
                Optional.empty(),
                Optional.of(List.of(id("test:a"))));

        assertDoesNotThrow(() -> snapshot(Map.of(
                id("test:selected"), selected,
                id("test:shadowed"), shadowed)));
    }

    @Test
    void enforcesAggregateLimitsBeforeCompilingPolicyIndices() {
        Map<ResourceLocation, BlueprintResearchRule> excessiveTargets = new LinkedHashMap<>();
        for (int ruleIndex = 0; ruleIndex < 257; ruleIndex++) {
            int currentRule = ruleIndex;
            List<ResourceLocation> targets = IntStream.range(0, BlueprintResearchTarget.MAX_TERMS)
                    .mapToObj(termIndex -> id("test:target_" + currentRule + "_" + termIndex))
                    .toList();
            excessiveTargets.put(
                    id("test:target_rule_" + ruleIndex),
                    rule(target(targets, List.of(), false), 0, Optional.empty(), Optional.empty(), Optional.empty()));
        }
        assertThrows(IllegalArgumentException.class, () -> snapshot(excessiveTargets));

        Map<ResourceLocation, BlueprintResearchRule> excessiveExpandedPrerequisites =
                new LinkedHashMap<>();
        List<ResourceLocation> sharedPrerequisites = IntStream.range(
                        0, BlueprintResearchTarget.MAX_TERMS)
                .mapToObj(index -> id("test:shared_prerequisite_" + index))
                .toList();
        for (int ruleIndex = 0; ruleIndex < 2; ruleIndex++) {
            int currentRule = ruleIndex;
            List<ResourceLocation> targets = IntStream.range(
                            0, BlueprintResearchTarget.MAX_TERMS)
                    .mapToObj(termIndex -> id(
                            "test:dependent_" + currentRule + "_" + termIndex))
                    .toList();
            excessiveExpandedPrerequisites.put(
                    id("test:prerequisite_rule_" + ruleIndex),
                    rule(
                            target(targets, List.of(), false),
                            0,
                            Optional.empty(),
                            Optional.empty(),
                            Optional.of(sharedPrerequisites)));
        }
        assertThrows(
                IllegalArgumentException.class,
                () -> snapshot(excessiveExpandedPrerequisites));

        ResourceLocation tagId = id("test:large_tag");
        BlueprintLootTag tag = new BlueprintLootTag(
                1,
                IntStream.range(0, 256).mapToObj(index -> id("test:tagged_" + index)).toList());
        Map<ResourceLocation, BlueprintResearchRule> expandedTags = new LinkedHashMap<>();
        for (int index = 0; index < 1_025; index++) {
            expandedTags.put(
                    id("test:tag_rule_" + index),
                    rule(target(List.of(), List.of(tagId), false),
                            0, Optional.empty(), Optional.empty(), Optional.empty()));
        }
        assertThrows(
                IllegalArgumentException.class,
                () -> BlueprintResearchSnapshot.create(
                        Map.of(tagId, tag),
                        Map.of(profileId(), profile()),
                        expandedTags));
    }

    @Test
    void snapshotConstructionIsFactoryOnlyAndIngredientsReceiveRegistryValidation() {
        assertTrue(java.util.Arrays.stream(BlueprintResearchSnapshot.class.getDeclaredConstructors())
                .allMatch(constructor -> Modifier.isPrivate(constructor.getModifiers())));
        Map<ResourceLocation, BlueprintResearchProfile> nullKeyProfiles = new LinkedHashMap<>();
        nullKeyProfiles.put(null, profile());
        assertThrows(
                IllegalArgumentException.class,
                () -> BlueprintResearchSnapshot.create(Map.of(), nullKeyProfiles, Map.of()));

        BlueprintResearchCost exactCost = new BlueprintResearchCost(
                8,
                List.of(new BlueprintResearchIngredient(
                        List.of(id("missing:item")), Optional.empty(), 1)));
        BlueprintResearchSnapshot exactSnapshot = BlueprintResearchSnapshot.create(
                Map.of(),
                Map.of(profileId(), profile(exactCost)),
                Map.of());
        assertThrows(
                IllegalArgumentException.class,
                () -> BlueprintResearchIngredientValidator.validateExactItems(
                        exactSnapshot,
                        itemId -> itemId.equals(id("minecraft:paper"))));

        ResourceLocation missingTag = id("forge:missing_material");
        BlueprintResearchCost tagCost = new BlueprintResearchCost(
                8,
                List.of(new BlueprintResearchIngredient(
                        List.of(), Optional.of(missingTag), 1)));
        BlueprintResearchSnapshot tagSnapshot = BlueprintResearchSnapshot.create(
                Map.of(),
                Map.of(profileId(), profile(tagCost)),
                Map.of());
        assertEquals(
                Set.of(missingTag),
                BlueprintResearchIngredientValidator.unresolvedTags(tagSnapshot, ignored -> false));
    }

    @Test
    void packagedDuplicateRecoveryProfileIsStrictAndEconomicallySafe() throws Exception {
        String path = "data/taczweaponblueprints/taczweaponblueprints/research_profiles/duplicate_recovery.json";
        try (var stream = getClass().getClassLoader().getResourceAsStream(path)) {
            if (stream == null) {
                throw new IllegalStateException("Missing packaged profile " + path);
            }
            BlueprintResearchProfile packaged = BlueprintResearchProfile.CODEC.parse(
                            JsonOps.INSTANCE,
                            JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)))
                    .result()
                    .orElseThrow();
            String treePath =
                    "data/taczweaponblueprints/taczweaponblueprints/research_tech_trees/default.json";
            ResearchTechTreeDefinition tree;
            try (var treeStream = getClass().getClassLoader().getResourceAsStream(treePath)) {
                if (treeStream == null) {
                    throw new IllegalStateException("Missing packaged Research Tech Tree " + treePath);
                }
                tree = ResearchTechTreeDefinition.CODEC.parse(
                                JsonOps.INSTANCE,
                                JsonParser.parseReader(new InputStreamReader(
                                        treeStream, StandardCharsets.UTF_8)))
                        .result()
                        .orElseThrow();
            }
            String automaticPath =
                    "data/taczweaponblueprints/taczweaponblueprints/"
                            + "research_automatic_placement_profiles/default.json";
            ResearchAutomaticPlacementProfile automatic;
            try (var automaticStream = getClass().getClassLoader()
                    .getResourceAsStream(automaticPath)) {
                if (automaticStream == null) {
                    throw new IllegalStateException(
                            "Missing packaged automatic-placement profile "
                                    + automaticPath);
                }
                automatic = ResearchAutomaticPlacementProfile.CODEC.parse(
                                JsonOps.INSTANCE,
                                JsonParser.parseReader(new InputStreamReader(
                                        automaticStream, StandardCharsets.UTF_8)))
                        .result()
                        .orElseThrow();
            }
            BlueprintResearchSnapshot loaded = BlueprintResearchSnapshot.create(
                    Map.of(),
                    Map.of(BlueprintResearchDataManager.DEFAULT_PROFILE, packaged),
                    Map.of(),
                    Map.of(),
                    Map.of(id("taczweaponblueprints:default"), tree),
                    Map.of(),
                    Map.of(id("taczweaponblueprints:default"), automatic));

            assertEquals(1, loaded.profiles().size());
            assertEquals(BlueprintResearchProfile.ANALYZER_FORMAT, packaged.format());
            assertEquals(
                    com.gamergaming.taczweaponblueprints.progression.workbench
                            .ResearchWorkbenchTier.TIER_2,
                    packaged.progression().fallbackTiers().researchTier());
            assertEquals(BlueprintResearchProfile.DomainPolicy.ENABLED,
                    packaged.domainPolicy(com.gamergaming.taczweaponblueprints.research.tree
                            .ResearchTechTreeContract.Domain.WEAPONS));
            assertEquals(new BlueprintResearchProfile.DomainPolicy(false, false),
                    packaged.domainPolicy(com.gamergaming.taczweaponblueprints.research.tree
                            .ResearchTechTreeContract.Domain.ATTACHMENTS));
            assertEquals(new BlueprintResearchProfile.DomainPolicy(false, false),
                    packaged.domainPolicy(com.gamergaming.taczweaponblueprints.research.tree
                            .ResearchTechTreeContract.Domain.AMMO));
            assertEquals(JournalVisibility.SILHOUETTE, packaged.visibility());
            assertEquals(1, packaged.recyclingValue());
            assertEquals(8, packaged.researchCost().points());
            assertTrue(packaged.reverseEngineering().allowKnown());
            assertEquals(false, packaged.reverseEngineering().outputRecyclable());
        }
    }

    @Test
    void derivesStableDefinitionIdsFromDatapackPaths() {
        assertEquals(
                id("example:hardcore/nether"),
                BlueprintResearchDataManager.definitionId(
                        id("example:taczweaponblueprints/research_rules/hardcore/nether.json"),
                        BlueprintResearchDataManager.RULE_DIRECTORY));
        assertEquals(
                id("example:weapons/pistols"),
                BlueprintResearchDataManager.definitionId(
                        id("example:taczweaponblueprints/research_tree_groups/weapons/pistols.json"),
                        BlueprintResearchDataManager.GROUP_DIRECTORY));
        assertEquals(
                id("example:default/progression"),
                BlueprintResearchDataManager.definitionId(
                        id("example:taczweaponblueprints/research_tech_trees/default/progression.json"),
                        BlueprintResearchDataManager.TECH_TREE_DIRECTORY));
        assertEquals(
                id("example:weapons/base"),
                BlueprintResearchDataManager.definitionId(
                        id("example:taczweaponblueprints/research_tech_tree_entries/weapons/base.json"),
                        BlueprintResearchDataManager.TECH_TREE_ENTRY_DIRECTORY));
    }

    private static BlueprintResearchSnapshot snapshot(Map<ResourceLocation, BlueprintResearchRule> rules) {
        return BlueprintResearchSnapshot.create(Map.of(), Map.of(profileId(), profile()), rules);
    }

    private static BlueprintResearchProfile profile() {
        return profile(new BlueprintResearchCost(8, List.of()));
    }

    private static BlueprintResearchProfile profile(BlueprintResearchCost cost) {
        return new BlueprintResearchProfile(
                1,
                true,
                JournalVisibility.SILHOUETTE,
                true,
                true,
                false,
                1,
                cost,
                false,
                false);
    }

    private static BlueprintResearchRule rule(
            BlueprintResearchTarget target,
            int priority,
            Optional<BlueprintResearchCost> cost,
            Optional<Integer> recyclingValue,
            Optional<List<ResourceLocation>> prerequisites) {
        return new BlueprintResearchRule(
                1,
                profileId(),
                priority,
                target,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                recyclingValue,
                cost,
                Optional.empty(),
                prerequisites,
                Optional.empty());
    }

    private static BlueprintResearchTarget target(
            List<ResourceLocation> blueprints,
            List<ResourceLocation> tags,
            boolean selector) {
        return new BlueprintResearchTarget(blueprints, tags, Optional.empty());
    }

    private static ResourceLocation profileId() {
        return id("test:profile");
    }

    private static ResourceLocation id(String value) {
        ResourceLocation id = ResourceLocation.tryParse(value);
        if (id == null) {
            throw new IllegalArgumentException(value);
        }
        return id;
    }
}
