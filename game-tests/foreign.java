package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.world.World;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeControllerTile;
import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeDrawer;
import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeSharedTile;
import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeSlaveDrawerTile;
import io.github.miguelsilvaporto.sccport.storage.FakeSpecialInventories.FakeSideInventory;
import io.github.miguelsilvaporto.sccport.storage.FakeSpecialInventories.SimpleInventory;

class StorageAccessTest {

    @AfterEach
    void restoreDefaultRefusedList() {
        StorageAccess.resetRefusedStorages();
    }

    @Test
    void plainChestAndUnloadedOrInvalidPositions() {
        Item item = new Item().setMaxStackSize(64);
        TileEntityChest chest = new TileEntityChest();
        chest.setInventorySlotContents(0, stack(item, 10));
        FakeStorageWorld world = new FakeStorageWorld().tile(1, 2, 3, chest);

        BulkStorage storage = StorageAccess.at(world, 1, 2, 3, 0);
        assertNotNull(storage);
        assertTrue(storage instanceof IInventory);
        assertEquals(27, storage.getSlotCount());
        assertEquals(10L, storage.getCount(0));

        assertNull(StorageAccess.at(world, 4, 2, 3, 0));
        assertNull(StorageAccess.at((World) null, 1, 2, 3, 0));
        assertNull(StorageAccess.at(world, 1, 2, 3, -1));
        assertNull(StorageAccess.at(world, 1, 2, 3, 6));
    }

    @Test
    void doubleChestBothHalvesShareIdentityAndCountOnce() {
        Item item = new Item().setMaxStackSize(64);
        TileEntityChest leftChest = new TileEntityChest();
        leftChest.setInventorySlotContents(0, stack(item, 10));
        TileEntityChest rightChest = new TileEntityChest();
        rightChest.setInventorySlotContents(0, stack(item, 5));
        FakeStorageWorld world = new FakeStorageWorld().chest(0, 0, 0, 0, leftChest)
            .chest(1, 0, 0, 0, rightChest);

        BulkStorage left = StorageAccess.at(world, 0, 0, 0, 0);
        BulkStorage right = StorageAccess.at(world, 1, 0, 0, 0);
        assertNotNull(left);
        assertNotNull(right);
        assertEquals(54, left.getSlotCount());
        assertEquals(54, right.getSlotCount());
        assertSame(left.getStorageIdentity(), right.getStorageIdentity());

        List<BulkStorage> connectors = Arrays.asList(left, right);
        ItemKey key = ItemKey.of(stack(item, 1));
        assertEquals(
            Long.valueOf(15L),
            StorageLogic.list(connectors)
                .get(key));
        StorageSummary summary = StorageLogic.summarize(connectors);
        assertEquals(1, summary.getInventoryCount());
        assertEquals(54L, summary.getSlotsTotal());
        assertEquals(15L, summary.getItemCount());
        assertNull(StorageLogic.insert(connectors, stack(item, 5), false));
        assertEquals(
            Long.valueOf(20L),
            StorageLogic.list(connectors)
                .get(key));
        assertEquals(15, leftChest.getStackInSlot(0).stackSize);
        assertEquals(5, rightChest.getStackInSlot(0).stackSize);
    }

