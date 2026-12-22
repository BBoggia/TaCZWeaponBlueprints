package com.gamergaming.taczweaponblueprints.capabilities;

import com.gamergaming.taczweaponblueprints.progression.project.ProjectKnowledge;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import com.gamergaming.taczweaponblueprints.progression.analyzer.AnalysisFragmentCounts;

public interface IPlayerRecipeData {
    default ProjectKnowledge projects() { return ProjectKnowledge.EMPTY; }
    default boolean replaceProjects(ProjectKnowledge state) { return false; }

    Set<String> getLearnedRecipes();

    /** Only unresolved legacy imports may create knowledge from a recipe ID. */
    default Set<String> pendingLegacyRecipes() {
        return getLearnedBlueprints().isEmpty() ? getLearnedRecipes() : Set.of();
    }

    default void finishLegacyMigration(String recipeId) { }

    default void restoreRecipes(Collection<String> recipes, Set<String> pending) {
        replaceRecipes(recipes);
    }

    Set<String> getLearnedBlueprints();
    Set<String> getDiscoveredBlueprints();
    int getResearchPoints();
    ResearchPointAwardLedger getResearchPointAwardLedger();
    /**
     * Optional Recent-history extension. The default keeps capability
     * implementations compiled before player data version 3 compatible.
     */
    default List<RecentBlueprintUnlockBatch> getRecentUnlockBatches() {
        return List.of();
    }
    BlueprintLearningMutation.Result applyBlueprintLearning(
            BlueprintLearningMutation.Request request);
    boolean addRecipe(String recipeId);
    boolean addBlueprint(String blueprintId);
    boolean discoverBlueprint(String blueprintId);
    boolean removeRecipe(String recipeId);
    boolean hasRecipe(String recipeId);
    boolean hasBlueprint(String blueprintId);
    boolean hasDiscoveredBlueprint(String blueprintId);
    boolean setResearchPoints(int points);
    boolean addResearchPoints(int amount, int pointCap);
    boolean applyResearchPointTransaction(
            int amount,
            int pointCap,
            ResearchPointAwardLedger.Mutation ledgerMutation);
    boolean spendResearchPoints(int amount);
    void clearResearchPointAwardLedger();
    default boolean recordRecentUnlockBatch(
            RecentBlueprintUnlockBatch.Source source,
            String targetBlueprintId,
            Collection<String> memberBlueprintIds) {
        return false;
    }
    default void clearRecentUnlockHistory() {
    }
    /**
     * Optional Blueprint Fragment extension. Empty defaults keep capability
     * implementations compiled before player data version 4 compatible.
     */
    default Map<String, Integer> getArchivedBlueprintFragments() {
        return Map.of();
    }
    /** Optional version-5 reconstruction-only archive. Older implementations fail unsupported. */
    default Map<String, AnalysisFragmentCounts> getArchivedAnalysisFragments() { return Map.of(); }
    default PlayerProgressValueMutation.Status applyAnalysisFragmentMutation(AnalysisFragmentMutation request) {
        if (request == null) throw new IllegalArgumentException("analysis mutation cannot be null");
        return PlayerProgressValueMutation.Status.UNSUPPORTED;
    }
    default boolean clearArchivedAnalysisFragments() { return false; }
    /** Replaces all supplemental channels atomically; an older implementation cannot accept analysis state. */
    default boolean replaceSupplementalProgression(Map<String, Integer> ordinary, Map<String, Integer> criteria,
            Map<String, AnalysisFragmentCounts> analysis) {
        return analysis != null && analysis.isEmpty() && replaceSupplementalProgression(ordinary, criteria);
    }
    /** Optional durable Progression Gate criterion extension. */
    default Map<String, Integer> getProgressionCriteria() {
        return Map.of();
    }
    default PlayerProgressValueMutation.Result applyArchivedFragmentMutation(
            PlayerProgressValueMutation.Request request) {
        if (request == null) {
            throw new IllegalArgumentException("fragment progress mutation cannot be null");
        }
        return PlayerProgressValueMutation.Result.rejected(
                PlayerProgressValueMutation.Status.UNSUPPORTED,
                request,
                0);
    }
    default PlayerProgressValueMutation.Result applyProgressionCriterionMutation(
            PlayerProgressValueMutation.Request request) {
        if (request == null) {
            throw new IllegalArgumentException("criterion progress mutation cannot be null");
        }
        return PlayerProgressValueMutation.Result.rejected(
                PlayerProgressValueMutation.Status.UNSUPPORTED,
                request,
                0);
    }
    /** Atomically replaces both client-presentable supplemental progress maps. */
    default boolean replaceSupplementalProgression(
            Map<String, Integer> archivedFragments,
            Map<String, Integer> criteria) {
        return archivedFragments != null && archivedFragments.isEmpty()
                && criteria != null && criteria.isEmpty();
    }
    default boolean clearArchivedBlueprintFragments() {
        return false;
    }
    default boolean clearProgressionCriteria() {
        return false;
    }
    void replaceRecipes(Collection<String> recipeIds);
    boolean replaceProgression(
            Collection<String> learnedBlueprintIds,
            Collection<String> discoveredBlueprintIds,
            int researchPoints);
    void clearRecipes();
    CompoundTag serializeNBT();
    void deserializeNBT(CompoundTag nbt);
}
