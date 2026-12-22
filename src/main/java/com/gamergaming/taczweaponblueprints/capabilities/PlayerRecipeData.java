package com.gamergaming.taczweaponblueprints.capabilities;

import com.gamergaming.taczweaponblueprints.progression.project.ProjectKnowledge;
import java.util.Collection;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import com.gamergaming.taczweaponblueprints.progression.analyzer.AnalysisFragmentCounts;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

public class PlayerRecipeData implements IPlayerRecipeData {
    /** @deprecated Use {@link PlayerProgressionLimits#MAX_RESOURCE_ID_LENGTH}. */
    @Deprecated
    public static final int MAX_RESOURCE_ID_LENGTH = PlayerProgressionLimits.MAX_RESOURCE_ID_LENGTH;

    private ProjectKnowledge projects = ProjectKnowledge.EMPTY;

    @Override public synchronized ProjectKnowledge projects() { return projects; }
    @Override public synchronized boolean replaceProjects(ProjectKnowledge state) {
        projects = java.util.Objects.requireNonNull(state);
        return true;
    }

    private static final String DATA_VERSION_TAG = "DataVersion";
    private static final String PENDING_RECIPES_TAG = "PendingLegacyRecipes";
    private static final String RECIPES_TAG = "Recipes";
    private static final String BLUEPRINTS_TAG = "Blueprints";
    private static final String DISCOVERED_BLUEPRINTS_TAG = "DiscoveredBlueprints";
    private static final String RESEARCH_POINTS_TAG = "ResearchPoints";
    private static final String RESEARCH_POINT_AWARDS_TAG = "ResearchPointAwards";
    private static final String RECENT_UNLOCKS_TAG = "RecentUnlocks";
    private static final String RECENT_UNLOCK_SEQUENCE_TAG = "RecentUnlockSequence";
    private static final String ARCHIVED_FRAGMENTS_TAG = "ArchivedBlueprintFragments";
    private static final String PROGRESSION_CRITERIA_TAG = "ProgressionCriteria";
    private static final String PROGRESS_ID_TAG = "Id";
    private static final String PROGRESS_VALUE_TAG = "Value";
    private static final String SEQUENCE_TAG = "Sequence";
    private static final String SOURCE_TAG = "Source";
    private static final String TARGET_TAG = "Target";
    private static final String MEMBERS_TAG = "Members";
    private static final String TOTAL_MEMBERS_TAG = "TotalMembers";

    private final Set<String> pendingLegacyRecipes = new LinkedHashSet<>();
    private final Set<String> learnedRecipes = new LinkedHashSet<>();
    private final Set<String> learnedBlueprints = new LinkedHashSet<>();
    private final Set<String> discoveredBlueprints = new LinkedHashSet<>();
    private final ResearchPointAwardLedger researchPointAwardLedger =
            new ResearchPointAwardLedger();
    private final List<RecentBlueprintUnlockBatch> recentUnlockBatches = new ArrayList<>();
    private final Map<String, Integer> archivedBlueprintFragments = new TreeMap<>();
    private final Map<String, AnalysisFragmentCounts> archivedAnalysisFragments = new TreeMap<>();
    private final Map<String, Integer> progressionCriteria = new TreeMap<>();
    private int researchPoints;
    private long recentUnlockSequence;

    /**
     * Creates a detached, progression-free copy of the RP balance and award
     * ledger for sequential, non-mutating transaction simulation.
     */
    public static PlayerRecipeData copyResearchPointState(IPlayerRecipeData source) {
        if (source == null
                || source.getResearchPoints() < 0
                || source.getResearchPoints() > PlayerProgressionLimits.MAX_RESEARCH_POINTS
                || source.getResearchPointAwardLedger() == null) {
            return null;
        }
        PlayerRecipeData copy = new PlayerRecipeData();
        copy.researchPoints = source.getResearchPoints();
        copy.researchPointAwardLedger.replaceWith(source.getResearchPointAwardLedger());
        return copy;
    }

    @Override
    public Set<String> getLearnedRecipes() {
        return Collections.unmodifiableSet(learnedRecipes);
    }

    @Override
    public Set<String> getLearnedBlueprints() {
        return Collections.unmodifiableSet(learnedBlueprints);
    }

    @Override
    public Set<String> getDiscoveredBlueprints() {
        return Collections.unmodifiableSet(discoveredBlueprints);
    }

    @Override
    public int getResearchPoints() {
        return researchPoints;
    }

    @Override
    public ResearchPointAwardLedger getResearchPointAwardLedger() {
        return researchPointAwardLedger;
    }

    @Override
    public List<RecentBlueprintUnlockBatch> getRecentUnlockBatches() {
        return List.copyOf(recentUnlockBatches);
    }

    @Override
    public synchronized Map<String, Integer> getArchivedBlueprintFragments() {
        return Collections.unmodifiableMap(new TreeMap<>(archivedBlueprintFragments));
    }

    @Override
    public synchronized Map<String, AnalysisFragmentCounts> getArchivedAnalysisFragments() {
        return Collections.unmodifiableMap(new TreeMap<>(archivedAnalysisFragments));
    }

