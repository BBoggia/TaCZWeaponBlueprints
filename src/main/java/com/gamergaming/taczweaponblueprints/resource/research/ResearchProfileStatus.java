package com.gamergaming.taczweaponblueprints.resource.research;

import java.util.Optional;
import com.gamergaming.taczweaponblueprints.init.ModConfigs;
import com.gamergaming.taczweaponblueprints.villager.stock.StockPublicationCoordinator;
import com.gamergaming.taczweaponblueprints.villager.stock.StockReloadBarrier.Outcome;
import net.minecraft.resources.ResourceLocation;

/** Operator diagnostics. Read the same definitions and configuration as the server's tree builder. */
public record ResearchProfileStatus(String requested, boolean loaded, Optional<String> previous,
                                    Optional<ResourceLocation> tree, Outcome reload, State state) {
    public enum State { READY, BROWSE_ONLY, DISABLED, MISSING, UNAVAILABLE, NO_TREE }

    // Server-thread history is scoped to one running server, never persisted into player data.
    private static String currentId, previousId;

    public static void clearHistory() {
        currentId = previousId = null;
    }

    public static void recordSelection() {
        recordSelection(ModConfigs.BLUEPRINT.activeResearchProfile.getUnconditional());
    }

    static void recordSelection(String selected) {
        if (!selected.equals(currentId)) {
            previousId = currentId;
            currentId = selected;
        }
    }

    public static ResearchProfileStatus capture() {
        var manager = BlueprintResearchDataManager.INSTANCE;
        var config = manager.progressionConfig();
        String requested = ModConfigs.BLUEPRINT.activeResearchProfile.getUnconditional();
        var access = ProgressionPolicyAccessService.acquire(ProgressionPolicyAccessService.Mode.CURRENT_ONLY);
        return resolve(requested, manager.snapshot(), StockPublicationCoordinator.reloadOutcome(),
                config.blueprintsEnabled() && config.journalEnabled(), config.researchEnabled(),
                access.isPresent() && access.get().profileId().toString().equals(requested));
    }

    static ResearchProfileStatus resolve(String requested, BlueprintResearchSnapshot snapshot, Outcome reload,
                                         boolean visible, boolean research, boolean policyCurrent) {
        var id = ResourceLocation.tryParse(requested);
        var profile = id == null ? null : snapshot.profiles().get(id);
        var tree = Optional.ofNullable(profile).flatMap(BlueprintResearchProfile::techTree)
                .filter(snapshot.techTrees()::containsKey);
        State state;
        if (reload == Outcome.RELOADING || reload == Outcome.FAILED) state = State.UNAVAILABLE;
        else if (!visible) state = State.DISABLED;
        else if (profile == null) state = State.MISSING;
        else if (!policyCurrent) state = State.UNAVAILABLE;
        else if (tree.isEmpty()) state = State.NO_TREE;
        else state = research ? State.READY : State.BROWSE_ONLY;
        return new ResearchProfileStatus(requested, profile != null, Optional.ofNullable(previousId), tree, reload, state);
    }

    public boolean canServe() { return state == State.READY || state == State.BROWSE_ONLY; }
}
