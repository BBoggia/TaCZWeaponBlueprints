package com.gamergaming.taczweaponblueprints.journal;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Predicate;

import com.gamergaming.taczweaponblueprints.capabilities.IPlayerRecipeData;
import com.gamergaming.taczweaponblueprints.item.BlueprintData;
import com.gamergaming.taczweaponblueprints.item.BlueprintKind;
import com.gamergaming.taczweaponblueprints.progression.BlueprintProgressionConfigSnapshot;
import com.gamergaming.taczweaponblueprints.progression.ResearchProgressionConnectivity;
import com.gamergaming.taczweaponblueprints.progression.ResearchPathAuthority;
import com.gamergaming.taczweaponblueprints.resource.research.ResearchAuthorityResolver;
import com.gamergaming.taczweaponblueprints.resource.research.BlueprintResearchPolicy;
import com.gamergaming.taczweaponblueprints.resource.research.BlueprintResearchPolicyResolver;
import com.gamergaming.taczweaponblueprints.resource.research.BlueprintResearchSnapshot;
import com.gamergaming.taczweaponblueprints.resource.research.JournalVisibility;
import com.gamergaming.taczweaponblueprints.resource.research.ResolvedBlueprintProgressionPolicy;
import com.gamergaming.taczweaponblueprints.resource.research.ResolvedBlueprintCraftingPolicy;
import com.gamergaming.taczweaponblueprints.research.tree.automatic.AutomaticWeaponPrerequisiteOverlay;
import com.gamergaming.taczweaponblueprints.research.tree.automatic.AutomaticWeaponPrerequisitePlan;

import net.minecraft.resources.ResourceLocation;

/** Builds a deterministic, server-authoritative, disclosure-filtered Journal. */
public final class BlueprintJournalBuilder {
    private BlueprintJournalBuilder() {
    }

    public static BlueprintJournalSnapshot build(
            Map<ResourceLocation, BlueprintData> catalog,
            BlueprintResearchSnapshot researchSnapshot,
            BlueprintProgressionConfigSnapshot config,
            IPlayerRecipeData playerData,
            Predicate<String> blockedPredicate) {
        return build(
                catalog,
                researchSnapshot,
                config,
                playerData,
                blockedPredicate,
                null);
    }

    public static BlueprintJournalSnapshot build(
            Map<ResourceLocation, BlueprintData> catalog,
            BlueprintResearchSnapshot researchSnapshot,
            BlueprintProgressionConfigSnapshot config,
            IPlayerRecipeData playerData,
            Predicate<String> blockedPredicate,
            AutomaticWeaponPrerequisitePlan automaticPrerequisites) {
        return build(
                catalog,
                researchSnapshot,
                config,
                playerData,
                blockedPredicate,
                ignored -> false,
                automaticPrerequisites,
                null);
    }

    public static BlueprintJournalSnapshot build(
            Map<ResourceLocation, BlueprintData> catalog,
            BlueprintResearchSnapshot researchSnapshot,
            BlueprintProgressionConfigSnapshot config,
            IPlayerRecipeData playerData,
            Predicate<String> blockedPredicate,
            Predicate<ResourceLocation> progressionExemptPredicate,
            AutomaticWeaponPrerequisitePlan automaticPrerequisites) {
        return build(
                catalog, researchSnapshot, config, playerData, blockedPredicate,
                progressionExemptPredicate, automaticPrerequisites, null);
    }

    public static BlueprintJournalSnapshot build(
            Map<ResourceLocation, BlueprintData> catalog,
            BlueprintResearchSnapshot researchSnapshot,
            BlueprintProgressionConfigSnapshot config,
            IPlayerRecipeData playerData,
            Predicate<String> blockedPredicate,
            Predicate<ResourceLocation> progressionExemptPredicate,
            AutomaticWeaponPrerequisitePlan automaticPrerequisites,
            Map<ResourceLocation, ResolvedBlueprintProgressionPolicy> progressionPolicies) {
        return build(
                catalog, researchSnapshot, config, playerData, blockedPredicate,
                progressionExemptPredicate, automaticPrerequisites,
                progressionPolicies, Map.of());
    }