    private boolean hasFragmentRoom(String id) {
        if (archivedBlueprintFragments.containsKey(id) || archivedAnalysisFragments.containsKey(id)) return true;
        var targets = new TreeSet<>(archivedBlueprintFragments.keySet()); targets.addAll(archivedAnalysisFragments.keySet());
        return targets.size() < PlayerProgressionLimits.MAX_FRAGMENT_TARGETS;
    }

    @Override
    public synchronized PlayerProgressValueMutation.Status applyAnalysisFragmentMutation(AnalysisFragmentMutation request) {
        if (request == null) throw new IllegalArgumentException("analysis mutation cannot be null");
        String id = normalizeResourceId(request.target());
        if (id == null || !id.equals(request.target())) return PlayerProgressValueMutation.Status.INVALID_IDENTITY;
        var current = archivedAnalysisFragments.getOrDefault(id, AnalysisFragmentCounts.EMPTY);
        if (!current.equals(request.expected())) return PlayerProgressValueMutation.Status.STALE;
        if (request.resulting().total() > 0 && (!hasFragmentRoom(id)
                || (long) archivedBlueprintFragments.getOrDefault(id, 0) + request.resulting().total() > PlayerProgressionLimits.MAX_PROGRESS_VALUE)) {
            return PlayerProgressValueMutation.Status.CAPACITY_REACHED;
        }
        if (current.equals(request.resulting())) return PlayerProgressValueMutation.Status.UNCHANGED;
        if (request.operation() == PlayerProgressValueMutation.Operation.PREFLIGHT) return PlayerProgressValueMutation.Status.READY;
        if (request.resulting().total() == 0) archivedAnalysisFragments.remove(id);
        else archivedAnalysisFragments.put(id, request.resulting());
        return request.operation() == PlayerProgressValueMutation.Operation.ROLLBACK
                ? PlayerProgressValueMutation.Status.ROLLED_BACK : PlayerProgressValueMutation.Status.APPLIED;
    }

    @Override
    public synchronized boolean clearArchivedAnalysisFragments() {
        boolean changed = !archivedAnalysisFragments.isEmpty(); archivedAnalysisFragments.clear(); return changed;
    }

    @Override
    public synchronized Map<String, Integer> getProgressionCriteria() {
        return Collections.unmodifiableMap(new TreeMap<>(progressionCriteria));
    }

    @Override
    public synchronized PlayerProgressValueMutation.Result applyArchivedFragmentMutation(
            PlayerProgressValueMutation.Request request) {
        if (request == null) throw new IllegalArgumentException("fragment mutation cannot be null");
        String id = normalizeResourceId(request.progressId());
        if (id != null && request.resultingValue() > request.expectedValue()
                && ((long) request.resultingValue() + archivedAnalysisFragments.getOrDefault(id, AnalysisFragmentCounts.EMPTY).total()
                        > PlayerProgressionLimits.MAX_PROGRESS_VALUE
                    || !hasFragmentRoom(id))) {
            return PlayerProgressValueMutation.Result.rejected(PlayerProgressValueMutation.Status.CAPACITY_REACHED,
                    request, archivedBlueprintFragments.getOrDefault(id, 0));
        }
        return applyProgressMutation(
                archivedBlueprintFragments,
                PlayerProgressionLimits.MAX_FRAGMENT_TARGETS,
                request);
    }

    @Override
    public synchronized PlayerProgressValueMutation.Result applyProgressionCriterionMutation(
            PlayerProgressValueMutation.Request request) {
        return applyProgressMutation(
                progressionCriteria,
                PlayerProgressionLimits.MAX_PROGRESSION_CRITERIA,
                request);
    }

    @Override
    public synchronized boolean replaceSupplementalProgression(
            Map<String, Integer> archivedFragments,
            Map<String, Integer> criteria) {
        return replaceSupplementalProgression(archivedFragments, criteria, archivedAnalysisFragments);
    }

    @Override
    public synchronized boolean replaceSupplementalProgression(Map<String, Integer> archivedFragments,
            Map<String, Integer> criteria, Map<String, AnalysisFragmentCounts> analysis) {
        Map<String, AnalysisFragmentCounts> analysisSnapshot;
        try { analysisSnapshot = AnalysisFragmentCounts.snapshot(analysis); }
        catch (IllegalArgumentException exception) { return false; }
        Map<String, Integer> fragmentSnapshot = normalizedProgressSnapshot(
                archivedFragments,
                PlayerProgressionLimits.MAX_FRAGMENT_TARGETS);
        Map<String, Integer> criterionSnapshot = normalizedProgressSnapshot(
                criteria,
                PlayerProgressionLimits.MAX_PROGRESSION_CRITERIA);
        if (fragmentSnapshot == null || criterionSnapshot == null || !AnalysisFragmentCounts.fitsTogether(fragmentSnapshot, analysisSnapshot)) {
            return false;
        }
        archivedBlueprintFragments.clear();
        archivedBlueprintFragments.putAll(fragmentSnapshot);
        progressionCriteria.clear();
        progressionCriteria.putAll(criterionSnapshot);
        archivedAnalysisFragments.clear(); archivedAnalysisFragments.putAll(analysisSnapshot);
        return true;
    }

