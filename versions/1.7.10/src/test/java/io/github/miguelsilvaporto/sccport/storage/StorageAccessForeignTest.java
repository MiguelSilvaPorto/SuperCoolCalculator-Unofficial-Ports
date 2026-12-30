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

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeAliasTile;
import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeControllerTile;
import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeDrawer;
import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeDrawerTile;
import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeSharedTile;
import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeSlaveDrawerTile;
import io.github.miguelsilvaporto.sccport.storage.FakeSpecialInventories.FakeSideInventory;
import io.github.miguelsilvaporto.sccport.storage.FakeSpecialInventories.SimpleInventory;

class StorageAccessForeignTest {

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

        BulkStorage storage = StorageAccess.at(world, 1, 2, 3, 0)
            .bulk();
        assertNotNull(storage);
        assertTrue(storage instanceof IInventory);
        assertEquals(27, storage.getSlotCount());
        assertEquals(10L, storage.getCount(0));

        assertNull(StorageAccess.at(world, 4, 2, 3, 0));
        assertNull(StorageAccess.at(null, 1, 2, 3, 0));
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

        BulkStorage left = StorageAccess.at(world, 0, 0, 0, 0)
            .bulk();
        BulkStorage right = StorageAccess.at(world, 1, 0, 0, 0)
            .bulk();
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

        BulkStorage side0 = StorageAccess.at(world, 5, 5, 5, 0)
            .bulk();
        assertNotNull(side0);
        assertEquals(2, side0.getSlotCount());
        List<BulkStorage> side0List = Collections.singletonList(side0);
        Map<ItemKey, Long> totals0 = StorageLogic.list(side0List);
        assertEquals(1, totals0.size());
        assertNull(totals0.get(ItemKey.of(stack(a, 1))));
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

