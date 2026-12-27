package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.FakeSpecialInventories.FakeInfinityChest;

class InfinityChestTest {

    @Test
    void fillsAll243RealSlotsAndNeverUsesVirtualSlot243() {
        FakeInfinityChest chest = new FakeInfinityChest();
        List<IInventory> inventories = Collections.<IInventory>singletonList(chest);
        for (int i = 0; i < 243; i++) {
            Item item = new Item().setMaxStackSize(64);
            assertNull(StorageLogic.insert(inventories, stack(item, 1, 0), false));
        }
        StorageSummary summary = StorageLogic.summarize(inventories);
        assertEquals(243L, summary.getSlotsUsed());
        assertEquals(243L, summary.getItemCount());
        assertEquals(
            243,
            StorageLogic.list(inventories)
                .size());

        // All real slots hold a different item. A new item has nowhere to go and stays whole.
        Item extra = new Item().setMaxStackSize(64);
        ItemStack remainder = StorageLogic.insert(inventories, stack(extra, 5, 0), false);
        assertNotNull(remainder);
        assertEquals(5, remainder.stackSize);
        assertEquals(
            243L,
            StorageLogic.summarize(inventories)
                .getItemCount());
        assertNull(chest.getStackInSlot(243));
    }

    @Test
    void mergesIntoExistingSlotBeyondNormalStackSize() {
        FakeInfinityChest chest = new FakeInfinityChest();
        List<IInventory> inventories = Collections.<IInventory>singletonList(chest);
        Item item = new Item().setMaxStackSize(64);
        for (int i = 0; i < 243; i++) {
            Item other = i == 7 ? item : new Item().setMaxStackSize(64);
            assertNull(StorageLogic.insert(inventories, stack(other, 1, 0), false));
        }
        assertNull(StorageLogic.insert(inventories, stack(item, 64, 0), false));
        assertEquals(65, chest.getStackInSlot(7).stackSize);
        Map<ItemKey, Long> totals = StorageLogic.list(inventories);
        assertEquals(Long.valueOf(65L), totals.get(ItemKey.of(stack(item, 1, 0))));
        assertEquals(
            307L,
            StorageLogic.summarize(inventories)
                .getItemCount());
    }

    @Test
    void integerMaxSlotOverflowGoesToNextSlotWithoutNegativeNumbers() {
        FakeInfinityChest chest = new FakeInfinityChest();
        List<IInventory> inventories = Collections.<IInventory>singletonList(chest);
        Item item = new Item().setMaxStackSize(64);
        chest.setInventorySlotContents(0, stack(item, Integer.MAX_VALUE - 10));

        assertNull(StorageLogic.insert(inventories, stack(item, 64, 0), false));
        assertEquals(Integer.MAX_VALUE, chest.getStackInSlot(0).stackSize);
        assertEquals(54, chest.getStackInSlot(1).stackSize);
        long expected = (long) Integer.MAX_VALUE - 10L + 64L;
        assertEquals(
            Long.valueOf(expected),
            StorageLogic.list(inventories)
                .get(ItemKey.of(stack(item, 1, 0))));
        assertEquals(
            expected,
            StorageLogic.summarize(inventories)
                .getItemCount());
        for (int slot = 0; slot < 243; slot++) {
            ItemStack stored = chest.getStackInSlot(slot);
            if (stored != null) {
                assertTrue(stored.stackSize > 0, "slot " + slot + " overflowed to a negative count");
            }
        }
    }

    @Test
    void insertBulkFillsSlotsUpToIntegerMax() {
        FakeInfinityChest chest = new FakeInfinityChest();
        List<IInventory> inventories = Collections.<IInventory>singletonList(chest);
        Item item = new Item().setMaxStackSize(64);
        long amount = (long) Integer.MAX_VALUE + 10L;
        assertEquals(amount, StorageLogic.insertBulk(inventories, stack(item, 1, 0), amount, false));
        assertEquals(Integer.MAX_VALUE, chest.getStackInSlot(0).stackSize);
        assertEquals(10, chest.getStackInSlot(1).stackSize);
        assertEquals(
            Long.valueOf(amount),
            StorageLogic.list(inventories)
                .get(ItemKey.of(stack(item, 1, 0))));
    }

    @Test
    void fullChestOfIntegerMaxSlotsKeepsCountsAndReturnsWhatDoesNotFit() {
        FakeInfinityChest chest = new FakeInfinityChest();
        List<IInventory> inventories = Collections.<IInventory>singletonList(chest);
        Item item = new Item().setMaxStackSize(64);
        for (int slot = 0; slot < 243; slot++) {
            chest.setInventorySlotContents(slot, stack(item, Integer.MAX_VALUE));
        }
        long full = 243L * (long) Integer.MAX_VALUE;
        assertEquals(
            Long.valueOf(full),
            StorageLogic.list(inventories)
                .get(ItemKey.of(stack(item, 1, 0))));
        assertEquals(
            full,
            StorageLogic.summarize(inventories)
                .getItemCount());

        ItemStack remainder = StorageLogic.insert(inventories, stack(item, 64, 0), false);
        assertNotNull(remainder);
        assertEquals(64, remainder.stackSize);
        assertEquals(
            Long.valueOf(full),
            StorageLogic.list(inventories)
                .get(ItemKey.of(stack(item, 1, 0))));

        ItemStack extracted = StorageLogic.extract(inventories, stack(item, 1, 0), 64, false);
        assertNotNull(extracted);
        assertEquals(64, extracted.stackSize);
        assertEquals(
            Long.valueOf(full - 64L),
            StorageLogic.list(inventories)
                .get(ItemKey.of(stack(item, 1, 0))));
        assertEquals(Integer.MAX_VALUE - 64, chest.getStackInSlot(0).stackSize);
        for (int slot = 0; slot < 243; slot++) {
            assertTrue(chest.getStackInSlot(slot).stackSize > 0, "slot " + slot + " became non-positive");
        }
    }

    private static ItemStack stack(Item item, int count, int damage) {
        return new ItemStack(item, count, damage);
    }

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count);
    }
}