    public static BlueprintJournalSnapshot build(
            Map<ResourceLocation, BlueprintData> catalog,
            BlueprintResearchSnapshot researchSnapshot,
            BlueprintProgressionConfigSnapshot config,
            IPlayerRecipeData playerData,
            Predicate<String> blockedPredicate,
            Predicate<ResourceLocation> progressionExemptPredicate,
            AutomaticWeaponPrerequisitePlan automaticPrerequisites,
            Map<ResourceLocation, ResolvedBlueprintProgressionPolicy> progressionPolicies,
            Map<ResourceLocation, ResolvedBlueprintCraftingPolicy> craftingPolicies) {
        return build(catalog, researchSnapshot, config, playerData,
                blockedPredicate, progressionExemptPredicate, automaticPrerequisites, progressionPolicies, craftingPolicies, null);
    }

    public static BlueprintJournalSnapshot build(
            Map<ResourceLocation, BlueprintData> catalog,
            BlueprintResearchSnapshot researchSnapshot,
            BlueprintProgressionConfigSnapshot config,
            IPlayerRecipeData playerData,
            Predicate<String> blockedPredicate,
            Predicate<ResourceLocation> progressionExemptPredicate,
            AutomaticWeaponPrerequisitePlan automaticPrerequisites,
            Map<ResourceLocation, ResolvedBlueprintProgressionPolicy> progressionPolicies,
            Map<ResourceLocation, ResolvedBlueprintCraftingPolicy> craftingPolicies,
            ResearchPathAuthority sharedAuthority) {
        if (catalog == null || researchSnapshot == null || config == null || playerData == null) {
            return BlueprintJournalSnapshot.EMPTY;
        }
        researchSnapshot = researchSnapshot.withDomainSettings(config.domainSettings());
        // A catalog-only preview has no assignment data. A live publication
        // with an empty assignment map cannot authorize any research.
        boolean checkAssignments = progressionPolicies != null || sharedAuthority != null;
        progressionPolicies = progressionPolicies == null ? Map.of() : Map.copyOf(progressionPolicies);
        craftingPolicies = craftingPolicies == null ? Map.of() : Map.copyOf(craftingPolicies);
        if (!config.blueprintsEnabled() || !config.journalEnabled()) {
            return BlueprintJournalSnapshot.EMPTY;
        }
        Predicate<String> blocked = blockedPredicate == null ? ignored -> false : blockedPredicate;
        Predicate<ResourceLocation> exempt = progressionExemptPredicate == null
                ? ignored -> false
                : progressionExemptPredicate;
        Map<ResourceLocation, ResourceLocation> entryPointReplacements =
                BlueprintResearchPolicyResolver.entryPointReplacements(
                        researchSnapshot,
                        catalog,
                        config.activeProfileId(),
                        blocked,
                        exempt);
        boolean automaticWeaponAuthority = researchSnapshot
                .usesAutomaticWeaponPlacement(config.activeProfileId());
        ResearchPathAuthority authority = sharedAuthority;
        if (authority == null) {
            authority = config.requireEarlierResearch() ? ResearchPathAuthority.authored()
                    : ResearchAuthorityResolver.resolve(researchSnapshot, config.activeProfileId(), catalog,
                            entryPointReplacements, exempt, null, automaticPrerequisites)
                            .forPurchases(config);
        }
        List<Map.Entry<ResourceLocation, BlueprintData>> sortedCatalog =
                new ArrayList<>(catalog.entrySet());
        sortedCatalog.sort(Map.Entry.comparingByKey(Comparator.comparing(ResourceLocation::toString)));

        var claimed = com.gamergaming.taczweaponblueprints.progression.project.ProjectAccess.claimed(
                researchSnapshot, config.activeProfileId(), catalog, blocked, exempt);
        Map<ResourceLocation, BlueprintResearchPolicy> structuralPolicies =
                new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, BlueprintData> catalogEntry : sortedCatalog) {
            ResourceLocation blueprintId = catalogEntry.getKey();
            if (exempt.test(blueprintId)) {
                continue;
            }
            BlueprintResearchPolicy datapackPolicy = BlueprintResearchPolicyResolver.resolve(
                    researchSnapshot,
                    catalog,
                    config.activeProfileId(),
                    blueprintId,
                    playerData,
                    blocked,
                    exempt);
            BlueprintResearchPolicy policy = config.applyForMember(datapackPolicy, null, claimed.contains(blueprintId));
            policy = AutomaticWeaponPrerequisiteOverlay.apply(
                    policy,
                    automaticPrerequisites,
                    playerData,
                    blocked,
                    config.maximumUndiscoveredVisibility().allowsServerSelection(),
                    catalog::containsKey,
                    exempt,
                    entryPointReplacements,
                    automaticWeaponAuthority
                            && catalogEntry.getValue().getKind() == BlueprintKind.GUN);
            structuralPolicies.put(blueprintId, policy);
        }
        ResearchProgressionConnectivity connectivity =
                new ResearchProgressionConnectivity(
                        playerData, structuralPolicies::get, exempt);

