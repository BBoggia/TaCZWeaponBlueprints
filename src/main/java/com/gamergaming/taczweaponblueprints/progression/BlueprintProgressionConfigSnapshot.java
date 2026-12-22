package com.gamergaming.taczweaponblueprints.progression;

import com.gamergaming.taczweaponblueprints.capabilities.PlayerProgressionLimits;
import com.gamergaming.taczweaponblueprints.compat.fzzy_config.BlueprintConfig;
import com.gamergaming.taczweaponblueprints.resource.research.BlueprintResearchPolicy;
import com.gamergaming.taczweaponblueprints.resource.research.JournalVisibility;

import net.minecraft.resources.ResourceLocation;
import com.gamergaming.taczweaponblueprints.progression.currency.ResearchCurrencyPolicy;

/**
 * Immutable view of synchronized, coarse progression policy. Datapacks still
 * own blueprint selection, costs, prerequisites, and per-target overrides.
 */
public record BlueprintProgressionConfigSnapshot(
        boolean blueprintsEnabled,
        boolean discoveryTrackingEnabled,
        boolean journalEnabled,
        JournalVisibility maximumUndiscoveredVisibility,
        boolean researchEnabled,
        DuplicateBlueprintPolicy duplicatePolicy,
        boolean allowUnlearnedRecycling,
        int pointCap,
        boolean creativeBypassesResearchCost,
        ResourceLocation activeProfileId,
        TreeResearchResultMode treeResearchResultMode,
        ResearchCostMode researchCostMode,
        FoundWeaponRecoveryMode foundWeaponRecoveryMode,
        ResearchCurrencyPolicy currencyPolicy,
        ResearchDomainSettings domainSettings,
        boolean requireEarlierResearch) {
    public static final int DEFAULT_POINT_CAP = 10_000;

    /** Existing integrations and older configurations keep prerequisite paths. */
    public BlueprintProgressionConfigSnapshot(
        boolean blueprintsEnabled,
        boolean discoveryTrackingEnabled,
        boolean journalEnabled,
        JournalVisibility maximumUndiscoveredVisibility,
        boolean researchEnabled,
        DuplicateBlueprintPolicy duplicatePolicy,
        boolean allowUnlearnedRecycling,
        int pointCap,
        boolean creativeBypassesResearchCost,
        ResourceLocation activeProfileId,
        TreeResearchResultMode treeResearchResultMode,
        ResearchCostMode researchCostMode,
        FoundWeaponRecoveryMode foundWeaponRecoveryMode,
        ResearchCurrencyPolicy currencyPolicy,
        ResearchDomainSettings domainSettings) {
        this(blueprintsEnabled, discoveryTrackingEnabled, journalEnabled,
                maximumUndiscoveredVisibility, researchEnabled, duplicatePolicy,
                allowUnlearnedRecycling, pointCap, creativeBypassesResearchCost,
                activeProfileId, treeResearchResultMode, researchCostMode,
                foundWeaponRecoveryMode, currencyPolicy, domainSettings,
                true);
    }

    /** Authoring tools can inspect the original links even when purchases skip them. */
    public BlueprintProgressionConfigSnapshot withEarlierResearch(boolean required) {
        if (required == requireEarlierResearch) return this;
        return new BlueprintProgressionConfigSnapshot(
                blueprintsEnabled, discoveryTrackingEnabled, journalEnabled,
                maximumUndiscoveredVisibility, researchEnabled, duplicatePolicy,
                allowUnlearnedRecycling, pointCap, creativeBypassesResearchCost,
                activeProfileId, treeResearchResultMode, researchCostMode,
                foundWeaponRecoveryMode, currencyPolicy, domainSettings,
                required);
    }

    /** Existing integrations retain the profile's domain choices. */
    public BlueprintProgressionConfigSnapshot(boolean blueprintsEnabled, boolean discoveryTrackingEnabled,
            boolean journalEnabled, JournalVisibility maximumUndiscoveredVisibility, boolean researchEnabled,
            DuplicateBlueprintPolicy duplicatePolicy, boolean allowUnlearnedRecycling, int pointCap,
            boolean creativeBypassesResearchCost, ResourceLocation activeProfileId,
            TreeResearchResultMode treeResearchResultMode, ResearchCostMode researchCostMode,
            FoundWeaponRecoveryMode foundWeaponRecoveryMode, ResearchCurrencyPolicy currencyPolicy) {
        this(blueprintsEnabled, discoveryTrackingEnabled, journalEnabled, maximumUndiscoveredVisibility,
                researchEnabled, duplicatePolicy, allowUnlearnedRecycling, pointCap, creativeBypassesResearchCost,
                activeProfileId, treeResearchResultMode, researchCostMode, foundWeaponRecoveryMode,
                currencyPolicy, ResearchDomainSettings.PROFILE_DEFAULTS);
    }

    public BlueprintProgressionConfigSnapshot(boolean blueprintsEnabled, boolean discoveryTrackingEnabled,
            boolean journalEnabled, JournalVisibility maximumUndiscoveredVisibility, boolean researchEnabled,
            DuplicateBlueprintPolicy duplicatePolicy, boolean allowUnlearnedRecycling, int pointCap,
            boolean creativeBypassesResearchCost, ResourceLocation activeProfileId,
            TreeResearchResultMode treeResearchResultMode, ResearchCostMode researchCostMode,
            FoundWeaponRecoveryMode foundWeaponRecoveryMode) {
        this(blueprintsEnabled, discoveryTrackingEnabled, journalEnabled, maximumUndiscoveredVisibility,
                researchEnabled, duplicatePolicy, allowUnlearnedRecycling, pointCap, creativeBypassesResearchCost,
                activeProfileId, treeResearchResultMode, researchCostMode, foundWeaponRecoveryMode,
                ResearchCurrencyPolicy.banked(pointCap, 1));
    }

    public BlueprintProgressionConfigSnapshot {
        if (domainSettings == null || currencyPolicy == null || maximumUndiscoveredVisibility == null || duplicatePolicy == null
                || activeProfileId == null || treeResearchResultMode == null
                || researchCostMode == null || foundWeaponRecoveryMode == null) {
            throw new IllegalArgumentException("progression configuration contains null required state");
        }
        if (pointCap < 0 || pointCap > PlayerProgressionLimits.MAX_RESEARCH_POINTS) {
            throw new IllegalArgumentException("Research Point cap is outside the supported range");
        }
        if (activeProfileId.toString().length() > PlayerProgressionLimits.MAX_RESOURCE_ID_LENGTH) {
            throw new IllegalArgumentException("active research profile ID is oversized");
        }
    }

    /**
     * Source-compatible constructor for policy-focused callers that do not
     * customize the Research Tree result. New snapshots use direct learning.
     */
    public BlueprintProgressionConfigSnapshot(
            boolean blueprintsEnabled,
            boolean discoveryTrackingEnabled,
            boolean journalEnabled,
            JournalVisibility maximumUndiscoveredVisibility,
            boolean researchEnabled,
            DuplicateBlueprintPolicy duplicatePolicy,
            boolean allowUnlearnedRecycling,
            int pointCap,
            boolean creativeBypassesResearchCost,
            ResourceLocation activeProfileId) {
        this(
                blueprintsEnabled,
                discoveryTrackingEnabled,
                journalEnabled,
                maximumUndiscoveredVisibility,
                researchEnabled,
                duplicatePolicy,
                allowUnlearnedRecycling,
                pointCap,
                creativeBypassesResearchCost,
                activeProfileId,
                TreeResearchResultMode.DIRECT_LEARN,
                ResearchCostMode.POINTS_AND_ITEMS,
                FoundWeaponRecoveryMode.PROTECTED_BLUEPRINT_ONLY);
    }

    /** Compatibility constructor retaining the pre-cost-mode runtime defaults. */
    public BlueprintProgressionConfigSnapshot(
            boolean blueprintsEnabled,
            boolean discoveryTrackingEnabled,
            boolean journalEnabled,
            JournalVisibility maximumUndiscoveredVisibility,
            boolean researchEnabled,
            DuplicateBlueprintPolicy duplicatePolicy,
            boolean allowUnlearnedRecycling,
            int pointCap,
            boolean creativeBypassesResearchCost,
            ResourceLocation activeProfileId,
            TreeResearchResultMode treeResearchResultMode) {
        this(
                blueprintsEnabled,
                discoveryTrackingEnabled,
                journalEnabled,
                maximumUndiscoveredVisibility,
                researchEnabled,
                duplicatePolicy,
                allowUnlearnedRecycling,
                pointCap,
                creativeBypassesResearchCost,
                activeProfileId,
                treeResearchResultMode,
                ResearchCostMode.POINTS_AND_ITEMS,
                FoundWeaponRecoveryMode.PROTECTED_BLUEPRINT_ONLY);
    }

    public static BlueprintProgressionConfigSnapshot from(BlueprintConfig config) {
        if (config == null) {
            throw new IllegalArgumentException("blueprint configuration cannot be null");
        }
        ResourceLocation profileId = ResourceLocation.tryParse(config.activeResearchProfile.get());
        if (profileId == null) {
            profileId = BlueprintConfig.DEFAULT_RESEARCH_PROFILE;
        }
        return new BlueprintProgressionConfigSnapshot(
                config.enableBlueprints.get(),
                config.enableDiscoveryTracking.get(),
                config.enableJournal.get(),
                config.balanceSettings().maximumUndiscoveredVisibility(),
                config.enableResearch.get(),
                config.duplicateBlueprintPolicy.get(),
                config.allowUnlearnedRecycling.get(),
                config.researchPointCap.get(),
                config.creativeBypassesResearchCost.get(),
                profileId,
                config.treeResearchResultMode.get(),
                config.researchCostMode.get(),
                config.foundWeaponRecoveryMode.get(), config.currencyPolicy(),
                new ResearchDomainSettings(config.ammoResearch.get(), config.attachmentResearch.get()),
                config.requireEarlierResearch.getUnconditional());
    }

    public BlueprintResearchPolicy apply(BlueprintResearchPolicy policy) {
        return applyForMember(policy, false);
    }

    /** Only identified project rewards resume authored detail on discovery. Classic keeps its own ceiling. */
    public BlueprintResearchPolicy applyForMember(BlueprintResearchPolicy policy,
            boolean projectMember) {
        if (policy == null) {
            throw new IllegalArgumentException("research policy cannot be null");
        }
        JournalVisibility visibility;
        if (!blueprintsEnabled || !journalEnabled || !policy.journalEnabled()) {
            visibility = JournalVisibility.HIDDEN;
        } else if (policy.learned()) {
            visibility = JournalVisibility.FULL;
        } else if (projectMember && policy.discovered()) {
            visibility = policy.visibility();
        } else {
            visibility = policy.visibility().atMost(maximumUndiscoveredVisibility);
        }
        boolean manualRecycling = blueprintsEnabled
                && duplicatePolicy == DuplicateBlueprintPolicy.MANUAL_RECYCLING;
        return policy.withRuntimePolicy(
                blueprintsEnabled && journalEnabled && policy.journalEnabled(),
                visibility,
                blueprintsEnabled && researchEnabled && policy.researchEnabled(),
                manualRecycling && policy.recyclingEnabled(),
                manualRecycling && allowUnlearnedRecycling && policy.allowUnlearnedRecycling(),
                blueprintsEnabled
                        && researchEnabled
                        && creativeBypassesResearchCost
                        && policy.creativeBypassesCost(),
                currencyPolicy.kind() == ResearchCurrencyPolicy.Kind.PHYSICAL_ITEM
                        ? PlayerProgressionLimits.MAX_RESEARCH_POINTS : pointCap).withResearchCost(researchCostMode.apply(policy.researchCost()));
    }
}