    @Override
    public synchronized boolean clearArchivedBlueprintFragments() {
        boolean changed = !archivedBlueprintFragments.isEmpty();
        archivedBlueprintFragments.clear();
        return changed;
    }

    @Override
    public synchronized boolean clearProgressionCriteria() {
        boolean changed = !progressionCriteria.isEmpty();
        progressionCriteria.clear();
        return changed;
    }

    @Override
    public synchronized BlueprintLearningMutation.Result applyBlueprintLearning(
            BlueprintLearningMutation.Request request) {
        if (request == null) {
            throw new IllegalArgumentException(
                    "blueprint learning request cannot be null");
        }
        String blueprintId = normalizeResourceId(request.blueprintId());
        String recipeId = normalizeResourceId(request.legacyRecipeId());
        if (blueprintId == null || recipeId == null) {
            return BlueprintLearningMutation.Result.unchanged(
                    BlueprintLearningMutation.Status.INVALID_IDENTITY,
                    request.operation());
        }

        boolean learnedChanged = !learnedBlueprints.contains(blueprintId);
        boolean discoveredChanged = !discoveredBlueprints.contains(blueprintId);
        boolean recipeChanged = !learnedRecipes.contains(recipeId);
        if (!learnedChanged && !discoveredChanged && !recipeChanged) {
            return BlueprintLearningMutation.Result.unchanged(
                    BlueprintLearningMutation.Status.ALREADY_LEARNED,
                    request.operation());
        }
        if ((learnedChanged
                && learnedBlueprints.size()
                        >= PlayerProgressionLimits.MAX_IDS_PER_COLLECTION)
                || (discoveredChanged
                && discoveredBlueprints.size()
                        >= PlayerProgressionLimits.MAX_IDS_PER_COLLECTION)
                || (recipeChanged
                && learnedRecipes.size()
                        >= PlayerProgressionLimits.MAX_IDS_PER_COLLECTION)) {
            return BlueprintLearningMutation.Result.unchanged(
                    BlueprintLearningMutation.Status.CAPACITY_REACHED,
                    request.operation());
        }

        if (request.operation() == BlueprintLearningMutation.Operation.PREFLIGHT) {
            return BlueprintLearningMutation.Result.ready(
                    learnedChanged,
                    discoveredChanged,
                    recipeChanged);
        }

        // Every rejecting condition is resolved above. Roll back any
        // unexpected unchecked collection failure before exposing a result.
        boolean discoveryAdded = false;
        boolean recipeAdded = false;
        boolean learnedAdded = false;
        try {
            if (discoveredChanged) {
                discoveryAdded = discoveredBlueprints.add(blueprintId);
            }
            if (recipeChanged) {
                recipeAdded = learnedRecipes.add(recipeId);
            }
            if (learnedChanged) {
                learnedAdded = learnedBlueprints.add(blueprintId);
            }
            if (discoveryAdded != discoveredChanged
                    || recipeAdded != recipeChanged
                    || learnedAdded != learnedChanged) {
                throw new IllegalStateException(
                        "blueprint progression changed during atomic learning");
            }
        } catch (RuntimeException exception) {
            if (learnedAdded) {
                learnedBlueprints.remove(blueprintId);
            }
            if (recipeAdded) {
                learnedRecipes.remove(recipeId);
            }
            if (discoveryAdded) {
                discoveredBlueprints.remove(blueprintId);
            }
            throw exception;
        }
        pendingLegacyRecipes.remove(recipeId);
        return BlueprintLearningMutation.Result.applied(
                learnedChanged,
                discoveredChanged,
                recipeChanged);
    }

    @Override
    public boolean addRecipe(String recipeId) {
        String normalizedId = normalizeResourceId(recipeId);
        if (!addBounded(learnedRecipes, normalizedId)) return false;
        pendingLegacyRecipes.add(normalizedId);
        return true;
    }

    @Override
    public Set<String> pendingLegacyRecipes() {
        return Collections.unmodifiableSet(pendingLegacyRecipes);
    }

    @Override
    public void finishLegacyMigration(String recipeId) {
        pendingLegacyRecipes.remove(recipeId);
    }

    @Override
    public boolean addBlueprint(String blueprintId) {
        String normalizedId = normalizeResourceId(blueprintId);
        if (normalizedId == null || learnedBlueprints.contains(normalizedId)) {
            return false;
        }
        if (learnedBlueprints.size() >= PlayerProgressionLimits.MAX_IDS_PER_COLLECTION) {
            return false;
        }
        if (!discoveredBlueprints.contains(normalizedId)
                && discoveredBlueprints.size() >= PlayerProgressionLimits.MAX_IDS_PER_COLLECTION) {
            return false;
        }
        discoveredBlueprints.add(normalizedId);
        learnedBlueprints.add(normalizedId);
        return true;
    }

