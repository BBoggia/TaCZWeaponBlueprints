package com.gamergaming.taczweaponblueprints.research.designer;

import java.util.*;
import com.gamergaming.taczweaponblueprints.capabilities.PlayerRecipeData;
import com.gamergaming.taczweaponblueprints.progression.*;
import com.gamergaming.taczweaponblueprints.progression.project.*;
import com.gamergaming.taczweaponblueprints.research.catalog.*;
import net.minecraft.resources.ResourceLocation;

/** A scenario has no server, persistent ledger, live container or callbacks. */
public final class DesignerProjectSimulation {
    private DesignerProjectSimulation() {}
    public record Input(DesignerSimulation.State state, Map<String,Integer> fragments, ProjectKnowledge knowledge) {
        public Input { fragments = Map.copyOf(fragments); }
    }
    public record Result(Optional<ProjectPlanner.Plan> plan, Optional<Input> after, List<String> notes) {
        public Result { notes = List.copyOf(notes); }
    }

    public static Result test(ResearchDesignerProject project, ResearchDesignerCapture capture, String id, Input input) {
        var context = new DesignerCapturedContext(capture);
        var candidate = DesignerResearchProperties.evaluate(project, context);
        return run(candidate, context, id, input, null);
    }

    static Result run(ResearchDesignerCompiler.Candidate candidate, DesignerCapturedContext context,
            String id, Input input, ResearchDesignerPreview.Evaluation evaluation) {
        var capture = context.capture();
        var catalog = DesignerProjects.resolve(candidate.snapshot(), context, candidate.profile().toString());
        var target = new ResearchNodeId(candidate.profile(), ResourceLocation.parse(id));
        var node = catalog.active().orElseThrow().nodes().get(target);
        if (node == null || evaluation == null && node.definition().isEmpty()) throw new IllegalArgumentException("Save the project before testing.");
        var state = input.state();
        var config = DesignerCapturedSettings.progression(capture, candidate.profile());
        var features = DesignerCapturedSettings.features(capture);
        var player = new PlayerRecipeData();
        state.learned().forEach(player::addBlueprint);
        state.discovered().forEach(player::discoverBlueprint);
        player.setResearchPoints(state.points());
        player.replaceProjects(input.knowledge());
        player.replaceSupplementalProgression(input.fragments(), Map.of());
        if (!player.getArchivedBlueprintFragments().equals(input.fragments()) || !player.projects().equals(input.knowledge()))
            throw new IllegalArgumentException("Invalid test knowledge or fragment count.");
        var preview = evaluation != null ? evaluation : ResearchDesignerPreview.evaluate(candidate, context.catalog(),
                new ResearchDesignerPreview.Scenario(config, features, player, context::blocked, context::exempt, Optional.empty(), state.creative()));
        var notes = new LinkedHashSet<String>();
        notes.add("State " + new ProjectProgress(catalog, player).state(node).status());
        var profile = candidate.snapshot().profiles().get(candidate.profile());
        java.util.function.Predicate<ResourceLocation> disclosed = key -> {
            var policy = preview.policies().get(key);
            return policy != null && policy.journalEnabled() && !policy.blocked()
                    && !context.exempt(key) && !state.exempt().contains(key.toString())
                    && policy.visibility().revealsExactPolicy();
        };
        var rules = new ProjectPlanner.Rules((step, grants) -> {
            if (state.resultMode().learnsDirectly() && ProjectPrice.needsPrice(step)
                    && (step.grants().isEmpty() || !grants.isEmpty())) {
                notes.add("No active price. Add a supported cost or enable free research.");
                return false;
            }
            if (features.enforceResearchTiers() && !(state.creative() && features.creativeBypassesWorkbenchTiers())
                    && state.bench() < step.tier()) {
                notes.add("Requires a tier " + step.tier() + " Research Bench.");
                return false;
            }
            if (!step.visibility().allowsServerSelection() && (grants.isEmpty() || grants.stream().anyMatch(g ->
                    g.type() != UnlockKey.Type.BLUEPRINT || !player.hasDiscoveredBlueprint(g.id().toString())))) return false;
            for (var grant : grants) {
                if (grant.type() == UnlockKey.Type.PERMISSION) {
                    if (catalog.permissionOutput(grant).isEmpty()) return false;
                    continue;
                }
                var policy = preview.policies().get(grant.id());
                var tier = preview.progression().policy(candidate.profile(), grant.id()).orElse(null);
                if (policy != null && !policy.researchEnabled() && !player.hasBlueprint(grant.id().toString())) {
                    notes.add("Research is disabled for " + grant.id());
                    return false;
                }
                if (tier == null || policy == null || !policy.available() || policy.blocked()
                        || state.exempt().contains(grant.id().toString()) || context.exempt(grant.id())
                        || policy.requiresDiscovery() && !policy.discovered() || !policy.visibility().allowsServerSelection()) {
                    notes.add("Unavailable or undiscovered reward " + grant.id());
                    return false;
                }
                if (!tier.gates().allOf().isEmpty() && !(state.creative() && features.creativeBypassesProgressionGates())) {
                    notes.add("World conditions cannot be verified for " + grant.id());
                    return false;
                }
            }
            return true;
        }, ProjectPlanner.costBypass(state.creative(), config.creativeBypassesResearchCost(),
                        profile.creativeBypassesCost(), preview.policies()::get),
                bp -> preview.progression().policy(candidate.profile(), bp).map(p -> p.fragments()).orElse(null))
                .disclosedTo(disclosed);
        if (!node.visibleTo(disclosed)) {
            notes.add("Players cannot select this node. Check project, profile, Journal and reward visibility.");
            return new Result(Optional.empty(), Optional.empty(), List.copyOf(notes));
        }
        var plan = ProjectPlanner.plan(catalog, player, target, state.resultMode(), rules);
        if (plan.isEmpty()) {
            notes.add("No valid route. Check requirements, acquisition rules and document settings.");
            return new Result(plan, Optional.empty(), List.copyOf(notes));
        }
        var route = plan.get();
        if (route.steps().stream().anyMatch(step -> !step.node().visibleTo(disclosed))) {
            notes.add("This route contains a hidden prerequisite. Players cannot select it.");
            return new Result(Optional.empty(), Optional.empty(), List.copyOf(notes));
        }
        notes.add("Route " + route.steps().stream().map(step -> step.node().identity().id()).toList());
        notes.add(route.action() + " · " + route.points() + " " + config.currencyPolicy().kind() + " · " + route.materials());
        notes.add("Rewards " + route.grants());
        var allocation = ResearchDesignerPreview.allocateQuote(new ResearchPathUnlockPlanner.RouteQuote(
                route.points(), route.materials(), false), config.currencyPolicy(), state.points(), state.inventory())
                .filter(ResearchIngredientPlanner.Allocation::complete);
        if (allocation.isEmpty()) {
            notes.add("The test inventory cannot cover this payment.");
            return new Result(plan, Optional.empty(), List.copyOf(notes));
        }
        var slots = new ArrayList<ResearchIngredientPlanner.SlotFact>();
        for (int i = 0; i < state.inventory().size(); i++) {
            var slot = state.inventory().get(i);
            slots.add(new ResearchIngredientPlanner.SlotFact(slot.item(), slot.count() - allocation.get().decrement(i), slot.tags()));
        }
        var result = ProjectTransaction.simulate(route, catalog, config.currencyPolicy(), player);
        var outputs = new ArrayList<>(state.outputs());
        if (route.prints()) {
            outputs.add(id);
            notes.add("Print one document. Test output space and delivery in game.");
        }
        var next = new DesignerSimulation.State(result.getLearnedBlueprints(), result.getDiscoveredBlueprints(),
                state.exempt(), slots, result.getResearchPoints(), state.bench(), state.creative(), state.resultMode(), outputs, result.projects());
        notes.add("Payment passed. Learned " + (next.learned().size() - state.learned().size()) + " blueprints.");
        return new Result(plan, Optional.of(new Input(next, result.getArchivedBlueprintFragments(), result.projects())), List.copyOf(notes));
    }
}