        List<BlueprintJournalEntry> entries = new ArrayList<>();
        Map<String, Integer> archivedFragments = null;
        int learned = 0;
        int discovered = 0;
        int researchable = 0;
        for (Map.Entry<ResourceLocation, BlueprintData> catalogEntry : sortedCatalog) {
            BlueprintResearchPolicy structuralPolicy =
                    structuralPolicies.get(catalogEntry.getKey());
            if (structuralPolicy == null) {
                continue;
            }
            BlueprintResearchPolicy policy = authority.targetOnly()
                    ? authority.purchasePolicy(structuralPolicy)
                    : structuralPolicy.withPrerequisitesSatisfied(connectivity.requirementsSatisfied(structuralPolicy));
            if (!policy.journalEnabled() || !policy.visibility().appearsInJournal() || policy.blocked()) {
                continue;
            }
            // An empty Journal needs no archive. A null snapshot means progress is unavailable.
            if (entries.isEmpty()) {
                archivedFragments = playerData.getArchivedBlueprintFragments();
            }
            var assignment = progressionPolicies.get(catalogEntry.getKey());
            if (policy.researchEnabled() && (claimed.contains(catalogEntry.getKey()) || !policy.treeEnabled() || (checkAssignments && assignment == null))) {
                // Keep disclosure, existing knowledge, recycling and crafting independent.
                policy = policy.withRuntimePolicy(policy.journalEnabled(), policy.visibility(), false,
                        policy.recyclingEnabled(), policy.allowUnlearnedRecycling(),
                        policy.creativeBypassesCost(), policy.pointCap());
            }
            BlueprintJournalEntry entry = BlueprintJournalEntry.create(
                    entries.size(),
                    catalogEntry.getValue(),
                    policy,
                    assignment,
                    craftingPolicies.get(catalogEntry.getKey()),
                    archivedFragmentCount(archivedFragments, catalogEntry.getKey()));
            entries.add(entry);
            learned += policy.learned() ? 1 : 0;
            discovered += policy.discovered() ? 1 : 0;
            researchable += policy.researchable() ? 1 : 0;
        }

        TreeSet<String> historyIds = new TreeSet<>(playerData.getDiscoveredBlueprints());
        historyIds.removeAll(catalog.keySet().stream().map(ResourceLocation::toString).toList());
        List<BlueprintJournalSnapshot.HistoryEntry> history = historyIds.stream()
                .map(ResourceLocation::tryParse)
                .filter(java.util.Objects::nonNull)
                .map(id -> new BlueprintJournalSnapshot.HistoryEntry(
                        id,
                        playerData.hasBlueprint(id.toString())))
                .toList();
        List<BlueprintJournalSnapshot.RecentUnlockBatch> recentUnlocks =
                playerData.getRecentUnlockBatches().stream()
                        .map(batch -> new BlueprintJournalSnapshot.RecentUnlockBatch(
                                batch.sequence(),
                                batch.source(),
                                ResourceLocation.tryParse(batch.targetBlueprintId()),
                                batch.memberBlueprintIds().stream()
                                        .map(ResourceLocation::tryParse)
                                        .filter(java.util.Objects::nonNull)
                                        .toList(),
                                batch.totalMemberCount()))
                        .toList();
        return new BlueprintJournalSnapshot(
                entries,
                history,
                recentUnlocks,
                playerData.getResearchPoints(),
                config.pointCap(),
                learned,
                discovered,
                researchable);
    }

    private static int archivedFragmentCount(
            Map<String, Integer> archived,
            ResourceLocation blueprintId) {
        if (archived == null) {
            return -1;
        }
        Integer count = archived.getOrDefault(blueprintId.toString(), 0);
        return count == null ? -1 : count;
    }
}