    @Override
    public boolean discoverBlueprint(String blueprintId) {
        return addBounded(discoveredBlueprints, normalizeResourceId(blueprintId));
    }

    @Override
    public boolean removeRecipe(String recipeId) {
        String normalizedId = normalizeResourceId(recipeId);
        pendingLegacyRecipes.remove(normalizedId);
        return normalizedId != null && learnedRecipes.remove(normalizedId);
    }

    @Override
    public boolean hasRecipe(String recipeId) {
        return containsResourceId(learnedRecipes, recipeId);
    }

    @Override
    public boolean hasBlueprint(String blueprintId) {
        return containsResourceId(learnedBlueprints, blueprintId);
    }

    @Override
    public boolean hasDiscoveredBlueprint(String blueprintId) {
        return containsResourceId(discoveredBlueprints, blueprintId);
    }

    @Override
    public boolean setResearchPoints(int points) {
        if (points < 0 || points > PlayerProgressionLimits.MAX_RESEARCH_POINTS) {
            return false;
        }
        researchPoints = points;
        return true;
    }

    @Override
    public boolean addResearchPoints(int amount, int pointCap) {
        return applyResearchPointTransaction(
                amount, pointCap, ResearchPointAwardLedger.Mutation.empty());
    }

    @Override
    public boolean applyResearchPointTransaction(
            int amount,
            int pointCap,
            ResearchPointAwardLedger.Mutation ledgerMutation) {
        if (amount < 0
                || pointCap < 0
                || pointCap > PlayerProgressionLimits.MAX_RESEARCH_POINTS
                || (amount > 0 && researchPoints > pointCap - amount)
                || ledgerMutation == null) {
            return false;
        }
        if (!researchPointAwardLedger.apply(ledgerMutation)) {
            return false;
        }
        researchPoints += amount;
        return true;
    }

    @Override
    public boolean spendResearchPoints(int amount) {
        if (amount < 0 || amount > researchPoints) {
            return false;
        }
        researchPoints -= amount;
        return true;
    }

    @Override
    public void clearResearchPointAwardLedger() {
        researchPointAwardLedger.clear();
    }

    @Override
    public synchronized boolean recordRecentUnlockBatch(
            RecentBlueprintUnlockBatch.Source source,
            String targetBlueprintId,
            Collection<String> memberBlueprintIds) {
        String target = normalizeResourceId(targetBlueprintId);
        if (source == null || target == null || memberBlueprintIds == null
                || memberBlueprintIds.isEmpty()
                || memberBlueprintIds.size() > PlayerProgressionLimits.MAX_IDS_PER_COLLECTION) {
            return false;
        }
        LinkedHashSet<String> normalizedMembers = new LinkedHashSet<>();
        for (String member : memberBlueprintIds) {
            String normalized = normalizeResourceId(member);
            if (normalized == null) {
                return false;
            }
            normalizedMembers.add(normalized);
        }
        if (!normalizedMembers.contains(target)) {
            return false;
        }
        int totalMembers = normalizedMembers.size();
        List<String> retained = new ArrayList<>(
                Math.min(totalMembers, PlayerProgressionLimits.MAX_RECENT_UNLOCK_MEMBERS_PER_BATCH));
        for (String member : normalizedMembers) {
            if (retained.size()
                    >= PlayerProgressionLimits.MAX_RECENT_UNLOCK_MEMBERS_PER_BATCH) {
                break;
            }
            retained.add(member);
        }
        if (!retained.contains(target)) {
            retained.set(retained.size() - 1, target);
        }
        if (recentUnlockSequence == Long.MAX_VALUE) {
            rebaseRecentUnlockSequences();
        }
        recentUnlockBatches.add(new RecentBlueprintUnlockBatch(
                ++recentUnlockSequence, source, target, retained, totalMembers));
        trimRecentUnlockHistory();
        return true;
    }

    @Override
    public synchronized void clearRecentUnlockHistory() {
        if (!projects.recent().isEmpty())
            projects = new ProjectKnowledge(projects.permissions(), projects.confirmations(), List.of());
        recentUnlockBatches.clear();
        recentUnlockSequence = 0L;
    }

    @Override
    public void replaceRecipes(Collection<String> recipeIds) {
        Collection<String> snapshot = boundedNormalizedSnapshot(recipeIds);
        pendingLegacyRecipes.retainAll(snapshot);
        for (String id : snapshot) {
            if (!learnedRecipes.contains(id)) pendingLegacyRecipes.add(id);
        }
        learnedRecipes.clear();
        learnedRecipes.addAll(snapshot);
    }

    @Override
    public void restoreRecipes(Collection<String> recipes, Set<String> pending) {
        var restored = Set.copyOf(pending);
        replaceRecipes(recipes);
        pendingLegacyRecipes.clear();
        pendingLegacyRecipes.addAll(restored);
        pendingLegacyRecipes.retainAll(learnedRecipes);
    }

