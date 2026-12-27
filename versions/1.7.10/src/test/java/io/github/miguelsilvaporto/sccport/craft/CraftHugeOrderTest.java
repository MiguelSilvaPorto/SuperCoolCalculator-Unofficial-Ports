package io.github.miguelsilvaporto.sccport.craft;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.crafter.CrafterJob;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;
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

    @Test
    void millionItemOrderWithToolsRunsInPortionsAndRollsBackOnInterruptedOutput() {
        Item base = TestItems.item();
        Item toolMaterial = TestItems.item();
        Item result = TestItems.item();
        TestItems.NbtToolItem tool = new TestItems.NbtToolItem(100);
        ItemStack freshTool = TestItems.wornNbtTool(tool, 0, 0);
        TestRecipeSource source = new TestRecipeSource();
        CraftRecipe toolRecipe = CraftRecipe.of(freshTool, Ingredient.of(TestItems.stack(toolMaterial, 1)));
        CraftRecipe resultRecipe = CraftRecipe
            .of(TestItems.stack(result, 1), Ingredient.of(TestItems.stack(base, 1)), Ingredient.of(freshTool));
        source.add(toolRecipe)
            .add(resultRecipe);

        CraftPlan plan = CraftPlanner.plan(
            TestItems.stack(result, 1),
            1_000_000L,
            CraftTestUtil.stock(TestItems.stack(base, 1_000_000), TestItems.stack(toolMaterial, 10_000)),
            source);
        assertTrue(plan.isPossible(), String.valueOf(plan.getProblem()));
        assertEquals(
            2,
            plan.getSteps()
                .size());
        assertEquals(
            10_000L,
            plan.getTools()
                .get(0)
                .getToolsCrafted());

        MapItemStore store = new MapItemStore();
        store.put(TestItems.stack(base, 1_000_000), 1_000_000L);
        store.put(TestItems.stack(toolMaterial, 10_000), 10_000L);
        assertTrue(
            CraftExecutor.execute(plan, store, FluidStore.empty())
                .isSuccess());
        assertEquals(1_000_000L, store.count(ItemKey.of(TestItems.stack(result, 1))));
        assertEquals(0L, store.count(ItemKey.of(TestItems.stack(base, 1))));
        assertEquals(0L, store.count(ItemKey.of(TestItems.stack(toolMaterial, 1))));

        MapItemStore refusing = new MapItemStore();
        refusing.refused = ItemKey.of(TestItems.stack(result, 1));
        refusing.put(TestItems.stack(base, 1_000_000), 1_000_000L);
        refusing.put(TestItems.stack(toolMaterial, 10_000), 10_000L);
        ExecutionResult failed = CraftExecutor.execute(plan, refusing, FluidStore.empty());
        assertFalse(failed.isSuccess());
        assertEquals(1_000_000L, refusing.count(ItemKey.of(TestItems.stack(base, 1))));
        assertEquals(10_000L, refusing.count(ItemKey.of(TestItems.stack(toolMaterial, 1))));
        assertEquals(0L, refusing.count(ItemKey.of(TestItems.stack(result, 1))));

        // Progress in portions, then finish exactly once without losing any item.
        CrafterJob job = new CrafterJob(7L, "alice", plan);
        long total = job.total();
        assertEquals(1_010_000L, total);
        for (int portion = 0; portion < 50; portion++) {
            job.advance(10_000L);
        }
        assertEquals(500_000L, job.done());
        assertEquals(510_000L, job.remaining());
        for (int portion = 0; portion < 51; portion++) {
            job.advance(10_000L);
        }
        assertEquals(0L, job.remaining());
        MapItemStore finished = new MapItemStore();
        finished.put(TestItems.stack(base, 1_000_000), 1_000_000L);
        finished.put(TestItems.stack(toolMaterial, 10_000), 10_000L);
        assertTrue(
            job.execute(finished, FluidStore.empty())
                .isSuccess());
        assertEquals(1_000_000L, finished.count(ItemKey.of(TestItems.stack(result, 1))));
        assertEquals(0L, finished.count(ItemKey.of(TestItems.stack(base, 1))));
    }

    private static final class MapItemStore implements ItemStore {

        private final Map<ItemKey, Long> items = new java.util.LinkedHashMap<ItemKey, Long>();
        ItemKey refused;

        void put(ItemStack stack, long amount) {
            ItemKey key = ItemKey.of(stack);
            Long current = items.get(key);
            items.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + amount));
        }

        @Override
        public Map<ItemKey, Long> list() {
            return new java.util.LinkedHashMap<ItemKey, Long>(items);
        }

        @Override
        public long count(ItemKey key) {
            Long value = items.get(key);
            return value == null ? 0L : value.longValue();
        }

        @Override
        public ItemStack insert(ItemStack input, boolean simulate) {
            if (input == null || input.getItem() == null) {
                return input;
            }
            ItemKey key = ItemKey.of(input);
            if (refused != null && refused.equals(key)) {
                return input;
            }
            if (!simulate) {
                put(input, input.stackSize);
            }
            return null;
        }

        @Override
        public ItemStack extract(ItemKey key, int amount, boolean simulate) {
            if (amount <= 0) {
                return null;
            }
            long have = count(key);
            int taken = (int) Math.min(have, (long) amount);
            if (taken <= 0) {
                return null;
            }
            if (!simulate) {
                long left = have - taken;
                if (left <= 0L) {
                    items.remove(key);
                } else {
                    items.put(key, Long.valueOf(left));
                }
            }
            return key.toStack(taken);
        }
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
