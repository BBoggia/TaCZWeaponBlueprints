package com.gamergaming.taczweaponblueprints.resource.research;

import com.gamergaming.taczweaponblueprints.research.catalog.ResearchCatalogCompiler;
import com.gamergaming.taczweaponblueprints.research.catalog.ResearchCatalogInputs;
import com.gamergaming.taczweaponblueprints.research.catalog.ResearchCatalogPublication;
import com.gamergaming.taczweaponblueprints.research.catalog.ResearchNodeDefinition.Acquisition;
import com.gamergaming.taczweaponblueprints.research.catalog.UnlockKey;
import java.util.function.Supplier;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.gamergaming.taczweaponblueprints.TaCZWeaponBlueprints;
import com.gamergaming.taczweaponblueprints.init.ModConfigs;
import com.gamergaming.taczweaponblueprints.item.BlueprintData;
import com.gamergaming.taczweaponblueprints.progression.ResearchFeatureConfigSnapshot;
import com.gamergaming.taczweaponblueprints.progression.ResearchPolicyShapeSnapshot;
import com.gamergaming.taczweaponblueprints.progression.gate.ProgressionGateCondition;
import com.gamergaming.taczweaponblueprints.progression.gate.ProgressionGateRequirements;
import com.gamergaming.taczweaponblueprints.research.tree.automatic.tacz.AutomaticWeaponEvidenceManager;
import com.gamergaming.taczweaponblueprints.research.tree.automatic.tacz.AutomaticWeaponPlacementCandidateManager;
import com.gamergaming.taczweaponblueprints.resource.BlueprintDataManager;
import com.gamergaming.taczweaponblueprints.resource.PublicationRevision;

import net.minecraft.resources.ResourceLocation;

/** Owns the last valid atomic research-and-crafting policy publication. */
public final class BlueprintProgressionPolicyManager {
    private static final int MAX_FAILURE_MESSAGE_LENGTH = 512;
    public static final BlueprintProgressionPolicyManager INSTANCE =
            new BlueprintProgressionPolicyManager();

    private long lastPublishedRevision;
    private volatile IndexedPolicy current = IndexedPolicy.EMPTY;
    private volatile Optional<String> lastFailure = Optional.empty();
    private volatile Optional<RebuildKey> lastFailedKey = Optional.empty();

    BlueprintProgressionPolicyManager() {
    }

    public synchronized boolean rebuild(
            BlueprintResearchSnapshot research,
            long researchRevision,
            Map<ResourceLocation, BlueprintData> catalog,
            long catalogRevision,
            AutomaticWeaponPlacementCandidateManager.Publication automatic,
            AutomaticWeaponEvidenceManager.Publication evidence,
            BlueprintAmmoAssociationManager.Publication associations,
            ResearchFeatureConfigSnapshot config) {
        return rebuild(research, researchRevision, catalog, catalogRevision, automatic, evidence, associations, config, null);
    }