    @Override
    public boolean replaceProgression(
            Collection<String> learnedBlueprintIds,
            Collection<String> discoveredBlueprintIds,
            int points) {
        if (points < 0 || points > PlayerProgressionLimits.MAX_RESEARCH_POINTS) {
            return false;
        }
        Set<String> learnedSnapshot = normalizedSnapshot(learnedBlueprintIds);
        Set<String> discoveredSnapshot = normalizedSnapshot(discoveredBlueprintIds);
        if (learnedSnapshot == null || discoveredSnapshot == null) {
            return false;
        }

        TreeSet<String> completeDiscovery = new TreeSet<>(learnedSnapshot);
        for (String discoveredId : discoveredSnapshot) {
            if (completeDiscovery.size() >= PlayerProgressionLimits.MAX_IDS_PER_COLLECTION) {
                break;
            }
            completeDiscovery.add(discoveredId);
        }

        learnedBlueprints.clear();
        learnedBlueprints.addAll(learnedSnapshot);
        discoveredBlueprints.clear();
        discoveredBlueprints.addAll(completeDiscovery);
        researchPoints = points;
        return true;
    }

    @Override
    public void clearRecipes() {
        pendingLegacyRecipes.clear();
        learnedRecipes.clear();
        learnedBlueprints.clear();
    }

    @Override
    public synchronized CompoundTag serializeNBT() {
        CompoundTag nbt = new CompoundTag();
        nbt.putInt(DATA_VERSION_TAG, PlayerProgressionLimits.DATA_VERSION);
        if (!projects.equals(ProjectKnowledge.EMPTY)) nbt.put("ResearchProjects", projects.save());
        nbt.put(RECIPES_TAG, writeSortedIds(learnedRecipes));
        // Keep existing saves byte-for-byte compatible when the legacy
        // default already describes exactly which recipes await migration.
        if (!pendingLegacyRecipes.equals(learnedBlueprints.isEmpty() ? learnedRecipes : Set.of())) {
            nbt.put(PENDING_RECIPES_TAG, writeSortedIds(pendingLegacyRecipes));
        }
        nbt.put(BLUEPRINTS_TAG, writeSortedIds(learnedBlueprints));
        nbt.put(DISCOVERED_BLUEPRINTS_TAG, writeSortedIds(discoveredBlueprints));
        nbt.putInt(RESEARCH_POINTS_TAG, researchPoints);
        nbt.put(RESEARCH_POINT_AWARDS_TAG, researchPointAwardLedger.serializeNBT());
        nbt.putLong(RECENT_UNLOCK_SEQUENCE_TAG, recentUnlockSequence);
        ListTag recentUnlocks = new ListTag();
        for (RecentBlueprintUnlockBatch batch : recentUnlockBatches) {
            CompoundTag value = new CompoundTag();
            value.putLong(SEQUENCE_TAG, batch.sequence());
            value.putString(SOURCE_TAG, batch.source().name());
            value.putString(TARGET_TAG, batch.targetBlueprintId());
            value.put(MEMBERS_TAG, writeIds(batch.memberBlueprintIds()));
            value.putInt(TOTAL_MEMBERS_TAG, batch.totalMemberCount());
            recentUnlocks.add(value);
        }
        nbt.put(RECENT_UNLOCKS_TAG, recentUnlocks);
        nbt.put(ARCHIVED_FRAGMENTS_TAG, writeProgressMap(archivedBlueprintFragments));
        nbt.put(PROGRESSION_CRITERIA_TAG, writeProgressMap(progressionCriteria));
        var analysis = new ListTag();
        archivedAnalysisFragments.forEach((id, counts) -> {
            var entry = new CompoundTag(); entry.putString("Id", id); entry.put("Counts", counts.toTag()); analysis.add(entry);
        });
        nbt.put("ArchivedAnalysisFragments", analysis);
        return nbt;
    }

