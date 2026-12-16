package com.gamergaming.taczweaponblueprints.progression;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.tacz.guns.crafting.GunSmithTableIngredient;

import it.unimi.dsi.fastutil.ints.Int2IntArrayMap;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/** Validate TaCZ's slot deductions and charge each survival craft exactly once. */
public final class WorkbenchIngredientPlan {
    private WorkbenchIngredientPlan() { }

    private record Withdrawal(int slot, ItemStack stack) { }

    /** Dry run. Leave the original deductions intact if no complete plan exists. */
    public static boolean reconcile(List<GunSmithTableIngredient> inputs, IItemHandler inventory,
            Int2IntArrayMap deductions) {
        return prepare(inputs, inventory, deductions, new ArrayList<>());
    }

    public static boolean consume(List<GunSmithTableIngredient> inputs, IItemHandler inventory,
            Int2IntArrayMap deductions, Consumer<ItemStack> returnRemainder) {
        var expected = new ArrayList<Withdrawal>();
        if (!prepare(inputs, inventory, deductions, expected)) return false;

        // A handler can change between simulation and extraction, including as
        // a side effect of another slot changing. Refund only actual returns.
        var removed = new ArrayList<Withdrawal>(expected.size());
        boolean paid = false;
        try {
            for (var entry : expected) {
                int amount = entry.stack().getCount();
                var stack = inventory.extractItem(entry.slot(), amount, false);
                if (!stack.isEmpty()) removed.add(new Withdrawal(entry.slot(), stack));
                if (stack.getCount() != amount || !same(entry.stack(), stack)) return false;
            }
            // The native loop ignores extractItem's return value. It must see
            // an empty map now that we have verified every real withdrawal.
            deductions.clear();
            paid = true;
            return true;
        } finally {
            if (!paid) {
                for (int i = removed.size() - 1; i >= 0; i--) {
                    var entry = removed.get(i);
                    var rest = inventory.insertItem(entry.slot(), entry.stack(), false);
                    if (!rest.isEmpty()) returnRemainder.accept(rest);
                }
            }
        }
    }

    private static boolean prepare(List<GunSmithTableIngredient> inputs, IItemHandler inventory,
            Int2IntArrayMap deductions, List<Withdrawal> expected) {
        long required = 0;
        for (var input : inputs) {
            if (input.getCount() <= 0) return false;
            required += input.getCount();
        }
        int slots = inventory.getSlots();
        long planned = 0;
        for (var entry : deductions.int2IntEntrySet()) {
            if (entry.getIntKey() < 0 || entry.getIntKey() >= slots || entry.getIntValue() < 0) return false;
            planned += entry.getIntValue();
        }
        // TaCZ has matched each row. Overwriting a positive slot deduction
        // reduces the sum. Ordinary crafts only need to probe the chosen slots.
        if (planned == required && simulate(inventory, deductions, expected)) return true;
        if (planned > required || slots <= 0 || slots > 256 || inputs.size() > 4096
                || (long) slots * inputs.size() > 262144) return false;

        var stacks = new ArrayList<ItemStack>(slots);
        for (int slot = 0; slot < slots; slot++) {
            var visible = inventory.getStackInSlot(slot);
            var available = visible.isEmpty() ? ItemStack.EMPTY : inventory.extractItem(slot, visible.getCount(), true);
            stacks.add(!available.isEmpty() && available.getCount() <= visible.getCount() && same(visible, available)
                    ? available : ItemStack.EMPTY);
        }
        var result = ResearchIngredientPlanner.allocation(stacks, inputs, GunSmithTableIngredient::getCount,
                ItemStack::getCount, (stack, input) -> !stack.isEmpty() && input.getIngredient().test(stack));
        if (result.isEmpty() || !result.get().complete()) return false;

        var replacement = new Int2IntArrayMap();
        for (int slot = 0; slot < slots; slot++) {
            int amount = result.get().decrement(slot);
            if (amount > 0) replacement.put(slot, amount);
        }
        expected.clear();
        if (!simulate(inventory, replacement, expected)) return false;
        deductions.clear();
        deductions.putAll(replacement);
        return true;
    }

    private static boolean simulate(IItemHandler inventory, Int2IntArrayMap plan, List<Withdrawal> expected) {
        for (var entry : plan.int2IntEntrySet()) {
            int amount = entry.getIntValue();
            if (amount == 0) continue;
            int slot = entry.getIntKey();
            var visible = inventory.getStackInSlot(slot);
            if (visible.getCount() < amount) return false;
            var supplied = inventory.extractItem(slot, amount, true);
            if (supplied.getCount() != amount || !same(visible, supplied)) return false;
            expected.add(new Withdrawal(slot, supplied.copy()));
        }
        return true;
    }

    private static boolean same(ItemStack left, ItemStack right) {
        return ItemStack.isSameItemSameComponents(left, right);
    }
}
