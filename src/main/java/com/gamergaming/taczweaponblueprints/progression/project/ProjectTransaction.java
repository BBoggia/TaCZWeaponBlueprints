package com.gamergaming.taczweaponblueprints.progression.project;

import java.util.*;
import com.gamergaming.taczweaponblueprints.capabilities.*;
import com.gamergaming.taczweaponblueprints.progression.ResearchPointAwardDispatcher.BlueprintTransition;
import com.gamergaming.taczweaponblueprints.progression.currency.*;
import com.gamergaming.taczweaponblueprints.progression.ResearchIngredientPlanner.Requirement;
import com.gamergaming.taczweaponblueprints.research.catalog.*;
import com.gamergaming.taczweaponblueprints.progression.project.ProjectPlanner.*;
import net.minecraft.world.item.ItemStack;

/** Commit only a server-rebuilt offer. Notification failures occur outside the rollback boundary. */
public final class ProjectTransaction {
    /** Apply only to a private copy. No inventory, ledger or network side effects. */
    public static PlayerRecipeData simulate(Plan plan, ResearchCatalogPublication catalog,
            ResearchCurrencyPolicy currency, IPlayerRecipeData seed) {
        var copy = new PlayerRecipeData();
        seed.getLearnedBlueprints().forEach(copy::addBlueprint);
        seed.getDiscoveredBlueprints().forEach(copy::discoverBlueprint);
        copy.setResearchPoints(seed.getResearchPoints());
        copy.replaceSupplementalProgression(seed.getArchivedBlueprintFragments(), Map.of());
        copy.replaceProjects(seed.projects());
        apply(plan, catalog, currency, copy);
        return copy;
    }

    private ProjectTransaction() {}

    interface Transfer {
        default ItemStack output() { return ItemStack.EMPTY; }
        void commit();
        void restore();
    }

    record Receipt(ResearchNodeId target, Action action, int paid, int balance,
            List<UnlockKey> grants, List<BlueprintTransition> transitions) {
        Receipt { grants = List.copyOf(grants); transitions = List.copyOf(transitions); }
    }

    static boolean matches(List<ItemStack> a, List<ItemStack> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (!ItemStack.matches(a.get(i), b.get(i))) return false;
        return true;
    }

    static List<ItemStack> snapshot(List<ItemStack> stacks) {
        return stacks.stream().map(ItemStack::copy).toList();
    }

    private static void install(List<ItemStack> slots, List<ItemStack> expected) {
        for (int i = 0; i < expected.size(); i++) {
            if (!ItemStack.matches(slots.get(i), expected.get(i))) slots.set(i, expected.get(i).copy());
        }
        require(matches(slots, expected));
    }

    private static void require(boolean ok) {
        if (!ok) throw new IllegalStateException("Project transaction failed validation");
    }

    private static List<BlueprintTransition> apply(Plan plan, ResearchCatalogPublication catalog,
            ResearchCurrencyPolicy currency, IPlayerRecipeData data) {
        require(ResearchCurrencyPayments.debitBank(currency, data, plan.points()));
        if (plan.prints()) return List.of();
        var transitions = new ArrayList<BlueprintTransition>();
        var previous = data.projects();
        var permissions = new LinkedHashMap<>(previous.permissions());
        var confirmations = new LinkedHashMap<>(previous.confirmations());
        for (var step : plan.steps()) {
            step.price().discounts().forEach((id, use) -> {
                var mutation = PlayerProgressValueMutation.Request.commit(id.toString(), use.stored(), use.stored() - use.consumed());
                require(data.applyArchivedFragmentMutation(mutation).successful());
            });
            for (var key : step.grants()) {
                if (key.type() == UnlockKey.Type.PERMISSION) {
                    var output = catalog.permissionOutput(key).orElseThrow();
                    require(permissions.putIfAbsent(key.id(), output) == null);
                } else {
                    var binding = catalog.canonical(key).orElseThrow();
                    var result = data.applyBlueprintLearning(BlueprintLearningMutation.Request.commit(
                            key.id().toString(), binding.recipe().toString()));
                    require(result.committed() && result.learnedChanged());
                    transitions.add(new BlueprintTransition(key.id(), result.discoveredChanged(), true));
                }
            }
            if (ProjectProgress.manual(step.node())) {
                boolean all = step.node().grants().stream().allMatch(k -> k.type() == UnlockKey.Type.BLUEPRINT
                        ? data.hasBlueprint(k.id().toString())
                        : catalog.permissionOutput(k).filter(v -> v.equals(permissions.get(k.id()))).isPresent());
                if (all) confirmations.put(step.node().identity(), ProjectProgress.stamp(step.node()));
            }
        }
        var next = new ProjectKnowledge(permissions, confirmations, previous.recent())
                .withBatch(plan.target(), plan.steps().size(), plan.grants());
        require(data.replaceProjects(next) && next.equals(data.projects()));
        if (!transitions.isEmpty()) {
            var ids = transitions.stream().map(t -> t.blueprintId().toString()).toList();
            // Older journals can display only a blueprint. Prefer the selected node's
            // own reward when there is one. The typed batch above keeps the exact target.
            var representative = plan.steps().stream().filter(step -> step.node().identity().equals(plan.target()))
                    .flatMap(step -> step.grants().stream()).filter(key -> key.type() == UnlockKey.Type.BLUEPRINT)
                    .map(key -> key.id().toString()).findFirst().orElse(ids.get(0));
            require(data.recordRecentUnlockBatch(RecentBlueprintUnlockBatch.Source.TREE_RESEARCH, representative, ids));
        }
        return transitions;
    }