        BulkStorage side1 = StorageAccess.at(world, 5, 5, 5, 1)
            .bulk();
        assertNotNull(side1);
        assertEquals(2, side1.getSlotCount());
        List<BulkStorage> side1List = Collections.singletonList(side1);
        Map<ItemKey, Long> totals1 = StorageLogic.list(side1List);
        assertEquals(1, totals1.size());
        assertNull(totals1.get(ItemKey.of(stack(b, 1))));
        assertEquals(Long.valueOf(10L), totals1.get(ItemKey.of(stack(d, 1))));
        assertNull(totals1.get(ItemKey.of(stack(a, 1))));
        assertNull(StorageLogic.insert(side1List, stack(b, 5), false));
        assertEquals(15, inventory.getStackInSlot(1).stackSize);
        ItemStack rejectedA = StorageLogic.insert(side1List, stack(a, 5), false);
        assertNotNull(rejectedA);
        assertEquals(5, rejectedA.stackSize);
    }

    @Test
    void refusedListCanBeShortenedAndExtended() {
        Item item = new Item().setMaxStackSize(64);
        SimpleInventory crate = new SimpleInventory(1, 64);
        crate.put(0, stack(item, 3));
        TileEntityChest behind = new TileEntityChest();
        behind.setInventorySlotContents(0, stack(item, 7));
        FakeStorageWorld world = new FakeStorageWorld().tile(1, 0, 0, crate, "Botania:openCrate")
            .chest(2, 0, 0, 0, behind);

        assertNull(StorageAccess.at(world, 1, 0, 0, 0));
        assertEquals(
            StorageAccess.TargetStatus.REFUSED,
            StorageAccess.inspect(world, 1, 0, 0, 0)
                .status());

        StorageAccess.setRefusedStorages(Collections.singletonList("SomeMod:someBlock"));
        assertNotNull(StorageAccess.at(world, 1, 0, 0, 0));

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

        BulkStorage fromController = StorageAccess.at(world, 1, 0, 0, 0)
            .bulk();
        BulkStorage fromSlave = StorageAccess.at(world, 2, 0, 0, 0)
            .bulk();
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
        FakeStorageWorld world = new FakeStorageWorld().tile(1, 0, 0, first)
            .tile(-1, 0, 0, second);

        BulkStorage connectorA = StorageAccess.at(world, 1, 0, 0, 0)
            .bulk();
        BulkStorage connectorB = StorageAccess.at(world, -1, 0, 0, 0)
            .bulk();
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

        NetworkView view = world.connected();
        assertEquals(
            1,
            view.counted()
                .size());
        assertEquals(10L, view.count(ItemKey.of(stack(stone, 1))));
        assertEquals(
            Long.valueOf(10L),
            view.list()
                .get(ItemKey.of(stack(stone, 1))));
    }

    @Test
    void machinesAreReadThroughTheTouchedSide() {
        Item item = new Item().setMaxStackSize(64);
        FakeSideInventory machine = new FakeSideInventory(1);
        machine.put(0, stack(item, 4));
        machine.accessible(0, 0)
            .canInsert(0, 0)
            .canExtract(0, 0);
        FakeStorageWorld world = new FakeStorageWorld().tile(1, 0, 0, machine);

        BulkStorage storage = StorageAccess.at(world, 1, 0, 0, 0)
            .bulk();
        assertNotNull(storage);
        assertEquals(1, storage.getSlotCount());
        assertEquals(
            4L,
            StorageLogic.summarize(Collections.singletonList(storage))
                .getItemCount());
    }

    @Test
    void twoTilesThatShareTheirStacksCountOnce() {
        Item item = new Item().setMaxStackSize(64);
        FakeInventory shared = new FakeInventory(1);
        shared.put(0, stack(item, 12));
        FakeStorageWorld world = new FakeStorageWorld().tile(1, 0, 0, new FakeAliasTile(shared))
            .tile(0, 1, 0, new FakeAliasTile(shared));
        assertEquals(
            12L,
            world.connected()
                .count(ItemKey.of(stack(item, 1))));
    }

    @Test
    void overlappingSidesOfOneMachineCountEverySlotOnce() {
        Item a = new Item().setMaxStackSize(64);
        Item b = new Item().setMaxStackSize(64);
        Item c = new Item().setMaxStackSize(64);
        FakeSideInventory machine = new FakeSideInventory(3);
        machine.put(0, stack(a, 1));
        machine.put(1, stack(b, 2));
        machine.put(2, stack(c, 3));
        machine.accessible(0, 0, 1)
            .canExtract(0, 0, 1)
            .accessible(1, 1, 2)
            .canExtract(1, 1, 2);
        FakeStorageWorld world = new FakeStorageWorld().tile(0, 0, 0, machine);
        java.util.Set<Object> seen = StorageAccess.newSeen();
        Map<ItemKey, Long> below = StorageAccess.inspect(world, 0, 0, 0, 0, seen)
            .storage()
            .list();
        Map<ItemKey, Long> above = StorageAccess.inspect(world, 0, 0, 0, 1, seen)
            .storage()
            .list();
        assertEquals(2, below.size());
        assertEquals(Collections.singletonMap(ItemKey.of(stack(c, 1)), Long.valueOf(3L)), above);
    }

    @Test
    void creativeStorageIsRefused() {
        FakeDrawerTile creative = new FakeDrawerTile(1, 1000);
        creative.drawer(0)
            .put(stack(new Item(), 1), 10);
        creative.drawer(0)
            .setUnlimited(true);
        StorageAccess.Target target = StorageAccess.inspect(new FakeStorageWorld().tile(0, 0, 0, creative), 0, 0, 0, 0);
        assertNull(target.storage());
        assertEquals(StorageAccess.TargetStatus.REFUSED, target.status());
    }

    @Test
    void aNearlyFullDrawerSaysHowMuchFits() {
        FakeDrawerTile drawers = new FakeDrawerTile(2, 1000);
        drawers.drawer(0)
            .put(stack(new Item(), 1), 990);
        StorageAccess.Storage storage = StorageAccess.at(new FakeStorageWorld().tile(0, 0, 0, drawers), 0, 0, 0, 0);
        assertEquals(2000L, storage.capacity());
    }

    @Test
    void capacityOfPlainInventoryUsesTheStackLimitOfItemsAlreadyInSlots() {
        Item single = new Item().setMaxStackSize(1);
        Item sixteen = new Item().setMaxStackSize(16);
        SimpleInventory inventory = new SimpleInventory(3, 64);
        inventory.put(0, stack(single, 1));
        inventory.put(1, stack(sixteen, 10));
        StorageAccess.Storage storage = StorageAccess.at(new FakeStorageWorld().tile(0, 0, 0, inventory), 0, 0, 0, 0);
        assertEquals(1L + 16L + 64L, storage.capacity());
    }

    private static ItemStack stack(Item item, int count, int damage) {
        return new ItemStack(item, count, damage);
    }

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count);
    }
}
