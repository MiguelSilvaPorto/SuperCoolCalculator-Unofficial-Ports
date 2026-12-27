package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryLargeChest;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.tileentity.TileEntityFurnace;

import org.junit.jupiter.api.Test;

class StorageNetworkFinderFloodFillTest {

    private static final int NORMAL_CHEST = 0;
    private static final int TRAPPED_CHEST = 1;

    @Test
    void findsSingleChest() {
        TileEntityChest chest = new TileEntityChest();
        FakeStorageWorld world = new FakeStorageWorld().hub(0, 0, 0)
            .chest(1, 0, 0, NORMAL_CHEST, chest);

        List<IInventory> found = StorageNetworkFinder.find(world, 0, 0, 0);

        assertEquals(1, found.size());
        assertSame(chest, found.get(0));
        assertEquals(
            27,
            found.get(0)
                .getSizeInventory());
    }

    @Test
    void chestBetweenTwoHubsIsCountedOnce() {
        TileEntityChest chest = new TileEntityChest();
        chest.setInventorySlotContents(0, new ItemStack(new Item().setMaxStackSize(64), 5));
        FakeStorageWorld world = new FakeStorageWorld().hub(-1, 0, 0)
            .hub(1, 0, 0)
            .chest(0, 0, 0, NORMAL_CHEST, chest);

        List<IInventory> found = StorageNetworkFinder.find(world, -1, 0, 0);

        assertEquals(1, found.size());
        assertSame(chest, found.get(0));
        Map<ItemKey, Long> totals = StorageLogic.list(found);
        assertEquals(1, totals.size());
        assertEquals(
            Long.valueOf(5L),
            totals.values()
                .iterator()
                .next());
    }

    @Test
    void doubleChestAlongXReachedFromFirstHalf() {
        assertDoubleChest(1, 0, 0, 1, 0);
    }

    @Test
    void doubleChestAlongXReachedFromSecondHalf() {
        assertDoubleChest(1, 0, 1, 1, 0);
    }

    @Test
    void doubleChestAlongZReachedFromFirstHalf() {
        assertDoubleChest(0, 1, 0, 1, 0);
    }

    @Test
    void doubleChestAlongZReachedFromSecondHalf() {
        assertDoubleChest(0, 1, 0, 1, 1);
    }

    @Test
    void doubleChestReachedFromBothHalvesByTwoHubsIsCountedOnce() {
        FakeStorageWorld world = new FakeStorageWorld().hub(-1, 0, 0)
            .hub(2, 0, 0)
            .chest(0, 0, 0, NORMAL_CHEST, new TileEntityChest())
            .chest(1, 0, 0, NORMAL_CHEST, new TileEntityChest());

        List<IInventory> found = StorageNetworkFinder.find(world, -1, 0, 0);

        assertEquals(1, found.size());
        assertTrue(found.get(0) instanceof InventoryLargeChest);
        assertEquals(
            54,
            found.get(0)
                .getSizeInventory());
    }

    @Test
    void normalChestNextToTrappedChestIsNotDoubleChest() {
        TileEntityChest normal = new TileEntityChest();
        TileEntityChest trapped = new TileEntityChest();
        FakeStorageWorld world = new FakeStorageWorld().hub(-1, 0, 0)
            .chest(0, 0, 0, NORMAL_CHEST, normal)
            .chest(1, 0, 0, TRAPPED_CHEST, trapped);

        List<IInventory> found = StorageNetworkFinder.find(world, -1, 0, 0);

        assertEquals(2, found.size());
        assertTrue(found.contains(normal));
        assertTrue(found.contains(trapped));
        assertEquals(
            27,
            found.get(0)
                .getSizeInventory());
        assertEquals(
            27,
            found.get(1)
                .getSizeInventory());
    }

