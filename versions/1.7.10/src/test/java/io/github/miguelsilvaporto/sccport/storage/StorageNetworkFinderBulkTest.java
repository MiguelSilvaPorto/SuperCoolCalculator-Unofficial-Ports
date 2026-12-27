package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.tileentity.TileEntityFurnace;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeAliasTile;
import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeDeepBarrel;
import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeDrawerTile;
import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeIMEAwareMeta;
import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeMachineTile;
import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeSharedTile;
import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeSidedDrawerTile;

class StorageNetworkFinderBulkTest {

    @Test
    void acceptsKnownSidedStoragesButKeepsMachinesOut() {
        FakeSidedDrawerTile drawers = new FakeSidedDrawerTile(2, 1000);
        FakeDeepBarrel barrel = new FakeDeepBarrel(64);
        FakeMachineTile machine = new FakeMachineTile(new FakeIMEAwareMeta());

        assertTrue(StorageNetworkFinder.isStorageInventory(drawers));
        assertTrue(StorageNetworkFinder.isStorageInventory(barrel));
        assertFalse(StorageNetworkFinder.isStorageInventory(machine));
        assertFalse(StorageNetworkFinder.isStorageInventory(new TileEntityFurnace()));
        assertFalse(StorageNetworkFinder.isStorageInventory(null));
        assertTrue(StorageNetworkFinder.isStorageInventory(new TileEntityChest()));
    }

    @Test
    void floodGoesThroughDrawersAndBarrelsLikeChests() {
        Item item = new Item().setMaxStackSize(64);
        FakeDrawerTile drawerTile = new FakeDrawerTile(2, 1000);
        drawerTile.drawer(0)
            .put(stack(item, 1, 0), 10);
        FakeDeepBarrel barrel = new FakeDeepBarrel(64);
        barrel.setStoredItemType(stack(item, 1, 0), 20);
        TileEntityChest chest = new TileEntityChest();
        chest.setInventorySlotContents(0, stack(item, 30, 0));
        FakeStorageWorld world = new FakeStorageWorld().hub(0, 0, 0)
            .tile(1, 0, 0, drawerTile)
            .tile(2, 0, 0, barrel)
            .chest(3, 0, 0, 0, chest);

        List<IInventory> found = StorageNetworkFinder.find(world, 0, 0, 0);

        assertEquals(3, found.size());
        assertEquals(
            Long.valueOf(60L),
            StorageLogic.list(found)
                .get(ItemKey.of(stack(item, 1, 0))));
        assertEquals(
            10L + 20L + 30L,
            StorageLogic.summarize(found)
                .getItemCount());
    }

    @Test
    void sharedEnderStyleChestsCountOnceEmptyAndFullWhenBothReached() {
        Item item = new Item().setMaxStackSize(64);
        FakeInventory shared = new FakeInventory(3);
        FakeSharedTile first = new FakeSharedTile(shared);
        FakeSharedTile second = new FakeSharedTile(shared);
        FakeStorageWorld world = new FakeStorageWorld().hub(0, 0, 0)
            .tile(1, 0, 0, first)
            .tile(0, 1, 0, second);

        List<IInventory> empty = StorageNetworkFinder.find(world, 0, 0, 0);
        assertEquals(1, empty.size());
        assertSame(shared, empty.get(0));
        assertTrue(
            StorageLogic.list(empty)
                .isEmpty());
        assertEquals(
            1,
            StorageLogic.summarize(empty)
                .getInventoryCount());

        shared.put(0, stack(item, 10, 0));
        List<IInventory> full = StorageNetworkFinder.find(world, 0, 0, 0);
        assertEquals(1, full.size());
        assertSame(shared, full.get(0));
        assertEquals(
            Long.valueOf(10L),
            StorageLogic.list(full)
                .get(ItemKey.of(stack(item, 1, 0))));
        assertEquals(
            10L,
            StorageLogic.summarize(full)
                .getItemCount());
    }

