package com.gamergaming.taczweaponblueprints.progression;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import com.tacz.guns.crafting.GunSmithTableIngredient;
import it.unimi.dsi.fastutil.ints.Int2IntArrayMap;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class WorkbenchIngredientPlanTest {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static GunSmithTableIngredient stone() {
        return new GunSmithTableIngredient(Ingredient.of(Items.COBBLESTONE), 2);
    }

    @Test void repeatedRowsCannotSpendTheSameStackTwice() {
        var inventory = new ItemStackHandler(2);
        var inputs = List.of(stone(), stone());
        var nativePlan = new Int2IntArrayMap();
        nativePlan.put(0, 2);
        inventory.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 2));
        assertFalse(WorkbenchIngredientPlan.reconcile(inputs, inventory, nativePlan));
        assertEquals(2, inventory.getStackInSlot(0).getCount());
        assertEquals(2, nativePlan.get(0));
        inventory.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 4));
        assertTrue(WorkbenchIngredientPlan.reconcile(inputs, inventory, nativePlan));
        assertEquals(4, nativePlan.get(0));
        assertEquals(4, inventory.getStackInSlot(0).getCount(), "planning alone does not remove items");
    }

    @Test void broadFirstRowCanMoveToAnotherItemAndSplitAcrossSlots() {
        var inventory = new ItemStackHandler(3);
        inventory.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 2));
        inventory.setStackInSlot(1, new ItemStack(Items.STONE, 1));
        inventory.setStackInSlot(2, new ItemStack(Items.STONE, 1));
        var broad = new GunSmithTableIngredient(Ingredient.of(Items.COBBLESTONE, Items.STONE), 2);
        var nativePlan = new Int2IntArrayMap();
        nativePlan.put(0, 2);
        assertTrue(WorkbenchIngredientPlan.reconcile(List.of(broad, stone()), inventory, nativePlan));
        assertEquals(2, nativePlan.get(0));
        assertEquals(1, nativePlan.get(1));
        assertEquals(1, nativePlan.get(2));
        assertTrue(WorkbenchIngredientPlan.reconcile(List.of(broad, stone()), inventory, nativePlan));
        assertEquals(3, nativePlan.size());
    }

    @Test void aSlotThatCannotSupplyTheFullAmountCancelsBeforeChangingAnything() {
        var inventory = new ItemStackHandler(1) {
            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                assertTrue(simulate);
                return ItemStack.EMPTY;
            }
        };
        inventory.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 4));
        var nativePlan = new Int2IntArrayMap();
        nativePlan.put(0, 2);
        assertFalse(WorkbenchIngredientPlan.reconcile(List.of(stone(), stone()), inventory, nativePlan));
        assertEquals(2, nativePlan.get(0));
        assertEquals(4, inventory.getStackInSlot(0).getCount());
    }

    private static Int2IntArrayMap plan(int... amounts) {
        var map = new Int2IntArrayMap();
        for (int i = 0; i < amounts.length; i++) map.put(i, amounts[i]);
        return map;
    }

    @Test void aVisibleButLockedSlotCannotPayEvenWhenTheNativeTotalMatches() {
        var inventory = new ItemStackHandler(3) {
            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                assertTrue(simulate, "an incomplete plan must not start extraction");
                return slot == 0 ? ItemStack.EMPTY : super.extractItem(slot, amount, true);
            }
        };
        inventory.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 2));
        inventory.setStackInSlot(1, new ItemStack(Items.STONE, 2));
        var other = new GunSmithTableIngredient(Ingredient.of(Items.STONE), 2);
        assertFalse(WorkbenchIngredientPlan.consume(List.of(stone()), inventory, plan(2), s -> fail()));
        assertFalse(WorkbenchIngredientPlan.consume(List.of(stone(), other), inventory, plan(2, 2), s -> fail()));
        assertEquals(2, inventory.getStackInSlot(1).getCount());
    }

    @Test void lockedSlotsCanBeSkippedForBothSingleAndOverlappingRows() {
        var inventory = new ItemStackHandler(2) {
            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return slot == 0 ? ItemStack.EMPTY : super.extractItem(slot, amount, simulate);
            }
        };
        inventory.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 4));
        inventory.setStackInSlot(1, new ItemStack(Items.COBBLESTONE, 6));
        var deductions = plan(2);
        assertTrue(WorkbenchIngredientPlan.consume(List.of(stone()), inventory, deductions, s -> fail()));
        assertTrue(deductions.isEmpty(), "native loop must not charge a second time");
        assertEquals(4, inventory.getStackInSlot(1).getCount());
        assertTrue(WorkbenchIngredientPlan.consume(List.of(stone(), stone()), inventory, plan(2), s -> fail()));
        assertEquals(4, inventory.getStackInSlot(0).getCount());
        assertTrue(inventory.getStackInSlot(1).isEmpty());
    }

    @Test void partialAvailabilitySplitsAcrossSlotsAndZeroDeductionsAreIgnored() {
        var inventory = new ItemStackHandler(3) {
            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                assertTrue(amount > 0);
                return super.extractItem(slot, Math.min(amount, 1), simulate);
            }
        };
        inventory.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 3));
        inventory.setStackInSlot(1, new ItemStack(Items.COBBLESTONE));
        assertTrue(WorkbenchIngredientPlan.consume(List.of(stone()), inventory, plan(2, 0), s -> fail()));
        assertEquals(2, inventory.getStackInSlot(0).getCount());
        assertTrue(inventory.getStackInSlot(1).isEmpty());
    }

    @Test void aShortRealWithdrawalRefundsBothTheEarlierAndPartialStacks() {
        for (boolean acceptsReturn : List.of(true, false)) {
            var inventory = new ItemStackHandler(2) {
                @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                    return super.extractItem(slot, slot == 1 && !simulate ? 1 : amount, simulate);
                }
                @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                    return acceptsReturn ? super.insertItem(slot, stack, simulate) : stack;
                }
            };
            inventory.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 2));
            inventory.setStackInSlot(1, new ItemStack(Items.STONE, 2));
            var other = new GunSmithTableIngredient(Ingredient.of(Items.STONE), 2);
            var refunded = new java.util.ArrayList<ItemStack>();
            assertFalse(WorkbenchIngredientPlan.consume(List.of(stone(), other), inventory, plan(2, 2), refunded::add));
            assertEquals(acceptsReturn ? 2 : 0, inventory.getStackInSlot(0).getCount());
            assertEquals(acceptsReturn ? 2 : 1, inventory.getStackInSlot(1).getCount());
            assertEquals(acceptsReturn ? 0 : 3, refunded.stream().mapToInt(ItemStack::getCount).sum());
        }
    }

    @Test void aDifferentItemCannotPayTheSameCount() {
        var inventory = new ItemStackHandler(1) {
            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                assertTrue(simulate);
                return new ItemStack(Items.STONE, amount);
            }
        };
        inventory.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 2));
        assertFalse(WorkbenchIngredientPlan.consume(List.of(stone()), inventory, plan(2), s -> fail()));
    }
}