    @Test
    void followsChainThroughDoubleChestAndHubs() {
        TileEntityChest last = new TileEntityChest();
        FakeStorageWorld world = new FakeStorageWorld().hub(0, 0, 0)
            .chest(1, 0, 0, NORMAL_CHEST, new TileEntityChest())
            .chest(2, 0, 0, NORMAL_CHEST, new TileEntityChest())
            .hub(3, 0, 0)
            .chest(4, 0, 0, NORMAL_CHEST, last);

        List<IInventory> found = StorageNetworkFinder.find(world, 0, 0, 0);

        assertEquals(2, found.size());
        int largeChests = 0;
        int singleChests = 0;
        long slots = 0L;
        for (IInventory inventory : found) {
            if (inventory instanceof InventoryLargeChest) {
                largeChests++;
            } else {
                singleChests++;
                assertSame(last, inventory);
            }
            slots += inventory.getSizeInventory();
        }
        assertEquals(1, largeChests);
        assertEquals(1, singleChests);
        assertEquals(81L, slots);
    }

    @Test
    void handlesLoopsOfHubs() {
        TileEntityChest chest = new TileEntityChest();
        FakeStorageWorld world = new FakeStorageWorld().hub(0, 0, 0)
            .hub(1, 0, 0)
            .hub(1, 0, 1)
            .hub(0, 0, 1)
            .chest(2, 0, 0, NORMAL_CHEST, chest);

        List<IInventory> found = StorageNetworkFinder.find(world, 0, 0, 0);

        assertEquals(1, found.size());
        assertSame(chest, found.get(0));
    }

    @Test
    void diagonalNeighboursAreNotConnected() {
        FakeStorageWorld world = new FakeStorageWorld().hub(0, 0, 0)
            .hub(1, 1, 0)
            .chest(1, 0, 1, NORMAL_CHEST, new TileEntityChest())
            .chest(2, 1, 0, NORMAL_CHEST, new TileEntityChest());

        List<IInventory> found = StorageNetworkFinder.find(world, 0, 0, 0);

        assertTrue(found.isEmpty());
    }

    @Test
    void excludesFurnaceAndDoesNotReachWhatIsBehindIt() {
        FakeStorageWorld world = new FakeStorageWorld().hub(0, 0, 0)
            .tile(1, 0, 0, new TileEntityFurnace())
            .chest(2, 0, 0, NORMAL_CHEST, new TileEntityChest());

        List<IInventory> found = StorageNetworkFinder.find(world, 0, 0, 0);

        assertTrue(found.isEmpty());
    }

    @Test
    void doesNotReadOrCrossUnloadedPosition() {
        FakeStorageWorld world = new FakeStorageWorld().hub(0, 0, 0)
            .chest(2, 0, 0, NORMAL_CHEST, new TileEntityChest());

        List<IInventory> found = StorageNetworkFinder.find(world, 0, 0, 0);

        assertTrue(found.isEmpty());
    }

    @Test
    void unloadedStartReturnsNoInventories() {
        FakeStorageWorld world = new FakeStorageWorld().chest(1, 0, 0, NORMAL_CHEST, new TileEntityChest());

        List<IInventory> found = StorageNetworkFinder.find(world, 0, 0, 0);

        assertTrue(found.isEmpty());
    }

    @Test
    void limitsNetworkAtMaxNetworkBlocks() {
        FakeStorageWorld world = new FakeStorageWorld();
        for (int x = 0; x <= 5000; x++) {
            if (x % 2 == 0) {
                world.hub(x, 0, 0);
            } else {
                world.chest(x, 0, 0, NORMAL_CHEST, new TileEntityChest());
            }
        }

        List<IInventory> found = StorageNetworkFinder.find(world, 0, 0, 0);

        assertEquals(2048, found.size());
        long slots = 0L;
        for (IInventory inventory : found) {
            slots += inventory.getSizeInventory();
        }
        assertEquals(2048L * 27L, slots);
    }

