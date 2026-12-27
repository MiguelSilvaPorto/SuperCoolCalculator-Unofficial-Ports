package io.github.miguelsilvaporto.sccport.craft;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;

class CraftHugeOrderTest {

    @Test
    void executorMovesOneMillionItemsAcrossAThousandChestsWithLinearSlotReads() {
        Item base = TestItems.item();
        Item result = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(CraftRecipe.of(TestItems.stack(result, 1), Ingredient.of(TestItems.stack(base, 1))));

        Map<ItemKey, Long> stock = CraftTestUtil.stock(TestItems.stack(base, 1_000_000));
        CraftPlan plan = CraftPlanner.plan(TestItems.stack(result, 1), 1_000_000L, stock, source);
        assertTrue(plan.isPossible(), String.valueOf(plan.getProblem()));
        assertEquals(
            1,
            plan.getSteps()
                .size());
        assertEquals(
            1_000_000L,
            plan.getSteps()
                .get(0)
                .getTimes());

        List<CountingInventory> chests = new ArrayList<CountingInventory>();
        List<IInventory> inventories = new ArrayList<IInventory>();
        for (int i = 0; i < 1000; i++) {
            CountingInventory chest = new CountingInventory(54);
            chests.add(chest);
            inventories.add(chest);
        }
        assertEquals(1_000_000L, StorageLogic.insertBulk(inventories, TestItems.stack(base, 1), 1_000_000L, false));
        for (CountingInventory chest : chests) {
            chest.slotReads = 0L;
        }

        ExecutionResult execution = CraftExecutor.execute(plan, inventories);
        assertTrue(execution.isSuccess(), execution.getReason());
        long reads = 0L;
        for (CountingInventory chest : chests) {
            reads += chest.slotReads;
        }
        long totalSlots = 1000L * 54L;
        assertTrue(
            reads <= 10L * totalSlots,
            "executor read " + reads + " slots for " + totalSlots + " slots (not linear)");

        Map<ItemKey, Long> after = StorageLogic.list(inventories);
        assertEquals(
            Long.valueOf(1_000_000L),
            after.get(ItemKey.of(TestItems.stack(result, 1))),
            "resulting item count");
        assertEquals(0L, CraftTestUtil.count(after, TestItems.stack(base, 1)));
        assertEquals(1, after.size());
    }

    private static final class CountingInventory implements IInventory {

        private final ItemStack[] slots;
        private long slotReads;

        CountingInventory(int size) {
            this.slots = new ItemStack[size];
        }

        @Override
        public int getSizeInventory() {
            return slots.length;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            slotReads++;
            return slots[slot];
        }

        @Override
        public ItemStack decrStackSize(int index, int count) {
            ItemStack stack = slots[index];
            if (stack == null) {
                return null;
            }
            ItemStack result;
            if (stack.stackSize <= count) {
                result = stack;
                slots[index] = null;
            } else {
                result = stack.splitStack(count);
            }
            return result;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int index) {
            ItemStack stack = slots[index];
            slots[index] = null;
            return stack;
        }

        @Override
        public void setInventorySlotContents(int index, ItemStack stack) {
            slots[index] = stack;
        }

        @Override
        public String getInventoryName() {
            return "counting";
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }

        @Override
        public int getInventoryStackLimit() {
            return 64;
        }

        @Override
        public void markDirty() {}

        @Override
        public boolean isUseableByPlayer(EntityPlayer player) {
            return true;
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int index, ItemStack stack) {
            return true;
        }
    }
}
