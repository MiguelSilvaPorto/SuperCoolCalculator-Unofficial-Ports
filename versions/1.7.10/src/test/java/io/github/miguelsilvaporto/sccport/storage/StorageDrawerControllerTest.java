package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeControllerTile;
import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeDrawer;
import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeDrawerTile;

class StorageDrawerControllerTest {

    @Test
    void controllerOf200DrawersIsMeasuredAndDoesNotScanAllDrawersPerOperation() {
        Item item = new Item().setMaxStackSize(64);
        FakeControllerTile controller = new FakeControllerTile(200, 1000);
        controller.drawer(0)
            .put(stack(item, 1, 0), 100);
        controller.drawer(150)
            .put(stack(item, 1, 0), 100);
        FakeStorageWorld world = new FakeStorageWorld().hub(0, 0, 0)
            .tile(1, 0, 0, controller);

        long start = System.nanoTime();
        List<IInventory> found = StorageNetworkFinder.find(world, 0, 0, 0);
        long afterFind = System.nanoTime();
        assertEquals(1, found.size());
        assertEquals(200, controller.getDrawerCalls, "finding one controller should read its drawers once");

        Map<ItemKey, Long> totals = StorageLogic.list(found);
        long afterList = System.nanoTime();
        assertEquals(Long.valueOf(200L), totals.get(ItemKey.of(stack(item, 1, 0))));
        assertEquals(200, controller.getDrawerCalls, "listing must not reread all drawers per slot");

        ItemStack remainder = StorageLogic.insert(found, stack(item, 100, 0), false);
        long afterInsert = System.nanoTime();
        assertNull(remainder);
        assertEquals(1, controller.enumerateInsertCalls);
        assertEquals(200, controller.getDrawerCalls);

        long extracted = StorageLogic.extractBulk(found, stack(item, 1, 0), 120, false);
        long afterExtract = System.nanoTime();
        assertEquals(120L, extracted);
        assertEquals(1, controller.enumerateExtractCalls);
        assertEquals(200, controller.getDrawerCalls);
        assertEquals(
            Long.valueOf(180L),
            StorageLogic.list(found)
                .get(ItemKey.of(stack(item, 1, 0))));

        long findNanos = afterFind - start;
        long listNanos = afterList - afterFind;
        long insertNanos = afterInsert - afterList;
        long extractNanos = afterExtract - afterInsert;
        System.out.println(
            "200 drawers: find=" + findNanos
                + "ns list="
                + listNanos
                + "ns insert="
                + insertNanos
                + "ns extract="
                + extractNanos
                + "ns getDrawerCalls="
                + controller.getDrawerCalls
                + " enumerateInsert="
                + controller.enumerateInsertCalls
                + " enumerateExtract="
                + controller.enumerateExtractCalls);
        assertTrue(findNanos + listNanos + insertNanos + extractNanos < 2_000_000_000L);
    }

    @Test
    void drawerReachedDirectlyAndThroughControllerCountsOnce() {
        Item itemA = new Item().setMaxStackSize(64);
        Item itemB = new Item().setMaxStackSize(64);
        Item itemC = new Item().setMaxStackSize(64);
        FakeDrawer a = new FakeDrawer(1000).put(stack(itemA, 1, 0), 10);
        FakeDrawer b = new FakeDrawer(1000).put(stack(itemB, 1, 0), 20);
        FakeDrawer c = new FakeDrawer(1000).put(stack(itemA, 1, 0), 30);
        FakeDrawerTile direct = new FakeDrawerTile(new FakeDrawer[] { a, b });
        FakeControllerTile controller = new FakeControllerTile(new FakeDrawer[] { a, b, c });
        FakeStorageWorld world = new FakeStorageWorld().hub(0, 0, 0)
            .tile(1, 0, 0, direct)
            .tile(0, 1, 0, controller);

        List<IInventory> found = StorageNetworkFinder.find(world, 0, 0, 0);
        Map<ItemKey, Long> totals = StorageLogic.list(found);
        assertEquals(Long.valueOf(40L), totals.get(ItemKey.of(stack(itemA, 1, 0))));
        assertEquals(Long.valueOf(20L), totals.get(ItemKey.of(stack(itemB, 1, 0))));
        StorageSummary summary = StorageLogic.summarize(found);
        assertEquals(3L, summary.getSlotsTotal());
        assertEquals(60L, summary.getItemCount());

        assertNull(StorageLogic.insert(found, stack(itemA, 5, 0), false));
        assertEquals(15, a.getStoredItemCount(), "direct drawer must be filled once");
        assertEquals(30, c.getStoredItemCount());

        // Controller first: the direct drawer is already covered and must add no second wrapper.
        FakeDrawer d = new FakeDrawer(1000).put(stack(itemA, 1, 0), 10);
        FakeDrawer e = new FakeDrawer(1000).put(stack(itemB, 1, 0), 20);
        FakeDrawer f = new FakeDrawer(1000).put(stack(itemC, 1, 0), 30);
        FakeDrawerTile direct2 = new FakeDrawerTile(new FakeDrawer[] { d, e });
        FakeControllerTile controller2 = new FakeControllerTile(new FakeDrawer[] { d, e, f });
        FakeStorageWorld world2 = new FakeStorageWorld().hub(0, 0, 0)
            .tile(1, 0, 0, controller2)
            .tile(0, 1, 0, direct2);

        List<IInventory> found2 = StorageNetworkFinder.find(world2, 0, 0, 0);
        assertEquals(1, found2.size());
        assertEquals(
            3L,
            StorageLogic.summarize(found2)
                .getSlotsTotal());
        assertEquals(
            Long.valueOf(30L),
            StorageLogic.list(found2)
                .get(ItemKey.of(stack(itemC, 1, 0))));
        assertEquals(10, d.getStoredItemCount());
        assertEquals(20, e.getStoredItemCount());
    }

    @Test
    void twoControllersCoveringTheSameDrawersCountEachDrawerOnce() {
        Item itemA = new Item().setMaxStackSize(64);
        Item itemB = new Item().setMaxStackSize(64);
        FakeDrawer a = new FakeDrawer(1000).put(stack(itemA, 1, 0), 10);
        FakeDrawer b = new FakeDrawer(1000).put(stack(itemB, 1, 0), 20);
        FakeDrawer c = new FakeDrawer(1000).put(stack(itemA, 1, 0), 30);
        FakeControllerTile first = new FakeControllerTile(new FakeDrawer[] { a, b });
        FakeControllerTile second = new FakeControllerTile(new FakeDrawer[] { b, c });
        FakeStorageWorld world = new FakeStorageWorld().hub(0, 0, 0)
            .tile(1, 0, 0, first)
            .tile(0, 1, 0, second);

        List<IInventory> found = StorageNetworkFinder.find(world, 0, 0, 0);
        Map<ItemKey, Long> totals = StorageLogic.list(found);
        assertEquals(Long.valueOf(40L), totals.get(ItemKey.of(stack(itemA, 1, 0))));
        assertEquals(Long.valueOf(20L), totals.get(ItemKey.of(stack(itemB, 1, 0))));
        StorageSummary summary = StorageLogic.summarize(found);
        assertEquals(3L, summary.getSlotsTotal());
        assertEquals(60L, summary.getItemCount());

        assertNull(StorageLogic.insert(found, stack(itemA, 5, 0), false));
    }

    private static ItemStack stack(Item item, int count, int damage) {
        return new ItemStack(item, count, damage);
    }
}
