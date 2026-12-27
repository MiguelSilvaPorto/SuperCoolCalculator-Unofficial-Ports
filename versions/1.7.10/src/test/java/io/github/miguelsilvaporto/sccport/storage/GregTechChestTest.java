package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import gregtech.common.tileentities.storage.MTEDebugChest;
import gregtech.common.tileentities.storage.MTEQuantumChest;
import gregtech.common.tileentities.storage.MTESuperChest;
import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeIMEAwareMeta;
import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeMachineTile;

class GregTechChestTest {

    @Test
    void recognizesSuperAndQuantumChestsButNotDebugOrOtherMachines() {
        assertTrue(StorageNetworkFinder.isStorageInventory(new FakeMachineTile(new MTEQuantumChest())));
        assertTrue(StorageNetworkFinder.isStorageInventory(new FakeMachineTile(new MTESuperChest())));
        assertFalse(StorageNetworkFinder.isStorageInventory(new FakeMachineTile(new MTEDebugChest())));
        assertFalse(StorageNetworkFinder.isStorageInventory(new FakeMachineTile(new FakeIMEAwareMeta())));
        assertNull(GregTechCompat.wrap(new FakeMachineTile(new MTEDebugChest())));
        assertNull(GregTechCompat.wrap(new FakeMachineTile(new FakeIMEAwareMeta())));
    }

    @Test
    void readsWritesExactCountsAndSimulatesWithoutChangingTheChest() {
        Item item = new Item().setMaxStackSize(64);
        MTEQuantumChest meta = new MTEQuantumChest();
        meta.capacity = 100_000;
        FakeMachineTile tile = new FakeMachineTile(meta);
        IInventory storage = GregTechCompat.wrap(tile);
        assertNotNull(storage);
        List<IInventory> inventories = Collections.<IInventory>singletonList(storage);

        assertNull(StorageLogic.insert(inventories, stack(item, 100, 0), false));
        assertEquals(100, meta.itemCount);
        assertNotNull(meta.template);
        assertEquals(
            Long.valueOf(100L),
            StorageLogic.list(inventories)
                .get(ItemKey.of(stack(item, 1, 0))));
        assertTrue(meta.dirtyCalls > 0);

        int dirtyBefore = meta.dirtyCalls;
        ItemStack simulated = StorageLogic.extract(inventories, stack(item, 1, 0), 50, true);
        assertNotNull(simulated);
        assertEquals(50, simulated.stackSize);
        assertEquals(100, meta.itemCount);
        assertEquals(dirtyBefore, meta.dirtyCalls);

        assertEquals(70L, StorageLogic.extractBulk(inventories, stack(item, 1, 0), 70, false));
        assertEquals(30, meta.itemCount);
        assertEquals(
            Long.valueOf(30L),
            StorageLogic.list(inventories)
                .get(ItemKey.of(stack(item, 1, 0))));

        // The extra slot is part of the chest's true count.
        meta.template = stack(item, 1, 0);
        meta.itemCount = 100;
        meta.extra = stack(item, 20, 0);
        assertEquals(
            Long.valueOf(120L),
            StorageLogic.list(inventories)
                .get(ItemKey.of(stack(item, 1, 0))));
        assertEquals(50L, StorageLogic.extractBulk(inventories, stack(item, 1, 0), 50, false));
        assertEquals(70, meta.itemCount);
        assertNull(meta.extra);
        assertEquals(
            Long.valueOf(70L),
            StorageLogic.list(inventories)
                .get(ItemKey.of(stack(item, 1, 0))));

        Item other = new Item().setMaxStackSize(64);
        meta.template = stack(item, 1, 0);
        meta.itemCount = 20;
        meta.extra = stack(other, 5, 0);
        assertEquals(20L, StorageLogic.extractBulk(inventories, stack(item, 1, 0), 20, false));
        assertNull(meta.template);
        assertNotNull(meta.extra, "a different item in the extra slot must not be deleted");
        assertEquals(
            Long.valueOf(5L),
            StorageLogic.list(inventories)
                .get(ItemKey.of(stack(other, 1, 0))));

        FakeInventory chest = new FakeInventory(1, 10);
        MTEQuantumChest voidMeta = new MTEQuantumChest();
        voidMeta.capacity = 64;
        voidMeta.voidOverflow = true;
        voidMeta.itemCount = 60;
        voidMeta.template = stack(item, 1, 0);
        IInventory voidStorage = GregTechCompat.wrap(new FakeMachineTile(voidMeta));
        List<IInventory> mixed = Arrays.<IInventory>asList(voidStorage, chest);
        ItemStack remainder = StorageLogic.insert(mixed, stack(item, 20, 0), false);
        assertNotNull(remainder);
        assertEquals(6, remainder.stackSize);
        assertEquals(10, chest.getStackInSlot(0).stackSize);
        assertEquals(64, voidMeta.itemCount);
    }

    @Test
    void lockedChestOnlyAcceptsItsLockedItem() {
        Item itemA = new Item().setMaxStackSize(64);
        Item itemB = new Item().setMaxStackSize(64);
        MTEQuantumChest meta = new MTEQuantumChest();
        meta.capacity = 1000;
        meta.locked = true;
        meta.lockedItem = stack(itemA, 1, 0);
        IInventory storage = GregTechCompat.wrap(new FakeMachineTile(meta));
        List<IInventory> inventories = Collections.<IInventory>singletonList(storage);

        ItemStack rejected = StorageLogic.insert(inventories, stack(itemB, 3, 0), false);
        assertNotNull(rejected);
        assertEquals(3, rejected.stackSize);
        assertNull(StorageLogic.insert(inventories, stack(itemA, 3, 0), false));
        assertEquals(3, meta.itemCount);
        assertEquals(
            Long.valueOf(3L),
            StorageLogic.list(inventories)
                .get(ItemKey.of(stack(itemA, 1, 0))));
    }

    private static ItemStack stack(Item item, int count, int damage) {
        return new ItemStack(item, count, damage);
    }
}