    public synchronized boolean rebuild(
            BlueprintResearchSnapshot research,
            long researchRevision,
            Map<ResourceLocation, BlueprintData> catalog,
            long catalogRevision,
            AutomaticWeaponPlacementCandidateManager.Publication automatic,
            AutomaticWeaponEvidenceManager.Publication evidence,
            BlueprintAmmoAssociationManager.Publication associations,
            ResearchFeatureConfigSnapshot config, Supplier<ResearchCatalogInputs> catalogInputs) {
        if (research == null || catalog == null || automatic == null
                || evidence == null || associations == null || config == null) {
            throw new IllegalArgumentException("progression policy manager inputs cannot be null");
        }
        RebuildKey key = new RebuildKey(
                catalogRevision,
                researchRevision,
                automatic.revision(),
                automatic.health().state().name(),
                evidence.revision(),
                evidence.state().name(),
                associations.revision(),
                associations.state().name(),
                config.policyShape());
        if (lastFailedKey.filter(key::equals).isPresent()) {
            return false;
        }
        try {
            Map<ResourceLocation, com.gamergaming.taczweaponblueprints.research.tree.automatic.tacz
                    .AutomaticWeaponPlacementCandidateSnapshot> automaticSnapshots =
                    research.automaticPlacementProfiles().isEmpty()
                            ? Map.of()
                            : automatic.catalogRevision() == catalogRevision
                                    && automatic.researchRevision() == researchRevision
                                    && automatic.health().state()
                                            == AutomaticWeaponPlacementCandidateManager.PublicationState.READY
                                            ? automatic.snapshotsByTree()
                                            : throwUnavailableAutomatic();
            BlueprintProgressionPolicySnapshot snapshot = BlueprintProgressionPolicyResolver.resolve(
                    research,
                    catalog,
                    catalogRevision,
                    researchRevision,
                    automaticSnapshots,
                    config);
            BlueprintCraftingPolicySnapshot craftingSnapshot =
                    BlueprintCraftingPolicyResolver.resolve(
                            research,
                            catalog,
                            catalogRevision,
                            researchRevision,
                            automatic.revision(),
                            automaticSnapshots,
                            evidence,
                            associations,
                            config);
            validateAggregateCoverage(
                    research, catalog, snapshot, craftingSnapshot);
            Publication publication = new Publication(
                    snapshot,
                    craftingSnapshot,
                    Optional.of(config.policyShape()),
                    automatic.revision(),
                    evidence.revision(),
                    associations.revision(),
                    PublicationRevision.next(lastPublishedRevision));
            if (catalogInputs == null && !research.definitions().isEmpty()) {
                throw new IllegalArgumentException("Research definitions require catalog inputs");
            }
            var inputs = Optional.ofNullable(catalogInputs)
                    .map(source -> java.util.Objects.requireNonNull(source.get(), "Missing research catalog inputs"));
            var resolved = inputs.map(source -> ResearchCatalogCompiler.compile(
                    publication.revision(), research, catalog, snapshot, automatic, source, current.catalog()));
            var prior = current.catalog();
            current = new IndexedPolicy(publication, config, advancementIds(snapshot, craftingSnapshot), resolved);
            resolved.ifPresent(next -> {
                var before = prior.map(ResearchCatalogPublication::managed).orElse(Map.of());
                var added = new java.util.TreeSet<>(next.managed().keySet());
                added.removeAll(before.keySet());
                var removed = new java.util.TreeSet<>(before.keySet());
                removed.removeAll(next.managed().keySet());
                if (!added.isEmpty() || !removed.isEmpty())
                    TaCZWeaponBlueprints.LOGGER.info("Managed recipes added {} {} and removed {} {} (first 16 each)",
                            added.size(), added.stream().limit(16).toList(), removed.size(), removed.stream().limit(16).toList());
            });
            lastPublishedRevision = publication.revision();
            resolved.ifPresent(value -> value.unavailable().forEach((unlock, reason) ->
                    TaCZWeaponBlueprints.LOGGER.warn("Research permission {} unavailable. {}", unlock, reason)));
            if (!research.definitions().isEmpty()) {
                resolved.flatMap(ResearchCatalogPublication::active).ifPresent(graph -> {
                    var settings = inputs.orElseThrow().config();
                    boolean capped = !settings.maximumUndiscoveredVisibility().revealsExactPolicy();
                    boolean warned = false;
                    for (var node : graph.nodes().values()) {
                        if (node.definition().isEmpty() || !node.available()) continue;
                        var def = node.definition().orElseThrow();
                        if (capped && !warned && def.grants().stream().anyMatch(g ->
                                g.key().type() == UnlockKey.Type.BLUEPRINT
                                && (!settings.discoveryTrackingEnabled() || def.acquisitionOf(g.key()) == Acquisition.RESEARCH_ONLY))) {
                            TaCZWeaponBlueprints.LOGGER.warn("Projects in {} may be unreachable with limited blueprint visibility. "
                                    + "Provide discovery for every reward or use Full Details.", graph.profile());
                            warned = true;
                        }
                        if (def.grants().stream().anyMatch(g -> def.acquisitionOf(g.key())
                                == Acquisition.BLUEPRINT_ONLY))
                            TaCZWeaponBlueprints.LOGGER.warn("Verify an independent source for Blueprint Only rewards in {}", node.identity());
                        if (!def.options().free() && node.cost().points() == 0 && node.cost().ingredients().isEmpty())
                            TaCZWeaponBlueprints.LOGGER.warn("No active research cost for {}. Check cost channels or select free.", node.identity());
                    }
                });
                TaCZWeaponBlueprints.LOGGER.info("Compiled research catalog at revision {} with {} explicit nodes and {} permission definitions",
                        publication.revision(), research.definitions().projects().size(), research.definitions().unlocks().size());
            }
            lastFailure = Optional.empty();
            lastFailedKey = Optional.empty();
            int included = snapshot.diagnosticsByProfile().values().stream()
                    .mapToInt(BlueprintProgressionPolicySnapshot.ProfileDiagnostics::includedCount)
                    .sum();
            int review = snapshot.diagnosticsByProfile().values().stream()
                    .mapToInt(BlueprintProgressionPolicySnapshot.ProfileDiagnostics::reviewFallbackCount)
                    .sum();
            int craftingAssignments = craftingSnapshot.diagnosticsByProfile().values().stream()
                    .mapToInt(BlueprintCraftingPolicySnapshot.ProfileDiagnostics::assignedCount)
                    .sum();
            TaCZWeaponBlueprints.LOGGER.info(
                    "Published blueprint progression policy revision {} for {} profiles: "
                            + "{} research entries, {} crafting assignments, and {} review fallbacks",
                    publication.revision(),
                    snapshot.policiesByProfile().size(),
                    included,
                    craftingAssignments,
                    review);
            return true;
        } catch (RuntimeException exception) {
            String message = boundedMessage(exception);
            lastFailure = Optional.of(message);
            lastFailedKey = Optional.of(key);
            TaCZWeaponBlueprints.LOGGER.error(
                    "Unable to publish blueprint progression policy; preserving valid revision {}: {}",
                    current.policy().revision(),
                    message,
                    exception);
            return false;
        }
    }