    @Override
    public synchronized void deserializeNBT(CompoundTag nbt) {
        projects = ProjectKnowledge.EMPTY;
        pendingLegacyRecipes.clear();
        learnedRecipes.clear();
        learnedBlueprints.clear();
        discoveredBlueprints.clear();
        researchPointAwardLedger.clear();
        recentUnlockBatches.clear();
        archivedBlueprintFragments.clear();
        archivedAnalysisFragments.clear();
        progressionCriteria.clear();
        recentUnlockSequence = 0L;
        researchPoints = 0;
        if (nbt == null) {
            return;
        }

        learnedRecipes.addAll(readSortedIds(nbt, RECIPES_TAG));
        learnedBlueprints.addAll(readSortedIds(nbt, BLUEPRINTS_TAG));
        if (nbt.contains(PENDING_RECIPES_TAG)) {
            pendingLegacyRecipes.addAll(readSortedIds(nbt, PENDING_RECIPES_TAG));
            pendingLegacyRecipes.retainAll(learnedRecipes);
        } else if (learnedBlueprints.isEmpty()) {
            // Recipe-only saves predate durable output IDs. In mixed saves we
            // cannot distinguish old rollback aliases from genuine imports.
            pendingLegacyRecipes.addAll(learnedRecipes);
        }

        int dataVersion = nbt.contains(DATA_VERSION_TAG, Tag.TAG_ANY_NUMERIC)
                ? Math.max(0, nbt.getInt(DATA_VERSION_TAG))
                : 0;
        // Version 0 had no discovery list. Seeding discovery from learned
        // blueprints for every known version also repairs the invariant if a
        // save was manually edited or partially written.
        discoveredBlueprints.addAll(learnedBlueprints);
        if (dataVersion >= 1) {
            for (String discoveredBlueprint : readSortedIds(nbt, DISCOVERED_BLUEPRINTS_TAG)) {
                addBounded(discoveredBlueprints, discoveredBlueprint);
            }
            if (nbt.contains(RESEARCH_POINTS_TAG, Tag.TAG_ANY_NUMERIC)) {
                long loadedPoints = nbt.getLong(RESEARCH_POINTS_TAG);
                if (loadedPoints > 0) {
                    researchPoints = loadedPoints >= PlayerProgressionLimits.MAX_RESEARCH_POINTS
                            ? PlayerProgressionLimits.MAX_RESEARCH_POINTS
                            : (int) loadedPoints;
                }
            }
        }
        if (dataVersion >= 2 && nbt.contains(RESEARCH_POINT_AWARDS_TAG, Tag.TAG_COMPOUND)) {
            researchPointAwardLedger.deserializeNBT(nbt.getCompound(RESEARCH_POINT_AWARDS_TAG));
        }
        if (dataVersion >= 3) {
            readRecentUnlockHistory(nbt);
        }
        if (dataVersion >= 4) {
            archivedBlueprintFragments.putAll(readProgressMap(
                    nbt,
                    ARCHIVED_FRAGMENTS_TAG,
                    PlayerProgressionLimits.MAX_FRAGMENT_TARGETS));
            progressionCriteria.putAll(readProgressMap(
                    nbt,
                    PROGRESSION_CRITERIA_TAG,
                    PlayerProgressionLimits.MAX_PROGRESSION_CRITERIA));
        }

        if (dataVersion >= 6 && nbt.contains("ResearchProjects", Tag.TAG_COMPOUND)) {
            projects = ProjectKnowledge.load(nbt.getCompound("ResearchProjects"));
        }
        if (dataVersion >= 5 && nbt.contains("ArchivedAnalysisFragments", Tag.TAG_LIST)) {
            var list = nbt.getList("ArchivedAnalysisFragments", Tag.TAG_COMPOUND);
            if (list.size() <= PlayerProgressionLimits.MAX_PERSISTED_PROGRESS_ENTRIES_TO_INSPECT) {
                var candidates = new TreeMap<String, AnalysisFragmentCounts>();
                var duplicates = new TreeSet<String>();
                for (int index = 0; index < list.size(); index++) {
                    var entry = list.getCompound(index);
                    String id = entry.getString("Id");
                    if (!id.equals(normalizeResourceId(id)) || entry.size() != 2 || !entry.contains("Counts", Tag.TAG_COMPOUND)) continue;
                    try {
                        var counts = AnalysisFragmentCounts.fromTag(entry.getCompound("Counts"));
                        if (counts.total() > 0 && candidates.putIfAbsent(id, counts) != null) duplicates.add(id);
                    } catch (IllegalArgumentException ignored) { }
                }
                duplicates.forEach(candidates::remove);
                var retainedTargets = new TreeSet<>(archivedBlueprintFragments.keySet());
                candidates.forEach((id, counts) -> {
                    // Ordinary data loads first and is never displaced by new/malformed analysis data.
                    if ((retainedTargets.contains(id) || retainedTargets.size() < PlayerProgressionLimits.MAX_FRAGMENT_TARGETS)
                            && (long) archivedBlueprintFragments.getOrDefault(id, 0) + counts.total() <= PlayerProgressionLimits.MAX_PROGRESS_VALUE) {
                        archivedAnalysisFragments.put(id, counts);
                        retainedTargets.add(id);
                    }
                });
            }
        }
    }

    public static String normalizeRecipeId(String recipeId) {
        return normalizeResourceId(recipeId);
    }

    public static String normalizeResourceId(String resourceId) {
        if (resourceId == null || resourceId.isBlank()
                || resourceId.length() > PlayerProgressionLimits.MAX_RESOURCE_ID_LENGTH) {
            return null;
        }
        ResourceLocation parsedId = ResourceLocation.tryParse(resourceId);
        return parsedId == null ? null : parsedId.toString();
    }

    private static boolean addBounded(Set<String> values, String normalizedId) {
        if (normalizedId == null || values.contains(normalizedId)) {
            return false;
        }
        if (values.size() >= PlayerProgressionLimits.MAX_IDS_PER_COLLECTION) {
            return false;
        }
        return values.add(normalizedId);
    }

    private static boolean containsResourceId(Set<String> values, String resourceId) {
        if (resourceId == null || resourceId.length() > PlayerProgressionLimits.MAX_RESOURCE_ID_LENGTH) {
            return false;
        }
        // Persisted and item IDs are normally canonical already. This fast path
        // avoids reparsing a ResourceLocation on every inventory fallback tick.
        if (values.contains(resourceId)) {
            return true;
        }
        String normalizedId = normalizeResourceId(resourceId);
        return normalizedId != null && values.contains(normalizedId);
    }

