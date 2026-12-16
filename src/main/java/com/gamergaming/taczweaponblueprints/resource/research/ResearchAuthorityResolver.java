package com.gamergaming.taczweaponblueprints.resource.research;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import com.gamergaming.taczweaponblueprints.item.BlueprintData;
import com.gamergaming.taczweaponblueprints.item.BlueprintKind;
import com.gamergaming.taczweaponblueprints.progression.ResearchPathAuthority;
import com.gamergaming.taczweaponblueprints.research.tree.automatic.AutomaticWeaponPrerequisitePlan;
import com.gamergaming.taczweaponblueprints.research.tree.automatic.tacz.AutomaticWeaponPlacementCandidateSnapshot;
import net.minecraft.resources.ResourceLocation;

/** Derive the expected groups from the original placement plan before applying any purchase rule. */
public final class ResearchAuthorityResolver {
    private ResearchAuthorityResolver() {}

    public static ResearchPathAuthority resolve(
            BlueprintResearchSnapshot snapshot, ResourceLocation profileId, Map<ResourceLocation, BlueprintData> catalog,
            Map<ResourceLocation, ResourceLocation> replacements, Predicate<ResourceLocation> exempt,
            AutomaticWeaponPlacementCandidateSnapshot candidates, AutomaticWeaponPrerequisitePlan plan) {
        if (!snapshot.usesAutomaticWeaponPlacement(profileId)) {
            return ResearchPathAuthority.authored();
        }
        Set<ResourceLocation> managedWeapons = catalog.entrySet().stream()
                .filter(entry -> isWeapon(entry.getValue()))
                .map(Map.Entry::getKey)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        if (plan == null || !plan.matches(profileId, candidates)
                || snapshot.profiles().get(profileId).techTree().filter(plan.treeId()::equals).isEmpty()) {
            return ResearchPathAuthority.automaticUnavailable(managedWeapons);
        }
        Map<ResourceLocation, ResearchPathAuthority.NodeExpectation> expectations =
                new LinkedHashMap<>();
        candidates.eligibleProposals().keySet().stream()
                .map(ResourceLocation::tryParse)
                .filter(java.util.Objects::nonNull)
                .sorted(java.util.Comparator.comparing(ResourceLocation::toString))
                .forEach(blueprintId -> {
                    ResearchRequirements generated = plan.requirementsFor(blueprintId);
                    List<Set<ResourceLocation>> activeGroups = new java.util.ArrayList<>();
                    boolean invalidGroup = false;
                    for (ResearchPrerequisiteGroup group : generated.allOf()) {
                        LinkedHashSet<ResourceLocation> rebased = group.anyOf().stream()
                                .map(prerequisite -> replacements
                                        .getOrDefault(prerequisite, prerequisite))
                                .filter(prerequisite -> !prerequisite.equals(blueprintId))
                                .collect(java.util.stream.Collectors.toCollection(
                                        LinkedHashSet::new));
                        if (rebased.stream().anyMatch(exempt)) {
                            continue;
                        }
                        if (rebased.isEmpty()) {
                            invalidGroup = true;
                            break;
                        }
                        activeGroups.add(Set.copyOf(rebased));
                    }
                    if (invalidGroup) {
                        return;
                    }
                    if (!activeGroups.isEmpty()) {
                        expectations.put(
                                blueprintId,
                                ResearchPathAuthority.NodeExpectation.requirements(activeGroups));
                        return;
                    }
                    if (!generated.allOf().isEmpty()) {
                        expectations.put(
                                blueprintId,
                                ResearchPathAuthority.NodeExpectation.root(
                                        ResearchPathAuthority.RootProvenance
                                                .PROGRESSION_EXEMPT_BOUNDARY));
                        return;
                    }
                    String omission = plan.omittedCandidates().get(blueprintId);
                    if ("generated_root".equals(omission)) {
                        expectations.put(
                                blueprintId,
                                ResearchPathAuthority.NodeExpectation.root(
                                        ResearchPathAuthority.RootProvenance
                                                .GENERATED_FOUNDATION));
                    } else if ("mode_does_not_create_prerequisites".equals(omission)) {
                        expectations.put(
                                blueprintId,
                                ResearchPathAuthority.NodeExpectation.root(
                                        ResearchPathAuthority.RootProvenance
                                                .GENERATED_INDEPENDENT_ROOT));
                    }
                });
        return ResearchPathAuthority.automaticReady(managedWeapons, expectations);
    }

    private static boolean isWeapon(BlueprintData data) {
        return data != null && data.getKind() == BlueprintKind.GUN;
    }

}