    static boolean canCommit(Plan plan, ResearchCatalogPublication catalog, ResearchCurrencyPolicy currency,
            IPlayerRecipeData data, List<ItemStack> inventory) {
        return assess(plan, catalog, currency, data, inventory, plan.materials()).refusal().isEmpty();
    }

    record Assessment(Optional<ProjectPlanner.Failure> refusal, boolean needsFreeSlot) {
        static Assessment denied(ProjectPlanner.Failure failure) {
            return new Assessment(Optional.of(failure), failure == ProjectPlanner.Failure.OUTPUT);
        }
    }

    static Assessment assess(Plan plan, ResearchCatalogPublication catalog,
            ResearchCurrencyPolicy currency, IPlayerRecipeData data, List<ItemStack> inventory,
            List<Requirement> materials) {
        try {
            var simulation = new PlayerRecipeData();
            var before = data.serializeNBT().copy();
            simulation.deserializeNBT(before.copy());
            if (!before.equals(simulation.serializeNBT())) return Assessment.denied(ProjectPlanner.Failure.CAPACITY);
            var payment = ResearchCurrencyPayments.plan(currency, inventory, simulation, plan.points(), materials);
            if (payment.isEmpty()) return Assessment.denied(ProjectPlanner.Failure.PAYMENT);
            boolean needsFreeSlot = plan.prints();
            if (needsFreeSlot) {
                // A stack consumed in full makes room for the document even in a full inventory.
                var after = payment.get().applyToCopies(inventory);
                for (int i = 0; i < inventory.size(); i++) {
                    if (!inventory.get(i).isEmpty() && after.get(i).isEmpty()) {
                        needsFreeSlot = false;
                        break;
                    }
                }
                if (needsFreeSlot && after.stream().noneMatch(ItemStack::isEmpty))
                    return Assessment.denied(ProjectPlanner.Failure.OUTPUT);
            }
            apply(plan, catalog, currency, simulation);
            return new Assessment(Optional.empty(), needsFreeSlot);
        } catch (RuntimeException denied) {
            return Assessment.denied(ProjectPlanner.Failure.CAPACITY);
        }
    }

    static Optional<Receipt> execute(Plan plan, ResearchCatalogPublication catalog,
            ResearchCurrencyPolicy currency, IPlayerRecipeData data, List<ItemStack> inventory, Transfer transfer) {
        if (catalog.revision() != plan.revision() || !catalog.activeProfile().equals(plan.target().profile())
                || (plan.prints() || plan.action() == Action.STUDY) != (transfer != null)) return Optional.empty();
        var before = data.serializeNBT().copy();
        var slots = snapshot(inventory);
        var simulation = new PlayerRecipeData();
        simulation.deserializeNBT(before.copy());
        if (!simulation.serializeNBT().equals(before)) return Optional.empty();
        List<ItemStack> after;
        List<BlueprintTransition> expected;
        try {
            var payment = ResearchCurrencyPayments.plan(currency, slots, simulation, plan.points(), plan.materials()).orElseThrow();
            after = new ArrayList<>(payment.applyToCopies(slots));
            if (plan.prints()) {
                ItemStack output = transfer.output();
                require(!output.isEmpty() && output.getCount() == 1);
                int free = 0;
                while (free < after.size() && !after.get(free).isEmpty()) free++;
                require(free < after.size());
                after.set(free, output.copy());
            }
            expected = apply(plan, catalog, currency, simulation);
        } catch (RuntimeException refused) {
            return Optional.empty();
        }
        if (!before.equals(data.serializeNBT()) || !matches(inventory, slots)) return Optional.empty();
        boolean transferred = false;
        try {
            var transitions = apply(plan, catalog, currency, data);
            require(expected.equals(transitions) && matches(inventory, slots));
            install(inventory, after);
            var receipt = new Receipt(plan.target(), plan.action(), plan.points(),
                    ResearchCurrencyPayments.balance(currency, inventory, data),
                    plan.prints() ? List.of() : plan.grants(), transitions);
            if (transfer != null) {
                transferred = true;
                transfer.commit();
            }
            require(data.serializeNBT().equals(simulation.serializeNBT()));
            if (plan.action() != Action.STUDY) require(matches(inventory, after));
            return Optional.of(receipt);
        } catch (RuntimeException failure) {
            try {
                if (transferred) transfer.restore();
            } finally {
                try { install(inventory, slots); }
                finally { data.deserializeNBT(before.copy()); }
            }
            if (!before.equals(data.serializeNBT()) || !matches(inventory, slots))
                throw new IllegalStateException("Failed to restore a project transaction", failure);
            return Optional.empty();
        }
    }
}
