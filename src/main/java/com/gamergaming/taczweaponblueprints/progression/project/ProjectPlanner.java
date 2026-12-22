package com.gamergaming.taczweaponblueprints.progression.project;

import java.util.*;
import java.util.function.*;
import com.gamergaming.taczweaponblueprints.capabilities.*;
import com.gamergaming.taczweaponblueprints.progression.*;
import com.gamergaming.taczweaponblueprints.progression.currency.ResearchCurrencyPayments;
import com.gamergaming.taczweaponblueprints.progression.fragment.BlueprintFragmentPolicy;
import com.gamergaming.taczweaponblueprints.research.catalog.*;
import com.gamergaming.taczweaponblueprints.research.catalog.ResearchNodeDefinition.*;
import com.gamergaming.taczweaponblueprints.research.catalog.ResolvedResearchCatalog.Node;
import com.gamergaming.taczweaponblueprints.resource.research.*;
import net.minecraft.resources.ResourceLocation;

/** Project typed conditions onto the existing bounded shortest-path solver. Only node IDs enter that solver. */
public final class ProjectPlanner {
    private ProjectPlanner() {}

    public enum Action { LEARN, PRINT, COPY, STUDY }
    public record Rules(BiPredicate<Node,List<UnlockKey>> eligible, Predicate<Node> creativeBypass,
            Function<ResourceLocation, BlueprintFragmentPolicy> fragments) {
        /** Filter before route selection so a hidden alternative cannot crowd out a usable one. */
        public Rules disclosedTo(Predicate<ResourceLocation> disclosed) {
            return new Rules((node, grants) -> node.visibleTo(disclosed) && eligible.test(node, grants),
                    creativeBypass, fragments);
        }
    }

    /** Personal research is free only with both server and datapack consent. */
    public static Predicate<Node> costBypass(boolean creative, boolean serverAllows, boolean profileAllows,
            Function<ResourceLocation, BlueprintResearchPolicy> individualPolicy) {
        if (!creative || !serverAllows) return ignored -> false;
        return node -> node.classic().isPresent()
                ? individualPolicy.apply(node.identity().id()).creativeBypassesCost() : profileAllows;
    }

    public record Step(Node node, List<UnlockKey> grants, ProjectPrice.Quote price) {
        public Step { grants = List.copyOf(grants); }
    }

    /** The original typed condition, including the group before projection and deduplication. */
    public record Choice(ResearchNodeId dependent, int group, NodeRequirement condition) {}

    public enum Failure { UNAVAILABLE, EXTERNAL, COMPLETE, PREREQUISITE, TIER, BLOCKED, LARGE,
        INVISIBLE, UNSUPPORTED, CHANGED, BUSY, PAYMENT, OUTPUT, CAPACITY }
    public record Evaluation<T>(Optional<T> value, Optional<Failure> failure) {
        public Evaluation {
            if (value.isPresent() == failure.isPresent()) throw new IllegalArgumentException("Invalid research decision");
        }
        public static <T> Evaluation<T> refused(Failure reason) {
            return new Evaluation<>(Optional.empty(), Optional.of(reason));
        }
        public static <T> Evaluation<T> accepted(T value) {
            return new Evaluation<>(Optional.of(value), Optional.empty());
        }
    }

    public record Plan(long revision, ResearchNodeId target, Action action, List<Step> steps, List<Choice> choices) {
        public Plan(long revision, ResearchNodeId target, Action action, List<Step> steps) {
            this(revision, target, action, steps, List.of());
        }
        public Plan {
            choices = List.copyOf(choices);
            steps = List.copyOf(steps);
            if (steps.isEmpty() || steps.size() > ResearchPathUnlockPlanner.MAX_UNLOCKS_PER_PURCHASE
                    || steps.stream().map(s -> s.node().identity()).distinct().count() != steps.size()
                    || steps.stream().noneMatch(s -> s.node().identity().equals(target))
                    || steps.stream().anyMatch(s -> !s.node().identity().profile().equals(target.profile()))
                    || action != Action.LEARN && steps.size() != 1)
                throw new IllegalArgumentException("Invalid project path");
            var keys = steps.stream().flatMap(s -> s.grants().stream()).toList();
            if (keys.size() > ResearchPathUnlockPlanner.MAX_UNLOCKS_PER_PURCHASE || keys.stream().distinct().count() != keys.size()
                    || steps.stream().mapToLong(s -> s.price().cost().points()).sum() > PlayerProgressionLimits.MAX_RESEARCH_POINTS)
                throw new IllegalArgumentException("Project path exceeds grant or price limit");
        }