    @Test
    void doubleChestFitsExactlyOnNetworkLimit() {
        FakeStorageWorld world = new FakeStorageWorld().hub(0, 0, 0);
        for (int x = 1; x <= 4092; x++) {
            if (x % 2 == 1) {
                world.chest(x, 0, 0, NORMAL_CHEST, new TileEntityChest());
            } else {
                world.hub(x, 0, 0);
            }
        }
        world.hub(4093, 0, 0)
            .chest(4094, 0, 0, NORMAL_CHEST, new TileEntityChest())
            .chest(4095, 0, 0, NORMAL_CHEST, new TileEntityChest())
            .hub(4096, 0, 0)
            .chest(4097, 0, 0, NORMAL_CHEST, new TileEntityChest());

        List<IInventory> found = StorageNetworkFinder.find(world, 0, 0, 0);

        assertEquals(2047, found.size());
        int largeChests = 0;
        int singleChests = 0;
        long slots = 0L;
        for (IInventory inventory : found) {
            if (inventory instanceof InventoryLargeChest) {
                largeChests++;
            } else {
                singleChests++;
            }
            slots += inventory.getSizeInventory();
        }
        assertEquals(1, largeChests);
        assertEquals(2046, singleChests);
        assertEquals(55296L, slots);
    }

    @Test
    void doesNotDuplicateInventoriesAndListsExactItemTotals() {
        Item itemA = new Item().setMaxStackSize(64);
        Item itemB = new Item().setMaxStackSize(64);
        TileEntityChest first = new TileEntityChest();
        TileEntityChest second = new TileEntityChest();
        TileEntityChest single = new TileEntityChest();
        first.setInventorySlotContents(0, new ItemStack(itemA, 10));
        second.setInventorySlotContents(0, new ItemStack(itemA, 20));
        second.setInventorySlotContents(26, new ItemStack(itemB, 7));
        single.setInventorySlotContents(3, new ItemStack(itemA, 3));
        single.setInventorySlotContents(4, new ItemStack(itemB, 4));
        FakeStorageWorld world = new FakeStorageWorld().hub(0, 1, 0)
            .hub(1, 1, 0)
            .chest(0, 0, 0, NORMAL_CHEST, first)
            .chest(1, 0, 0, NORMAL_CHEST, second)
            .chest(1, 1, 1, NORMAL_CHEST, single);

        List<IInventory> found = StorageNetworkFinder.find(world, 0, 1, 0);

        assertEquals(2, found.size());
        Set<IInventory> unique = Collections.newSetFromMap(new IdentityHashMap<IInventory, Boolean>());
        for (IInventory inventory : found) {
            assertTrue(unique.add(inventory), "inventory listed twice");
        }
        assertEquals(found.size(), unique.size());

        Map<ItemKey, Long> totals = StorageLogic.list(found);
        assertEquals(2, totals.size());
        assertEquals(Long.valueOf(33L), totals.get(ItemKey.of(new ItemStack(itemA, 1))));
        assertEquals(Long.valueOf(11L), totals.get(ItemKey.of(new ItemStack(itemB, 1))));

        StorageSummary summary = StorageLogic.summarize(found);
        assertEquals(2, summary.getInventoryCount());
        assertEquals(81L, summary.getSlotsTotal());
        assertEquals(5L, summary.getSlotsUsed());
        assertEquals(44L, summary.getItemCount());
    }

    private static void assertDoubleChest(int dx, int dz, int hubX, int hubY, int hubZ) {
        FakeStorageWorld world = new FakeStorageWorld().hub(hubX, hubY, hubZ)
            .chest(0, 0, 0, NORMAL_CHEST, new TileEntityChest())
            .chest(dx, 0, dz, NORMAL_CHEST, new TileEntityChest());

        List<IInventory> found = StorageNetworkFinder.find(world, hubX, hubY, hubZ);

        assertEquals(1, found.size());
        assertTrue(found.get(0) instanceof InventoryLargeChest);
        assertEquals(
            54,
            found.get(0)
                .getSizeInventory());
    }
}
