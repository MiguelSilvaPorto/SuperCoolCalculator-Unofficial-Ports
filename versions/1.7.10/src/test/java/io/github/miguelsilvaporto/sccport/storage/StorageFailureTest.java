package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.FakeSpecialInventories.MergeElsewhereInventory;
import io.github.miguelsilvaporto.sccport.storage.FakeSpecialInventories.NoOpSlotInventory;
import io.github.miguelsilvaporto.sccport.storage.FakeSpecialInventories.RepeatedThrowInventory;
import io.github.miguelsilvaporto.sccport.storage.FakeSpecialInventories.ThrowAfterWriteInventory;
import io.github.miguelsilvaporto.sccport.storage.FakeSpecialInventories.ThrowingInventory;
import io.github.miguelsilvaporto.sccport.storage.FakeSpecialInventories.ThrowingReadInventory;

class StorageFailureTest {

    @Test
    void writeThatReallyArrivesNowhereIsNotCountedAsAccepted() {
        Item item = new Item().setMaxStackSize(64);
        NoOpSlotInventory inventory = new NoOpSlotInventory(2, 64, 1);
        inventory.put(0, stack(item, 60));
        List<IInventory> inventories = Collections.<IInventory>singletonList(inventory);

        ItemStack remainder = StorageLogic.insert(inventories, stack(item, 10), false);
        assertNotNull(remainder);
        assertEquals(6, remainder.stackSize);
        assertEquals(64, inventory.getStackInSlot(0).stackSize);
        assertNull(inventory.getStackInSlot(1));
    }

    @Test
    void writeThatMergesElsewhereCountsWhatReallyArrived() {
        Item item = new Item().setMaxStackSize(64);
        MergeElsewhereInventory inventory = new MergeElsewhereInventory(2, 10, 1);
        inventory.put(0, stack(item, 10));
        List<IInventory> inventories = Collections.<IInventory>singletonList(inventory);

        ItemStack remainder = StorageLogic.insert(inventories, stack(item, 5), false);
        assertNull(remainder);
        assertEquals(15, inventory.getStackInSlot(0).stackSize);
        assertNull(inventory.getStackInSlot(1));
        assertEquals(
            Long.valueOf(15L),
            StorageLogic.list(inventories)
                .get(ItemKey.of(stack(item, 1))));
    }

    @Test
    void exceptionAfterPartialWriteIsReconciledAndStorageLeftOutForOperation() {
        Item item = new Item().setMaxStackSize(64);
        ThrowAfterWriteInventory bad = new ThrowAfterWriteInventory(1, 4);
        FakeInventory good = new FakeInventory(1, 10);
        List<IInventory> inventories = Arrays.<IInventory>asList(bad, good);

        ItemStack remainder = StorageLogic.insert(inventories, stack(item, 10), false);
        assertNull(remainder);
        assertNotNull(bad.getStackInSlot(0));
        assertEquals(4, bad.getStackInSlot(0).stackSize);
        assertEquals(6, good.getStackInSlot(0).stackSize);
        assertEquals(1, StorageFailures.logCount(ThrowAfterWriteInventory.class.getName()));
    }

    @Test
    void extractionReconcilesWriteThatThrowsAfterRemoving() {
        Item item = new Item().setMaxStackSize(64);
        ThrowAfterWriteInventory bad = new ThrowAfterWriteInventory(1, 64);
        bad.put(0, stack(item, 10));
        List<IInventory> inventories = Collections.<IInventory>singletonList(bad);

        ItemStack extracted = StorageLogic.extract(inventories, stack(item, 1), 5, false);
        assertNotNull(extracted);
        assertEquals(5, extracted.stackSize);
        assertNotNull(bad.getStackInSlot(0));
        assertEquals(5, bad.getStackInSlot(0).stackSize);
        assertEquals(1, StorageFailures.logCount(ThrowAfterWriteInventory.class.getName()));
    }

    @Test
    void extractionThatThrowsBeforeRemovingKeepsItems() {
        Item item = new Item().setMaxStackSize(64);
        ThrowingInventory bad = new ThrowingInventory(1, 64);
        bad.put(0, stack(item, 10));
        List<IInventory> inventories = Collections.<IInventory>singletonList(bad);

        assertNull(StorageLogic.extract(inventories, stack(item, 1), 5, false));
        assertNotNull(bad.getStackInSlot(0));
        assertEquals(10, bad.getStackInSlot(0).stackSize);
    }

    @Test
    void exceptionBeforeWriteLeavesRemainderForNextStorage() {
        Item item = new Item().setMaxStackSize(64);
        ThrowingInventory bad = new ThrowingInventory(1, 64);
        FakeInventory good = new FakeInventory(1, 64);
        List<IInventory> inventories = Arrays.<IInventory>asList(bad, good);

        ItemStack remainder = StorageLogic.insert(inventories, stack(item, 5), false);
        assertNull(remainder);
        assertNull(bad.getStackInSlot(0));
        assertEquals(5, good.getStackInSlot(0).stackSize);
        assertEquals(1, StorageFailures.logCount(ThrowingInventory.class.getName()));
    }

    @Test
    void throwingReadIsLeftOutWithoutCrashingListSummaryAndInsert() {
        Item item = new Item().setMaxStackSize(64);
        ThrowingReadInventory bad = new ThrowingReadInventory(1, 64);
        FakeInventory good = new FakeInventory(1, 64);
        good.put(0, stack(item, 7));
        List<IInventory> inventories = Arrays.<IInventory>asList(bad, good);

        Map<ItemKey, Long> totals = StorageLogic.list(inventories);
        assertEquals(1, totals.size());
        assertEquals(Long.valueOf(7L), totals.get(ItemKey.of(stack(item, 1))));
        StorageSummary summary = StorageLogic.summarize(inventories);
        assertEquals(1, summary.getInventoryCount());
        assertEquals(1L, summary.getSlotsUsed());
        assertEquals(1L, summary.getSlotsTotal());
        assertEquals(7L, summary.getItemCount());

        assertNull(StorageLogic.insert(inventories, stack(item, 3), false));
        assertEquals(10, good.getStackInSlot(0).stackSize);
        assertEquals(1, StorageFailures.logCount(ThrowingReadInventory.class.getName()));
    }

    @Test
    void logsOncePerStorageTypeInsteadOfOncePerOperation() {
        Item item = new Item().setMaxStackSize(64);
        RepeatedThrowInventory bad = new RepeatedThrowInventory(1, 64);
        FakeInventory good = new FakeInventory(1, 64);
        List<IInventory> inventories = Arrays.<IInventory>asList(bad, good);

        for (int operation = 0; operation < 5; operation++) {
            assertNull(StorageLogic.insert(inventories, stack(item, 2), false));
        }
        assertEquals(10, good.getStackInSlot(0).stackSize);
        assertNull(bad.getStackInSlot(0));
        assertEquals(1, StorageFailures.logCount(RepeatedThrowInventory.class.getName()));
    }

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count);
    }
}