        public List<UnlockKey> grants() { return steps.stream().flatMap(s -> s.grants().stream()).toList(); }
        public int points() { return steps.stream().mapToInt(s -> s.price().cost().points()).sum(); }
        public List<ResearchIngredientPlanner.Requirement> materials() {
            return steps.stream().flatMap(s -> ResearchCurrencyPayments.materials(s.price().cost()).stream()).toList();
        }
        public boolean prints() { return action == Action.PRINT || action == Action.COPY; }
    }

    public static Optional<Plan> plan(ResearchCatalogPublication publication, IPlayerRecipeData player,
            ResearchNodeId id, TreeResearchResultMode mode, Rules rules) {
        return evaluate(publication, player, id, mode, rules).value();
    }

    private record ProjectedGroup(int original, int projected, NodeRequirement satisfied,
            Map<ResourceLocation,NodeRequirement> owners) {}

    public static Evaluation<Plan> evaluate(ResearchCatalogPublication publication, IPlayerRecipeData player,
            ResearchNodeId id, TreeResearchResultMode mode, Rules rules) {
        var graph = publication.active().orElse(null);
        if (graph == null || id == null || mode == null) return Evaluation.refused(Failure.UNAVAILABLE);
        var target = graph.nodes().get(id);
        if (target == null || !target.available()) return Evaluation.refused(Failure.UNAVAILABLE);
        var progress = new ProjectProgress(publication, player);
        var state = progress.state(target);
        if (!state.external().isEmpty()) return Evaluation.refused(Failure.EXTERNAL);
        if (state.status() == ProjectProgress.Status.UNAVAILABLE) return Evaluation.refused(Failure.UNAVAILABLE);
        boolean print = mode.createsPhysicalBlueprint() && !target.grants().isEmpty()
                && state.status() != ProjectProgress.Status.CONFIRM;
        if (print) {
            var options = target.definition().map(ResearchNodeDefinition::options).orElse(ProjectOptions.DEFAULT);
            boolean copy = state.complete();
            if (copy && !options.reproduce()) return Evaluation.refused(Failure.COMPLETE);
            if (!progress.requirementsMet(target, true)) return Evaluation.refused(Failure.PREREQUISITE);
            var grants = ProjectProgress.transferable(target);
            if (grants.isEmpty() || !rules.eligible().test(target, grants)) return Evaluation.refused(Failure.UNAVAILABLE);
            var price = ProjectPrice.quote(target, grants, true, copy, false, Map.of(), rules.fragments());
            if (price.cost().points() == 0 && price.cost().ingredients().isEmpty() && !options.allowFreePrint())
                return Evaluation.refused(Failure.UNAVAILABLE);
            return Evaluation.accepted(new Plan(publication.revision(), id, copy ? Action.COPY : Action.PRINT,
                    List.of(new Step(target, grants, price))));
        }
        if (!state.purchasable()) return Evaluation.refused(Failure.COMPLETE);
        if (!rules.eligible().test(target, state.missing())) return Evaluation.refused(Failure.BLOCKED);

        // Do not confuse a blueprint with a project that happens to have the same string ID.
        // Classic learned supports retain their ancestry. Completed explicit links are discharged below.
        var projected = new PlayerRecipeData();
        for (var learned : player.getLearnedBlueprints()) {
            var owner = graph.owners().get(UnlockKey.blueprint(ResourceLocation.tryParse(learned)));
            if (owner != null && graph.nodes().get(owner).classic().isPresent()) projected.addBlueprint(owner.id().toString());
        }
        var projection = new HashMap<ResourceLocation, List<ProjectedGroup>>();
        var result = ResearchPathUnlockPlanner.plan(id.id(), projected,
                key -> project(graph, progress, projected, key, id, rules, mode, projection), key -> {
                    var owner = graph.nodes().get(new ResearchNodeId(graph.profile(), key));
                    return owner != null && owner.classic().map(ResolvedResearchCatalog.Classic::exempt).orElse(false);
                }, false);
        if (!result.successful()) return Evaluation.refused(switch (result.status()) {
            case PATH_TOO_LARGE, ROUTE_TOO_COMPLEX -> Failure.LARGE;
            case POLICY_UNAVAILABLE, TECH_TREE_UNAVAILABLE -> Failure.UNAVAILABLE;
            default -> Failure.PREREQUISITE;
        });
        var steps = new ArrayList<Step>();
        // The player accessor defensively sorts and copies the entire archive.
        var archived = player.getArchivedBlueprintFragments();
        int grantCount = 0;
        for (var selected : result.plan().orElseThrow().nodes()) {
            var node = graph.nodes().get(new ResearchNodeId(id.profile(), selected.blueprintId()));
            var missing = progress.state(node).missing();
            grantCount += missing.size();
            if (grantCount > ResearchPathUnlockPlanner.MAX_UNLOCKS_PER_PURCHASE) return Evaluation.refused(Failure.LARGE);
            var price = ProjectPrice.quote(node, missing, false, false, rules.creativeBypass().test(node),
                    archived, rules.fragments());
            steps.add(new Step(node, missing, price));
        }
        var solution = result.plan().orElseThrow().solution();
        var choices = new ArrayList<Choice>();
        record Group(ResourceLocation node, int index) {}
        var selected = new HashMap<Group,ResourceLocation>();
        for (var edge : solution.selectedRequirements()) {
            selected.put(new Group(edge.dependentId(), edge.groupOrdinal()), edge.prerequisiteId());
        }
        for (var support : solution.supportIds()) {
            for (var group : projection.getOrDefault(support, List.of())) {
                var choice = group.satisfied();
                if (choice == null) {
                    var prerequisite = selected.get(new Group(support, group.projected()));
                    if (prerequisite == null) continue; // Exempt supports have no payable edge.
                    choice = group.owners().get(prerequisite);
                    if (choice == null) return Evaluation.refused(Failure.UNAVAILABLE);
                }
                choices.add(new Choice(new ResearchNodeId(graph.profile(), support), group.original(), choice));
            }
        }
        return Evaluation.accepted(new Plan(publication.revision(), id, Action.LEARN, steps, choices));
    }