    @Test
    void twoInventoriesReturningSameItemStackAreCountedOnce() {
        Item item = new Item().setMaxStackSize(64);
        FakeInventory shared = new FakeInventory(1);
        shared.put(0, stack(item, 12, 0));
        FakeAliasTile first = new FakeAliasTile(shared);
        FakeAliasTile second = new FakeAliasTile(shared);
        FakeStorageWorld world = new FakeStorageWorld().hub(0, 0, 0)
            .tile(1, 0, 0, first)
            .tile(0, 1, 0, second);

        List<IInventory> found = StorageNetworkFinder.find(world, 0, 0, 0);

        assertEquals(1, found.size());
        assertEquals(
            Long.valueOf(12L),
            StorageLogic.list(found)
                .get(ItemKey.of(stack(item, 1, 0))));
    }

    @Test
    void creativeStoragesAreLeftOutButStillPartOfTheFlood() {
        Item item = new Item().setMaxStackSize(64);
        FakeDrawerTile creativeDrawer = new FakeDrawerTile(1, 1000);
        creativeDrawer.drawer(0)
            .put(stack(item, 1, 0), 10);
        creativeDrawer.drawer(0)
            .setUnlimited(true);
        TileEntityChest chest = new TileEntityChest();
        chest.setInventorySlotContents(0, stack(item, 7, 0));
        FakeStorageWorld drawerWorld = new FakeStorageWorld().hub(0, 0, 0)
            .tile(1, 0, 0, creativeDrawer)
            .chest(2, 0, 0, 0, chest);

        List<IInventory> drawerFound = StorageNetworkFinder.find(drawerWorld, 0, 0, 0);
        assertEquals(1, drawerFound.size());
        assertSame(chest, drawerFound.get(0));
        assertEquals(
            Long.valueOf(7L),
            StorageLogic.list(drawerFound)
                .get(ItemKey.of(stack(item, 1, 0))));

        FakeDeepBarrel creativeBarrel = new FakeDeepBarrel(64).creative(true);
        creativeBarrel.setStoredItemType(stack(item, 1, 0), 10);
        FakeStorageWorld barrelWorld = new FakeStorageWorld().hub(0, 0, 0)
            .tile(1, 0, 0, creativeBarrel);
        assertTrue(
            StorageNetworkFinder.find(barrelWorld, 0, 0, 0)
                .isEmpty());
    }

    @Test
    void networkLimitOf4096StillAppliesThroughDrawers() {
        Item item = new Item().setMaxStackSize(64);
        FakeStorageWorld world = new FakeStorageWorld();
        for (int x = 0; x <= 5000; x++) {
            if (x % 2 == 0) {
                world.hub(x, 0, 0);
            } else {
                FakeDrawerTile drawers = new FakeDrawerTile(1, 1000);
                drawers.drawer(0)
                    .put(stack(item, 1, 0), 1);
                world.tile(x, 0, 0, drawers);
            }
        }

        List<IInventory> found = StorageNetworkFinder.find(world, 0, 0, 0);

        assertEquals(2048, found.size());
        assertEquals(
            Long.valueOf(2048L),
            StorageLogic.list(found)
                .get(ItemKey.of(stack(item, 1, 0))));
    }

    @Test
    void mixedListSummaryCountsOnlyExistingItems() {
        Item item = new Item().setMaxStackSize(64);
        FakeDrawerTile drawer = new FakeDrawerTile(2, 1000);
        drawer.drawer(0)
            .put(stack(item, 1, 0), 5);
        FakeDeepBarrel barrel = new FakeDeepBarrel(64);
        barrel.setStoredItemType(stack(item, 1, 0), 6);
        List<IInventory> found = Arrays.<IInventory>asList(
            DrawerBulkStorage
                .create(drawer, java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Object, Boolean>())),
            DeepStorageCompat.wrap(barrel));

        Map<ItemKey, Long> totals = StorageLogic.list(found);
        assertEquals(Long.valueOf(11L), totals.get(ItemKey.of(stack(item, 1, 0))));
        StorageSummary summary = StorageLogic.summarize(found);
        assertEquals(2, summary.getInventoryCount());
        assertEquals(3L, summary.getSlotsTotal());
        assertEquals(2L, summary.getSlotsUsed());
        assertEquals(11L, summary.getItemCount());
    }

    private static ItemStack stack(Item item, int count, int damage) {
        return new ItemStack(item, count, damage);
    }
}