    private static ListTag writeSortedIds(Set<String> values) {
        ListTag list = new ListTag();
        for (String value : new TreeSet<>(values)) {
            list.add(StringTag.valueOf(value));
        }
        return list;
    }

    private static ListTag writeIds(Collection<String> values) {
        ListTag list = new ListTag();
        values.forEach(value -> list.add(StringTag.valueOf(value)));
        return list;
    }

    private static ListTag writeProgressMap(Map<String, Integer> values) {
        ListTag list = new ListTag();
        new TreeMap<>(values).forEach((id, value) -> {
            CompoundTag entry = new CompoundTag();
            entry.putString(PROGRESS_ID_TAG, id);
            entry.putInt(PROGRESS_VALUE_TAG, value);
            list.add(entry);
        });
        return list;
    }

    private static Map<String, Integer> readProgressMap(
            CompoundTag nbt,
            String key,
            int maximumEntries) {
        if (!nbt.contains(key, Tag.TAG_LIST)) {
            return Map.of();
        }
        ListTag list = nbt.getList(key, Tag.TAG_COMPOUND);
        if (list.size() > PlayerProgressionLimits.MAX_PERSISTED_PROGRESS_ENTRIES_TO_INSPECT) {
            return Map.of();
        }
        TreeMap<String, Integer> normalized = new TreeMap<>();
        for (int index = 0; index < list.size(); index++) {
            CompoundTag entry = list.getCompound(index);
            String id = normalizeResourceId(entry.getString(PROGRESS_ID_TAG));
            if (id == null || !entry.contains(PROGRESS_VALUE_TAG, Tag.TAG_ANY_NUMERIC)) {
                continue;
            }
            long rawValue = entry.getLong(PROGRESS_VALUE_TAG);
            if (rawValue <= 0L) {
                continue;
            }
            int value = rawValue >= PlayerProgressionLimits.MAX_PROGRESS_VALUE
                    ? PlayerProgressionLimits.MAX_PROGRESS_VALUE
                    : (int) rawValue;
            normalized.merge(id, value, Math::max);
        }
        while (normalized.size() > maximumEntries) {
            normalized.pollLastEntry();
        }
        return normalized;
    }

    private static PlayerProgressValueMutation.Result applyProgressMutation(
            Map<String, Integer> values,
            int maximumEntries,
            PlayerProgressValueMutation.Request request) {
        if (request == null) {
            throw new IllegalArgumentException("progress mutation cannot be null");
        }
        String id = normalizeResourceId(request.progressId());
        if (id == null) {
            return PlayerProgressValueMutation.Result.rejected(
                    PlayerProgressValueMutation.Status.INVALID_IDENTITY,
                    request,
                    0);
        }
        int current = values.getOrDefault(id, 0);
        if (current != request.expectedValue()) {
            return PlayerProgressValueMutation.Result.rejected(
                    PlayerProgressValueMutation.Status.STALE,
                    request,
                    current);
        }
        if (current == request.resultingValue()) {
            return PlayerProgressValueMutation.Result.unchanged(request, current);
        }
        if (current == 0 && request.resultingValue() > 0
                && values.size() >= maximumEntries) {
            return PlayerProgressValueMutation.Result.rejected(
                    PlayerProgressValueMutation.Status.CAPACITY_REACHED,
                    request,
                    current);
        }
        if (request.operation() == PlayerProgressValueMutation.Operation.PREFLIGHT) {
            return PlayerProgressValueMutation.Result.ready(request, current);
        }
        if (request.resultingValue() == 0) {
            values.remove(id);
        } else {
            values.put(id, request.resultingValue());
        }
        return PlayerProgressValueMutation.Result.changed(request, current);
    }

    private static Map<String, Integer> normalizedProgressSnapshot(
            Map<String, Integer> values,
            int maximumEntries) {
        if (values == null || values.size() > maximumEntries) {
            return null;
        }
        TreeMap<String, Integer> normalized = new TreeMap<>();
        for (Map.Entry<String, Integer> entry : values.entrySet()) {
            String id = normalizeResourceId(entry.getKey());
            Integer value = entry.getValue();
            if (id == null || value == null || value <= 0
                    || value > PlayerProgressionLimits.MAX_PROGRESS_VALUE
                    || normalized.putIfAbsent(id, value) != null) {
                return null;
            }
        }
        return normalized;
    }