    private static BlueprintResearchPolicy project(ResolvedResearchCatalog graph, ProjectProgress progress,
            PlayerRecipeData projected, ResourceLocation key, ResearchNodeId target, Rules rules,
            TreeResearchResultMode mode, Map<ResourceLocation, List<ProjectedGroup>> projection) {
        var node = graph.nodes().get(new ResearchNodeId(graph.profile(), key));
        if (node == null) return null;
        var state = progress.state(node);
        boolean known = projected.hasBlueprint(key.toString());
        // Physical mode can directly confirm a milestone or known project, never teach its parents.
        // Prune here so a route through an already learned reward or an ordinary milestone can still win.
        if (mode.createsPhysicalBlueprint() && !state.missing().isEmpty()) return null;
        if (!known && (node.grants().isEmpty() || !state.missing().isEmpty()) && ProjectPrice.needsPrice(node)) return null;
        if (!known && (!state.purchasable() || !rules.eligible().test(node, state.missing())
                || (!node.identity().equals(target) && (node.mandatory()
                        || ProjectProgress.manual(node) && !node.grants().isEmpty())))) return null;
        Set<ResearchPrerequisiteGroup> groups = new LinkedHashSet<>();
        var resolved = new ArrayList<ProjectedGroup>();
        var pending = new LinkedHashMap<Integer,Map<ResourceLocation,NodeRequirement>>();
        for (var group : graph.purchaseRequirements(node.identity())) {
            int ordinal = node.requirements().indexOf(group);
            boolean gate = group.get(0).type() == NodeRequirement.Type.GATE;
            var knownRef = group.stream().filter(r -> (gate || r.isUnlock() || node.definition().isPresent())
                    && progress.satisfies(r)).findFirst();
            if (knownRef.isPresent()) {
                resolved.add(new ProjectedGroup(ordinal, -1, knownRef.get(), Map.of()));
                continue;
            }
            if (gate) return null;
            // Several authored groups can collapse to one solver group when rewards share an owner.
            var owners = new LinkedHashMap<ResourceLocation,NodeRequirement>();
            for (var ref : group) graph.dependency(ref).ifPresent(parent ->
                    owners.putIfAbsent(parent.identity().id(), ref));
            if (owners.isEmpty()) return null;
            pending.put(ordinal, owners);
            groups.add(new ResearchPrerequisiteGroup(List.copyOf(owners.keySet())));
        }
        var requirements = new ResearchRequirements(List.copyOf(groups));
        pending.forEach((ordinal, owners) -> resolved.add(new ProjectedGroup(ordinal,
                requirements.allOf().indexOf(new ResearchPrerequisiteGroup(List.copyOf(owners.keySet()))), null, owners)));
        projection.put(key, resolved);
        var price = ProjectPrice.quote(node, state.missing(), false, false,
                rules.creativeBypass().test(node), Map.of(), rules.fragments());
        return new BlueprintResearchPolicy(key, graph.profile(), true, false, true, known,
                projected.hasDiscoveredBlueprint(key.toString()), 0, PlayerProgressionLimits.MAX_RESEARCH_POINTS,
                groups.isEmpty(), true, true, JournalVisibility.FULL, true, false, false, 0, price.cost(), false,
                requirements, requirements.conservativeAlternatives(), false, false,
                Optional.empty(), BlueprintResearchTarget.MatchSpecificity.NONE);
    }
}
