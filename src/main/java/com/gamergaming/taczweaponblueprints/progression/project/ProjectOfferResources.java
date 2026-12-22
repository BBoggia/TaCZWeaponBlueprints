package com.gamergaming.taczweaponblueprints.progression.project;

import java.util.List;
import com.gamergaming.taczweaponblueprints.progression.ResearchIngredientPlanner;
import com.gamergaming.taczweaponblueprints.progression.currency.ResearchCurrencyPolicy;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Tracks the inputs of a quote. The transaction still snapshots every slot at commit. */
final class ProjectOfferResources {
    private final List<ItemStack> quoted;
    private final List<ResearchIngredientPlanner.Requirement> requirements;
    private final Item currency;
    private final boolean needsFreeSlot;
    private final boolean space;
    // Bound repeated comparisons to one classification per item while this offer is open.
    private final java.util.Map<Item, Boolean> inputs = new java.util.IdentityHashMap<>();

    ProjectOfferResources(List<ItemStack> snapshot, ResearchCurrencyPolicy policy,
            List<ResearchIngredientPlanner.Requirement> requirements, boolean needsFreeSlot) {
        this.quoted = snapshot;
        this.requirements = requirements;
        this.currency = policy.physicalUnit().map(ItemStack::getItem).orElse(null);
        this.needsFreeSlot = needsFreeSlot;
        this.space = needsFreeSlot && snapshot.stream().anyMatch(ItemStack::isEmpty);
    }

    boolean matches(List<ItemStack> current) {
        if (current.size() != quoted.size()) return false;
        boolean free = false;
        for (int i = 0; i < current.size(); i++) {
            var before = quoted.get(i);
            var now = current.get(i);
            free |= now.isEmpty();
            // Preserve exact stacks and slot order for every possible payment, including
            // alternatives. Moving an unrelated item cannot change the allocation.
            if (!ItemStack.matches(before, now) && (input(before) || input(now))) return false;
        }
        return !needsFreeSlot || free == space;
    }

    private boolean input(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (stack.getItem() == currency) return true;
        return inputs.computeIfAbsent(stack.getItem(), ignored -> matchesMaterial(stack));
    }

    private boolean matchesMaterial(ItemStack stack) {
        for (var requirement : requirements)
            if (ResearchIngredientPlanner.matches(stack, requirement)) return true;
        return false;
    }
}