    private static <T> T throwUnavailableAutomatic() {
        throw new IllegalStateException("automatic placement publication is not ready for progression tiers");
    }

    private static void validateAggregateCoverage(
            BlueprintResearchSnapshot research,
            Map<ResourceLocation, BlueprintData> catalog,
            BlueprintProgressionPolicySnapshot progression,
            BlueprintCraftingPolicySnapshot crafting) {
        if (!progression.matches(crafting.catalogRevision(), crafting.researchRevision())
                || !progression.policiesByProfile().keySet().equals(research.profiles().keySet())
                || !crafting.policiesByProfile().keySet().equals(research.profiles().keySet())
                || !crafting.catalogBlueprintIds().equals(catalog.keySet())) {
            throw new IllegalStateException(
                    "aggregate research and crafting policy coverage is inconsistent");
        }
        for (ResourceLocation profileId : research.profiles().keySet()) {
            java.util.Set<ResourceLocation> researchCoverage = new java.util.HashSet<>(
                    progression.policiesByProfile().get(profileId).keySet());
            researchCoverage.addAll(
                    progression.omissionsByProfile().get(profileId).keySet());
            if (!researchCoverage.equals(crafting.catalogBlueprintIds())) {
                throw new IllegalStateException(
                        "research policy does not account for the complete catalog in profile "
                                + profileId);
            }
        }
    }

    private static Map<ResourceLocation, Set<ResourceLocation>> advancementIds(
            BlueprintProgressionPolicySnapshot research, BlueprintCraftingPolicySnapshot crafting) {
        Map<ResourceLocation, Set<ResourceLocation>> byProfile = new HashMap<>();
        research.policiesByProfile().forEach((profile, entries) -> {
            Set<ResourceLocation> ids = new HashSet<>();
            entries.values().forEach(entry -> collectAdvancements(entry.gates(), ids));
            crafting.policiesByProfile().get(profile).values()
                    .forEach(entry -> collectAdvancements(entry.gates(), ids));
            byProfile.put(profile, Set.copyOf(ids));
        });
        return Map.copyOf(byProfile);
    }

    private static void collectAdvancements(ProgressionGateRequirements gates, Set<ResourceLocation> ids) {
        for (var group : gates.allOf()) {
            for (var condition : group.anyOf()) {
                if (condition instanceof ProgressionGateCondition.Advancement advancement) {
                    ids.add(advancement.advancementId());
                }
            }
        }
    }

