package com.gamergaming.taczweaponblueprints.progression.project;

import com.gamergaming.taczweaponblueprints.init.ModConfigs;
import com.gamergaming.taczweaponblueprints.capabilities.IPlayerRecipeData;
import com.gamergaming.taczweaponblueprints.progression.BlueprintLearningService.Request;
import com.gamergaming.taczweaponblueprints.progression.BlueprintUnlockOrigin;
import com.gamergaming.taczweaponblueprints.research.catalog.*;
import com.gamergaming.taczweaponblueprints.research.catalog.ResearchNodeDefinition.Acquisition;
import com.gamergaming.taczweaponblueprints.resource.research.*;
import net.minecraft.resources.ResourceLocation;

/** Shared filter for independent acquisition and the legacy single-blueprint purchase protocol. */
public final class ProjectAccess {
    private ProjectAccess() {}

    public static java.util.Set<ResourceLocation> claimed(BlueprintResearchSnapshot snapshot, ResourceLocation profile,
            java.util.Map<ResourceLocation, com.gamergaming.taczweaponblueprints.item.BlueprintData> catalog,
            java.util.function.Predicate<String> blocked, java.util.function.Predicate<ResourceLocation> exempt) {
        if (!snapshot.hasProjects(profile)) return java.util.Set.of();
        var claimed = new java.util.HashSet<ResourceLocation>();
        for (var def : GroupedProfile.supported(snapshot.definitions(), catalog, blocked, exempt, false).values()) {
            if (!def.identity().profile().equals(profile)) continue;
            for (var reward : def.grants())
                if (reward.key().type()==UnlockKey.Type.BLUEPRINT) claimed.add(reward.key().id());
        }
        return claimed;
    }

    public static boolean independent(ResolvedResearchCatalog graph, ResourceLocation id) {
        var key = UnlockKey.blueprint(id);
        var owner = graph.owners().get(key);
        if (owner == null) return true;
        var node = graph.nodes().get(owner);
        return ProjectProgress.acquisition(node, key) != Acquisition.RESEARCH_ONLY;
    }

    public static boolean hasActiveProjects() {
        var snapshot = BlueprintResearchDataManager.INSTANCE.publication().snapshot();
        return !snapshot.definitions().projects().isEmpty()
                && snapshot.hasProjects(ModConfigs.BLUEPRINT.progressionSnapshot().activeProfileId());
    }

    /** Fail closed while a profile with authored projects is being republished. */
    public static boolean classicBench() {
        return !hasActiveProjects() || ProgressionPolicyAccessService.catalogForAcquisition()
                .filter(graph -> !graph.typed()).isPresent();
    }

    public static boolean independent(ResourceLocation id) { return allowed(id, false); }
    public static boolean classic(ResourceLocation id) { return allowed(id, true); }

    public static boolean allows(BlueprintUnlockOrigin origin, ResourceLocation id) {
        return switch (origin) {
            case ADMINISTRATOR, MIGRATION -> true;
            case TREE_RESEARCH -> classic(id);
            case PHYSICAL_BLUEPRINT, STARTING_GRANT -> independent(id);
        };
    }

    public static boolean allows(Request request, IPlayerRecipeData data) {
        var id = request.blueprintId();
        if (!allows(request.origin(), id)) return false;
        if (request.origin() != BlueprintUnlockOrigin.PHYSICAL_BLUEPRINT
                || !hasActiveProjects())
            return true;
        var publication = ProgressionPolicyAccessService.currentResearchCatalog().orElse(null);
        if (publication == null || publication.active().isEmpty()) return false;
        var graph = publication.active().orElseThrow();
        var owner = graph.owners().get(UnlockKey.blueprint(id));
        if (owner == null || graph.nodes().get(owner).classic().isPresent()) return true;
        // An independent result never bypasses a mandatory milestone.
        return new ProjectProgress(publication, data).requirementsMet(graph.nodes().get(owner),
                request.physicalBlueprintMode().prerequisitesRequired());
    }

    public static boolean blocked(String id) {
        return ModConfigs.BLUEPRINT.isItemBlacklisted(id) || !independent(ResourceLocation.tryParse(id));
    }

    private static boolean allowed(ResourceLocation id, boolean classic) {
        if (id == null) return false;
        if (!hasActiveProjects()) return true;
        var graph = ProgressionPolicyAccessService.catalogForAcquisition().orElse(null);
        if (graph == null) return false;
        if (!classic) return independent(graph, id);
        var owner = graph.owners().get(UnlockKey.blueprint(id));
        return owner != null && graph.nodes().get(owner).classic().isPresent();
    }
}