    @Test
    void sidedInventoryFollowsAccessibleSlotsAndInsertExtractRules() {
        Item a = new Item().setMaxStackSize(64);
        Item b = new Item().setMaxStackSize(64);
        Item c = new Item().setMaxStackSize(64);
        Item d = new Item().setMaxStackSize(64);
        FakeSideInventory inventory = new FakeSideInventory(4);
        inventory.put(0, stack(a, 10));
        inventory.put(1, stack(b, 10));
        inventory.put(2, stack(c, 10));
        inventory.put(3, stack(d, 10));
        inventory.accessible(0, 0, 2)
            .canInsert(0, 0)
            .canExtract(0, 2)
            .accessible(1, 1, 3)
            .canInsert(1, 1)
            .canExtract(1, 3);
        FakeStorageWorld world = new FakeStorageWorld().tile(5, 5, 5, inventory);

        BulkStorage side0 = StorageAccess.at(world, 5, 5, 5, 0);
        assertNotNull(side0);
        assertEquals(2, side0.getSlotCount());
        List<BulkStorage> side0List = Collections.singletonList(side0);
        Map<ItemKey, Long> totals0 = StorageLogic.list(side0List);
        assertEquals(2, totals0.size());
        assertEquals(Long.valueOf(10L), totals0.get(ItemKey.of(stack(a, 1))));
        assertEquals(Long.valueOf(10L), totals0.get(ItemKey.of(stack(c, 1))));
        assertNull(totals0.get(ItemKey.of(stack(b, 1))));
        assertNull(totals0.get(ItemKey.of(stack(d, 1))));

        assertNull(StorageLogic.insert(side0List, stack(a, 5), false));
        assertEquals(15, inventory.getStackInSlot(0).stackSize);
        assertEquals(10, inventory.getStackInSlot(1).stackSize);
        assertEquals(10, inventory.getStackInSlot(2).stackSize);
        assertEquals(10, inventory.getStackInSlot(3).stackSize);
        ItemStack rejected = StorageLogic.insert(side0List, stack(b, 5), false);
        assertNotNull(rejected);
        assertEquals(5, rejected.stackSize);
        assertNull(StorageLogic.extract(side0List, stack(a, 1), 1, false));
        assertEquals(15, inventory.getStackInSlot(0).stackSize);
        ItemStack extractedC = StorageLogic.extract(side0List, stack(c, 1), 3, false);
        assertNotNull(extractedC);
        assertEquals(3, extractedC.stackSize);
        assertEquals(7, inventory.getStackInSlot(2).stackSize);

        BulkStorage side1 = StorageAccess.at(world, 5, 5, 5, 1);
        assertNotNull(side1);
        assertEquals(2, side1.getSlotCount());
        List<BulkStorage> side1List = Collections.singletonList(side1);
        Map<ItemKey, Long> totals1 = StorageLogic.list(side1List);
        assertEquals(2, totals1.size());
        assertEquals(Long.valueOf(10L), totals1.get(ItemKey.of(stack(b, 1))));
        assertEquals(Long.valueOf(10L), totals1.get(ItemKey.of(stack(d, 1))));
        assertNull(totals1.get(ItemKey.of(stack(a, 1))));
        assertNull(StorageLogic.insert(side1List, stack(b, 5), false));
        assertEquals(15, inventory.getStackInSlot(1).stackSize);
        ItemStack rejectedA = StorageLogic.insert(side1List, stack(a, 5), false);
        assertNotNull(rejectedA);
        assertEquals(5, rejectedA.stackSize);
    }

    @Test
    void refusedListCanBeShortenedAndExtendedAndHubSkipsRefusedBlocks() {
        Item item = new Item().setMaxStackSize(64);
        SimpleInventory crate = new SimpleInventory(1, 64);
        crate.put(0, stack(item, 3));
        TileEntityChest behind = new TileEntityChest();
        behind.setInventorySlotContents(0, stack(item, 7));
        FakeStorageWorld world = new FakeStorageWorld().hub(0, 0, 0)
            .tile(1, 0, 0, crate, "Botania:openCrate")
            .chest(2, 0, 0, 0, behind);

        assertNull(StorageAccess.at(world, 1, 0, 0, 0));
        assertTrue(
            StorageNetworkFinder.find(world, 0, 0, 0)
                .isEmpty());

        StorageAccess.setRefusedStorages(Collections.singletonList("SomeMod:someBlock"));
        assertNotNull(StorageAccess.at(world, 1, 0, 0, 0));
        assertEquals(
            2,
            StorageNetworkFinder.find(world, 0, 0, 0)
                .size());

        StorageAccess.setRefusedStorages(Collections.singletonList(SimpleInventory.class.getName()));
        assertNull(StorageAccess.at(world, 1, 0, 0, 0));
        StorageAccess.resetRefusedStorages();
        assertEquals(1, StorageAccess.refusedCount());
    }