    public boolean advancementMayAffectProgression(ResourceLocation advancement) {
        return needsAdvancementRefresh(
                ModConfigs.BLUEPRINT.progressionSnapshot().activeProfileId(), advancement,
                BlueprintDataManager.SERVER.catalogRevision(),
                BlueprintResearchDataManager.INSTANCE.publication().revision(),
                AutomaticWeaponPlacementCandidateManager.INSTANCE.publication().revision(),
                AutomaticWeaponEvidenceManager.INSTANCE.publication(),
                BlueprintAmmoAssociationManager.INSTANCE.publication(),
                ModConfigs.BLUEPRINT.researchFeatureSnapshot());
    }

    boolean needsAdvancementRefresh(ResourceLocation profile, ResourceLocation advancement,
            long catalog, long research, long automatic, AutomaticWeaponEvidenceManager.Publication evidence,
            BlueprintAmmoAssociationManager.Publication associations, ResearchFeatureConfigSnapshot liveConfig) {
        IndexedPolicy indexed = current;
        Publication policy = indexed.policy();
        Set<ResourceLocation> ids = indexed.advancementIds().get(profile);
        // Missing coverage or changed inputs require the ordinary full refresh.
        return lastFailure.isPresent() || ids == null || ids.contains(advancement)
                || !policy.snapshot().matches(catalog, research)
                || policy.automaticRevision() != automatic
                || policy.evidenceRevision() != evidence.revision()
                || !evidence.readyForCatalogRevision(catalog)
                || policy.ammoAssociationRevision() != associations.revision()
                || associations.catalogRevision() != catalog
                || associations.state() != BlueprintAmmoAssociationManager.PublicationState.READY
                || (indexed.config() != liveConfig
                        && !acceptEquivalentConfig(indexed, liveConfig));
    }

    // A settings update may replace the config snapshot without rebuilding this policy.
    // Check equivalence once so later events keep their constant-time lookup.
    private synchronized boolean acceptEquivalentConfig(
            IndexedPolicy indexed, ResearchFeatureConfigSnapshot liveConfig) {
        if (current != indexed || !indexed.policy().policyShape().orElseThrow().equals(liveConfig.policyShape())) {
            return false;
        }
        current = new IndexedPolicy(indexed.policy(), liveConfig, indexed.advancementIds(), indexed.catalog());
        return true;
    }

    private record IndexedPolicy(Publication policy, ResearchFeatureConfigSnapshot config,
            Map<ResourceLocation, Set<ResourceLocation>> advancementIds, Optional<ResearchCatalogPublication> catalog) {
        private static final IndexedPolicy EMPTY = new IndexedPolicy(Publication.EMPTY, null, Map.of(), Optional.empty());
    }

    /** Never pair a stale policy handle with a newer graph or expose live bindings after a failed rebuild. */
    public Optional<ResearchCatalogPublication> catalogFor(Publication expected) {
        var indexed = current;
        return indexed.policy() == expected && lastFailure.isEmpty() ? indexed.catalog() : Optional.empty();
    }

    /** Retain the restricted IDs during recovery. A failed publication cannot authorize a craft. */
    public Optional<ResearchCatalogPublication> gridRestrictions() {
        return current.catalog().filter(catalog -> !catalog.grid().isEmpty());
    }

    public Publication publication() {
        return current.policy();
    }

    public Optional<String> lastFailure() {
        return lastFailure;
    }

    /** A later reload listener can still reject a provisional permission meaning. */
    public synchronized Runnable captureRollback() {
        IndexedPolicy committed = current;
        return () -> restore(committed);
    }

    private synchronized void restore(IndexedPolicy committed) {
        current = committed;
        // Retain the last generation number. Recovery rechecks outputs against live recipes.
        lastFailure = Optional.of("Revalidating research after an aborted reload");
        lastFailedKey = Optional.empty();
    }

    public synchronized void clear() {
        lastPublishedRevision = 0L;
        current = IndexedPolicy.EMPTY;
        lastFailure = Optional.empty();
        lastFailedKey = Optional.empty();
    }

    private static String boundedMessage(RuntimeException exception) {
        String value = exception.getMessage();
        if (value == null || value.isBlank()) {
            value = exception.getClass().getSimpleName();
        }
        value = value.replaceAll("\\s+", " ").trim();
        return value.length() <= MAX_FAILURE_MESSAGE_LENGTH
                ? value
                : value.substring(0, MAX_FAILURE_MESSAGE_LENGTH - 3) + "...";
    }