    private void readRecentUnlockHistory(CompoundTag nbt) {
        if (!nbt.contains(RECENT_UNLOCKS_TAG, Tag.TAG_LIST)) {
            return;
        }
        ListTag list = nbt.getList(RECENT_UNLOCKS_TAG, Tag.TAG_COMPOUND);
        int start = Math.max(0, list.size() - PlayerProgressionLimits.MAX_RECENT_UNLOCK_BATCHES);
        long previousSequence = 0L;
        for (int index = start; index < list.size(); index++) {
            CompoundTag value = list.getCompound(index);
            long sequence = value.getLong(SEQUENCE_TAG);
            String target = normalizeResourceId(value.getString(TARGET_TAG));
            RecentBlueprintUnlockBatch.Source source;
            try {
                source = RecentBlueprintUnlockBatch.Source.valueOf(value.getString(SOURCE_TAG));
            } catch (IllegalArgumentException exception) {
                continue;
            }
            if (sequence <= previousSequence || target == null) {
                continue;
            }
            LinkedHashSet<String> members = new LinkedHashSet<>();
            ListTag memberTags = value.getList(MEMBERS_TAG, Tag.TAG_STRING);
            int membersToInspect = Math.min(
                    memberTags.size(),
                    PlayerProgressionLimits.MAX_RECENT_UNLOCK_MEMBERS_PER_BATCH);
            for (int memberIndex = 0; memberIndex < membersToInspect; memberIndex++) {
                String member = normalizeResourceId(memberTags.getString(memberIndex));
                if (member != null) {
                    members.add(member);
                }
            }
            if (!members.contains(target) || members.isEmpty()) {
                continue;
            }
            int totalMembers = Math.min(
                    PlayerProgressionLimits.MAX_IDS_PER_COLLECTION,
                    Math.max(
                    members.size(),
                    value.contains(TOTAL_MEMBERS_TAG, Tag.TAG_ANY_NUMERIC)
                            ? value.getInt(TOTAL_MEMBERS_TAG)
                            : members.size()));
            recentUnlockBatches.add(new RecentBlueprintUnlockBatch(
                    sequence, source, target, List.copyOf(members), totalMembers));
            previousSequence = sequence;
        }
        long persistedSequence = nbt.contains(RECENT_UNLOCK_SEQUENCE_TAG, Tag.TAG_ANY_NUMERIC)
                ? Math.max(0L, nbt.getLong(RECENT_UNLOCK_SEQUENCE_TAG))
                : 0L;
        recentUnlockSequence = Math.max(
                persistedSequence,
                recentUnlockBatches.isEmpty()
                        ? 0L
                        : recentUnlockBatches.get(recentUnlockBatches.size() - 1).sequence());
        trimRecentUnlockHistory();
    }

    private void trimRecentUnlockHistory() {
        int memberIds = recentUnlockBatches.stream()
                .mapToInt(batch -> batch.memberBlueprintIds().size())
                .sum();
        while (recentUnlockBatches.size() > PlayerProgressionLimits.MAX_RECENT_UNLOCK_BATCHES
                || memberIds > PlayerProgressionLimits.MAX_RECENT_UNLOCK_MEMBER_IDS) {
            RecentBlueprintUnlockBatch removed = recentUnlockBatches.remove(0);
            memberIds -= removed.memberBlueprintIds().size();
        }
    }

    private void rebaseRecentUnlockSequences() {
        List<RecentBlueprintUnlockBatch> rebased = new ArrayList<>(recentUnlockBatches.size());
        long sequence = 0L;
        for (RecentBlueprintUnlockBatch batch : recentUnlockBatches) {
            rebased.add(new RecentBlueprintUnlockBatch(
                    ++sequence,
                    batch.source(),
                    batch.targetBlueprintId(),
                    batch.memberBlueprintIds(),
                    batch.totalMemberCount()));
        }
        recentUnlockBatches.clear();
        recentUnlockBatches.addAll(rebased);
        recentUnlockSequence = sequence;
    }

    private static Set<String> readSortedIds(CompoundTag nbt, String key) {
        if (!nbt.contains(key, Tag.TAG_LIST)) {
            return Collections.emptySet();
        }
        TreeSet<String> normalized = new TreeSet<>();
        ListTag list = nbt.getList(key, Tag.TAG_STRING);
        int entriesToInspect = Math.min(list.size(), PlayerProgressionLimits.MAX_IDS_PER_COLLECTION);
        for (int i = 0; i < entriesToInspect; i++) {
            String normalizedId = normalizeResourceId(list.getString(i));
            if (normalizedId != null) {
                normalized.add(normalizedId);
            }
        }
        return normalized;
    }

    private static Set<String> normalizedSnapshot(Collection<String> values) {
        TreeSet<String> normalized = new TreeSet<>();
        if (values != null) {
            if (values.size() > PlayerProgressionLimits.MAX_IDS_PER_COLLECTION) {
                return null;
            }
            for (String value : values) {
                String normalizedId = normalizeResourceId(value);
                if (normalizedId == null) {
                    return null;
                }
                normalized.add(normalizedId);
            }
        }
        return normalized;
    }

    private static Set<String> boundedNormalizedSnapshot(Collection<String> values) {
        TreeSet<String> normalized = new TreeSet<>();
        if (values == null) {
            return normalized;
        }
        int inspected = 0;
        for (String value : values) {
            if (inspected++ >= PlayerProgressionLimits.MAX_IDS_PER_COLLECTION) {
                break;
            }
            String normalizedId = normalizeResourceId(value);
            if (normalizedId != null) {
                normalized.add(normalizedId);
            }
        }
        return normalized;
    }
}