    @Test
    void drawerSlaveSharesControllerIdentityAndCountsOnce() {
        Item itemA = new Item().setMaxStackSize(64);
        Item itemB = new Item().setMaxStackSize(64);
        FakeDrawer a = new FakeDrawer(1000).put(stack(itemA, 1), 10);
        FakeDrawer b = new FakeDrawer(1000).put(stack(itemB, 1), 20);
        FakeControllerTile controller = new FakeControllerTile(new FakeDrawer[] { a, b });
        FakeSlaveDrawerTile slave = new FakeSlaveDrawerTile(new FakeDrawer[] { a, b }, controller);
        FakeStorageWorld world = new FakeStorageWorld().tile(1, 0, 0, controller)
            .tile(2, 0, 0, slave);

        BulkStorage fromController = StorageAccess.at(world, 1, 0, 0, 0);
        BulkStorage fromSlave = StorageAccess.at(world, 2, 0, 0, 0);
        assertNotNull(fromController);
        assertNotNull(fromSlave);
        assertSame(controller, fromController.getStorageIdentity());
        assertSame(controller, fromSlave.getStorageIdentity());

        List<BulkStorage> connectors = Arrays.asList(fromController, fromSlave);
        StorageSummary summary = StorageLogic.summarize(connectors);
        assertEquals(2L, summary.getSlotsTotal());
        assertEquals(30L, summary.getItemCount());
        assertNull(StorageLogic.insert(connectors, stack(itemA, 5), false));
        assertEquals(15, a.getStoredItemCount());
        assertEquals(20, b.getStoredItemCount());
    }

    @Test
    void twoEnderChestsOfOneColourWithTenStonesCountTenNotTwenty() {
        Item stone = new Item().setMaxStackSize(64);
        FakeInventory shared = new FakeInventory(27, 64);
        shared.put(0, stack(stone, 10));
        FakeSharedTile first = new FakeSharedTile(shared);
        FakeSharedTile second = new FakeSharedTile(shared);
        FakeStorageWorld world = new FakeStorageWorld().hub(0, 0, 0)
            .tile(1, 0, 0, first)
            .tile(-1, 0, 0, second);

        BulkStorage connectorA = StorageAccess.at(world, 1, 0, 0, 0);
        BulkStorage connectorB = StorageAccess.at(world, -1, 0, 0, 0);
        assertNotNull(connectorA);
        assertNotNull(connectorB);
        assertSame(shared, connectorA.getStorageIdentity());
        assertSame(shared, connectorB.getStorageIdentity());
        List<BulkStorage> connectors = Arrays.asList(connectorA, connectorB);
        assertEquals(
            10L,
            StorageLogic.summarize(connectors)
                .getItemCount());
        assertEquals(
            Long.valueOf(10L),
            StorageLogic.list(connectors)
                .get(ItemKey.of(stack(stone, 1))));

        List<IInventory> found = StorageNetworkFinder.find(world, 0, 0, 0);
        assertEquals(1, found.size());
        assertEquals(
            10L,
            StorageLogic.summarize(found)
                .getItemCount());
        assertEquals(
            Long.valueOf(10L),
            StorageLogic.list(found)
                .get(ItemKey.of(stack(stone, 1))));
    }

    @Test
    void hubStillExcludesMachinesWhileStorageAccessReadsTheirSide() {
        Item item = new Item().setMaxStackSize(64);
        FakeSideInventory machine = new FakeSideInventory(1);
        machine.put(0, stack(item, 4));
        machine.accessible(0, 0)
            .canInsert(0, 0)
            .canExtract(0, 0);
        FakeStorageWorld world = new FakeStorageWorld().hub(0, 0, 0)
            .tile(1, 0, 0, machine);

        assertTrue(
            StorageNetworkFinder.find(world, 0, 0, 0)
                .isEmpty());
        BulkStorage storage = StorageAccess.at(world, 1, 0, 0, 0);
        assertNotNull(storage);
        assertEquals(1, storage.getSlotCount());
        assertEquals(
            4L,
            StorageLogic.summarize(Collections.singletonList(storage))
                .getItemCount());
    }

    private static ItemStack stack(Item item, int count, int damage) {
        return new ItemStack(item, count, damage);
    }

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count);
    }
}