    public record Publication(
            BlueprintProgressionPolicySnapshot snapshot,
            BlueprintCraftingPolicySnapshot craftingSnapshot,
            Optional<ResearchPolicyShapeSnapshot> policyShape,
            long automaticRevision,
            long evidenceRevision,
            long ammoAssociationRevision,
            long revision) {
        private static final Publication EMPTY = new Publication(
                BlueprintProgressionPolicySnapshot.EMPTY,
                BlueprintCraftingPolicySnapshot.EMPTY,
                Optional.empty(),
                0L,
                0L,
                0L,
                0L);

        public Publication {
            policyShape = policyShape == null ? Optional.empty() : policyShape;
            if (snapshot == null || craftingSnapshot == null
                    || automaticRevision < 0L || evidenceRevision < 0L
                    || ammoAssociationRevision < 0L || revision < 0L
                    || (revision == 0L) != (snapshot == BlueprintProgressionPolicySnapshot.EMPTY)
                    || (revision == 0L) != (craftingSnapshot == BlueprintCraftingPolicySnapshot.EMPTY)
                    || (revision == 0L) != policyShape.isEmpty()
                    || revision == 0L
                            && (automaticRevision != 0L || evidenceRevision != 0L
                                    || ammoAssociationRevision != 0L)
                    || revision > 0L
                            && (evidenceRevision == 0L || ammoAssociationRevision == 0L)
                    || revision > 0L
                            && (!craftingSnapshot.matches(
                                    snapshot.catalogRevision(),
                                    snapshot.researchRevision(),
                                    automaticRevision)
                                    || !snapshot.policiesByProfile().keySet().equals(
                                            craftingSnapshot.policiesByProfile().keySet()))) {
                throw new IllegalArgumentException("progression policy publication is invalid");
            }
            if (revision > 0L) {
                for (ResourceLocation profileId : snapshot.policiesByProfile().keySet()) {
                    java.util.Set<ResourceLocation> coverage = new java.util.HashSet<>(
                            snapshot.policiesByProfile().get(profileId).keySet());
                    coverage.addAll(snapshot.omissionsByProfile().get(profileId).keySet());
                    if (!coverage.equals(craftingSnapshot.catalogBlueprintIds())) {
                        throw new IllegalArgumentException(
                                "published research and crafting catalog coverage differs");
                    }
                }
            }
        }

        public RevisionIdentity identity() {
            if (revision == 0L) {
                throw new IllegalStateException(
                        "empty policy publication has no active revision identity");
            }
            return new RevisionIdentity(
                    snapshot.catalogRevision(),
                    snapshot.researchRevision(),
                    automaticRevision,
                    evidenceRevision,
                    ammoAssociationRevision,
                    policyShape.orElseThrow(),
                    revision);
        }
    }

    /** Revision fingerprint shared by every policy map in one access context. */
    public record RevisionIdentity(
            long catalogRevision,
            long researchRevision,
            long automaticRevision,
            long evidenceRevision,
            long ammoAssociationRevision,
            ResearchPolicyShapeSnapshot policyShape,
            long publicationRevision) {
        public RevisionIdentity {
            if (catalogRevision <= 0L || researchRevision <= 0L
                    || automaticRevision < 0L || evidenceRevision <= 0L
                    || ammoAssociationRevision <= 0L || policyShape == null
                    || publicationRevision <= 0L) {
                throw new IllegalArgumentException(
                        "policy revision identity is invalid");
            }
        }
    }

    private record RebuildKey(
            long catalogRevision,
            long researchRevision,
            long automaticRevision,
            String automaticState,
            long evidenceRevision,
            String evidenceState,
            long ammoAssociationRevision,
            String ammoAssociationState,
            ResearchPolicyShapeSnapshot policyShape) {
        private RebuildKey {
            if (catalogRevision < 0L || researchRevision < 0L
                    || automaticRevision < 0L || automaticState == null
                    || evidenceRevision < 0L || evidenceState == null
                    || ammoAssociationRevision < 0L || ammoAssociationState == null
                    || policyShape == null) {
                throw new IllegalArgumentException("progression rebuild key is invalid");
            }
        }
    }
}
