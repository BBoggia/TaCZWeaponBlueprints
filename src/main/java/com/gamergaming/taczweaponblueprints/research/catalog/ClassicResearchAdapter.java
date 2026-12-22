package com.gamergaming.taczweaponblueprints.research.catalog;

import java.util.*;
import com.gamergaming.taczweaponblueprints.item.BlueprintData;
import com.gamergaming.taczweaponblueprints.item.BlueprintKind;
import com.gamergaming.taczweaponblueprints.progression.ResearchPathAuthority;
import com.gamergaming.taczweaponblueprints.research.catalog.ResolvedResearchCatalog.*;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeContract.Domain;
import com.gamergaming.taczweaponblueprints.research.tree.automatic.tacz.AutomaticWeaponPlacementCandidateManager;
import com.gamergaming.taczweaponblueprints.resource.research.*;
import net.minecraft.resources.ResourceLocation;

/** Resolve individual policies before grouping, so selectors, tiers and automatic ranking keep their inputs. */
final class ClassicResearchAdapter {
    private ClassicResearchAdapter() {}

    record Profile(Optional<ResourceLocation> tree, ResearchPathAuthority authority,
            Map<ResourceLocation, Node> individuals) {}

    static Profile resolve(ResourceLocation profile, BlueprintResearchSnapshot snapshot,
            Map<ResourceLocation, BlueprintData> blueprints, BlueprintProgressionPolicySnapshot tiers,
            AutomaticWeaponPlacementCandidateManager.Publication automatic, ResearchCatalogInputs inputs) {
        var tree = snapshot.profiles().get(profile).techTree();
        boolean usesAutomatic = snapshot.usesAutomaticWeaponPlacement(profile);
        var candidates = usesAutomatic ? tree.map(automatic.snapshotsByTree()::get).orElse(null) : null;
        var plan = usesAutomatic ? automatic.prerequisitePlansByProfile().get(profile) : null;
        var policies = DetachedResearchEvaluation.resolve(snapshot, blueprints, inputs.config(), profile, null,
                inputs.blocked(), inputs.exempt(), plan, tiers);
        var authority = ResearchAuthorityResolver.resolve(snapshot, profile, blueprints,
                policies.entryPointReplacements(), inputs.exempt(), candidates, plan).forPurchases(inputs.config());
        var levels = tiers.policiesByProfile().getOrDefault(profile, Map.of());
        var nodes = new LinkedHashMap<ResourceLocation, Node>();
        blueprints.forEach((id, data) -> {
            var structural = policies.structuralResolver().apply(id);
            var policy = authority.purchasePolicy(structural);
            var placement = tree.map(treeId -> ResearchTechTreePlacementResolver.resolveWithAutomaticForProfile(
                    snapshot, profile, treeId, id, data, candidates));
            boolean included = tree.isEmpty() || data.getKind() != BlueprintKind.GUN
                    || (snapshot.usesAutomaticWeaponPlacement(profile)
                            ? candidates != null && candidates.eligibleProposal(id).isPresent()
                            : placement.orElseThrow().base().placement().filter(p -> p.origin().authored()).isPresent());
            boolean exempt = inputs.exempt().test(id);
            boolean inTree = included && policy.treeEnabled() && policy.journalEnabled() && !policy.blocked() && !exempt;
            var classic = new Classic(placement, !structural.automaticPrerequisitesAllowed(), policy.requiresDiscovery(),
                    policy.journalEnabled(), inTree, structural.researchEnabled(), policy.blocked(), exempt, policy.ruleId());
            var requirements = structural.requirements().allOf().stream().map(group -> group.anyOf().stream()
                    .map(parent -> new NodeRequirement(NodeRequirement.Type.NODE, parent)).toList()).toList();
            int level = levels.containsKey(id) ? levels.get(id).researchWorkbenchTier().level() : 1;
            nodes.put(id, new Node(new ResearchNodeId(profile, id), Domain.forKind(data.getKind()),
                    List.of(UnlockKey.blueprint(id)), requirements, policy.researchCost(), level, policy.visibility(),
                    inTree && policy.researchEnabled() && authority.validate(structural).isEmpty(),
                    Optional.of(classic), Optional.empty()));
        });
        return new Profile(tree, authority, nodes);
    }
}
