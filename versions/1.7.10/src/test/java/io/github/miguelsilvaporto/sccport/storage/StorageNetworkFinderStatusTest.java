package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import net.minecraft.inventory.IInventory;
import net.minecraft.tileentity.TileEntityChest;

import org.junit.jupiter.api.Test;

class StorageNetworkFinderStatusTest {

    private static final int NORMAL_CHEST = 0;

    @Test
    void belowLimitDoesNotWarn() {
        FakeStorageWorld world = alternatingChain(StorageNetworkFinder.MAX_NETWORK_BLOCKS - 1);

        StorageNetworkFinder.Result result = StorageNetworkFinder.findWithStatus(world, 0, 0, 0);

        assertFalse(result.isLimitReached());
        assertEquals(
            2047,
            result.getInventories()
                .size());
        List<IInventory> plain = StorageNetworkFinder.find(world, 0, 0, 0);
        assertEquals(
            plain.size(),
            result.getInventories()
                .size());
    }

    @Test
    void exactlyAtLimitWarns() {
        FakeStorageWorld world = alternatingChain(StorageNetworkFinder.MAX_NETWORK_BLOCKS);

        StorageNetworkFinder.Result result = StorageNetworkFinder.findWithStatus(world, 0, 0, 0);

        assertTrue(result.isLimitReached());
        assertEquals(
            2048,
            result.getInventories()
                .size());
        assertEquals(
            StorageNetworkFinder.find(world, 0, 0, 0)
                .size(),
            result.getInventories()
                .size());
    }

    @Test
    void aboveLimitWarnsAndKeepsPartialInventories() {
        FakeStorageWorld world = alternatingChain(StorageNetworkFinder.MAX_NETWORK_BLOCKS + 5);

        StorageNetworkFinder.Result result = StorageNetworkFinder.findWithStatus(world, 0, 0, 0);

        assertTrue(result.isLimitReached());
        assertEquals(
            2048,
            result.getInventories()
                .size());
        assertEquals(
            2048L * 27L,
            StorageLogic.summarize(result.getInventories())
                .getSlotsTotal());
    }

    @Test
    void doubleChestThatWouldExceedLimitWarns() {
        FakeStorageWorld world = new FakeStorageWorld();
        int firstExtraHub = StorageNetworkFinder.MAX_NETWORK_BLOCKS - 3;
        for (int x = 0; x < firstExtraHub; x++) {
            if (x % 2 == 0) {
                world.hub(x, 0, 0);
            } else {
                world.chest(x, 0, 0, NORMAL_CHEST, new TileEntityChest());
            }
        }
        world.hub(firstExtraHub, 0, 0);
        world.hub(firstExtraHub + 1, 0, 0);
        world.chest(firstExtraHub + 2, 0, 0, NORMAL_CHEST, new TileEntityChest());
        world.chest(firstExtraHub + 3, 0, 0, NORMAL_CHEST, new TileEntityChest());

        StorageNetworkFinder.Result result = StorageNetworkFinder.findWithStatus(world, 0, 0, 0);

        assertTrue(result.isLimitReached());
        for (IInventory inventory : result.getInventories()) {
            assertFalse(inventory instanceof net.minecraft.inventory.InventoryLargeChest);
        }
    }

    @Test
    void unloadedOrNullStartHasNoWarning() {
        FakeStorageWorld world = new FakeStorageWorld().hub(0, 0, 0);
        StorageNetworkFinder.Result unloaded = StorageNetworkFinder.findWithStatus(world, 5, 5, 5);
        assertFalse(unloaded.isLimitReached());
        assertTrue(
            unloaded.getInventories()
                .isEmpty());
        StorageNetworkFinder.Result none = StorageNetworkFinder.findWithStatus((StorageWorld) null, 0, 0, 0);
        assertFalse(none.isLimitReached());
        assertTrue(
            none.getInventories()
                .isEmpty());
    }

    private static FakeStorageWorld alternatingChain(int blocks) {
        FakeStorageWorld world = new FakeStorageWorld();
        for (int x = 0; x < blocks; x++) {
            if (x % 2 == 0) {
                world.hub(x, 0, 0);
            } else {
                world.chest(x, 0, 0, NORMAL_CHEST, new TileEntityChest());
            }
        }
        return world;
    }
}
