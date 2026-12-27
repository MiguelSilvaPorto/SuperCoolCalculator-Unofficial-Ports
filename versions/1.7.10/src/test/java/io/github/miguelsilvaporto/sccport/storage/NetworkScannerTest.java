package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.TileEntityStorageConnector;

class NetworkScannerTest {

    private Item itemA;
    private Item itemB;

    @BeforeEach
    void setUp() {
        itemA = TestItems.item(64);
        itemB = TestItems.item(64);
    }

    @Test
    void connectorReadsSidedInventoryOnTheSideItTouches() {
        FakeSidedInventory target = new FakeSidedInventory(2);
        target.put(0, TestItems.stack(itemA, 5));
        target.put(1, TestItems.stack(itemB, 7));
        // Facing west means the connector stands east of the target and touches side 5 (east).
        target.accessibleOn(5, 0);
        target.accessibleOn(4, 1);
        FakeStorageWorld world = new FakeStorageWorld();
        TileEntityStorageConnector connector = world.putConnector(1, 0, 0, ForgeDirection.WEST.ordinal());
        world.tile(0, 0, 0, target);

        NetworkView view = NetworkScanner.scan(world, 1, 0, 0);
        assertEquals(
            1,
            view.storages()
                .size());
        assertEquals(1, view.nodeCount());
        Map<ItemKey, Long> items = view.list();
        assertEquals(1, items.size());
        assertEquals(Long.valueOf(5L), items.get(ItemKey.of(TestItems.stack(itemA, 1))));
        assertNotNull(connector);

        // Same target with a connector facing east (touching side 4) sees slot 1 instead.
        FakeStorageWorld otherSide = new FakeStorageWorld();
        otherSide.putConnector(-1, 0, 0, ForgeDirection.EAST.ordinal());
        otherSide.tile(0, 0, 0, target);
        Map<ItemKey, Long> sideItems = NetworkScanner.scan(otherSide, -1, 0, 0)
            .list();
        assertEquals(1, sideItems.size());
        assertEquals(Long.valueOf(7L), sideItems.get(ItemKey.of(TestItems.stack(itemB, 1))));
    }

    @Test
    void connectorRespectsInsertAndExtractRulesOfTheTouchedSide() {
        FakeSidedInventory target = new FakeSidedInventory(2);
        target.put(0, TestItems.stack(itemA, 10));
        target.put(1, TestItems.stack(itemA, 20));
        target.accessibleOn(5, 0, 1);
        target.denyExtract(5, 1);
        target.denyInsert(5, 1);
        FakeStorageWorld world = new FakeStorageWorld();
        world.putConnector(1, 0, 0, ForgeDirection.WEST.ordinal());
        world.tile(0, 0, 0, target);
        NetworkView view = NetworkScanner.scan(world, 1, 0, 0);

        // Listed from the accessible slots but only slot 0 may be taken out.
        assertEquals(Long.valueOf(30L), view.count(ItemKey.of(TestItems.stack(itemA, 1))));
        ItemStack extracted = view.extract(ItemKey.of(TestItems.stack(itemA, 1)), 50, false);
        assertNotNull(extracted);
        assertEquals(10, extracted.stackSize);
        assertEquals(20, target.getStackInSlot(1).stackSize);
        assertTrue(target.getStackInSlot(0) == null);

        // Slot 1 refuses inserts; the empty slot 0 accepts only up to 64.
        ItemStack inserted = view.insert(TestItems.stack(itemA, 70), false);
        assertNotNull(inserted);
        assertEquals(6, inserted.stackSize);
        assertEquals(64, target.getStackInSlot(0).stackSize);
        assertEquals(20, target.getStackInSlot(1).stackSize);
    }

    @Test
    void connectorDoesNotReadFromBehindOrSide() {
        FakeSidedInventory front = new FakeSidedInventory(1);
        front.put(0, TestItems.stack(itemA, 4));
        FakeSidedInventory behind = new FakeSidedInventory(1);
        behind.put(0, TestItems.stack(itemB, 9));
        FakeStorageWorld world = new FakeStorageWorld();
        world.putConnector(0, 0, 0, ForgeDirection.EAST.ordinal());
        world.tile(1, 0, 0, front);
        world.tile(-1, 0, 0, behind);

        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        Map<ItemKey, Long> items = view.list();
        assertEquals(1, items.size());
        assertEquals(Long.valueOf(4L), items.get(ItemKey.of(TestItems.stack(itemA, 1))));
        assertFalse(items.containsKey(ItemKey.of(TestItems.stack(itemB, 1))));
        assertTrue(view.extract(ItemKey.of(TestItems.stack(itemB, 1)), 1, false) == null);
    }

    @Test
    void cableJoinsCablesAndConnectorsButNeverAChest() {
        FakeStorageWorld world = new FakeStorageWorld().cable(0, 0, 0);
        world.cable(1, 0, 0);
        TileEntityStorageConnector connector = world.putConnector(2, 0, 0, ForgeDirection.UP.ordinal());
        FakeSidedInventory above = new FakeSidedInventory(1);
        above.put(0, TestItems.stack(itemA, 6));
        world.tile(2, 1, 0, above);

        // A chest next to the cable and another next to the connector must not become nodes.
        net.minecraft.tileentity.TileEntityChest chest = new net.minecraft.tileentity.TileEntityChest();
        chest.setInventorySlotContents(0, TestItems.stack(itemB, 5));
        world.chest(0, 1, 0, 0, chest);

        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        assertEquals(3, view.nodeCount());
        assertEquals(
            1,
            view.storages()
                .size());
        Map<ItemKey, Long> items = view.list();
        assertEquals(1, items.size());
        assertEquals(Long.valueOf(6L), items.get(ItemKey.of(TestItems.stack(itemA, 1))));
        assertNotNull(connector);

        FakeStorageWorld cableAndChest = new FakeStorageWorld().cable(0, 0, 0);
        net.minecraft.tileentity.TileEntityChest onlyChest = new net.minecraft.tileentity.TileEntityChest();
        onlyChest.setInventorySlotContents(0, TestItems.stack(itemA, 3));
        cableAndChest.chest(1, 0, 0, 0, onlyChest);
        NetworkView lonely = NetworkScanner.scan(cableAndChest, 0, 0, 0);
        assertEquals(1, lonely.nodeCount());
        assertTrue(
            lonely.storages()
                .isEmpty());
        assertTrue(
            lonely.list()
                .isEmpty());
    }

    @Test
    void unloadedStartReturnsNoStorageAndIsNeverRead() {
        FakeSidedInventory target = new FakeSidedInventory(1);
        target.put(0, TestItems.stack(itemA, 1));
        FakeStorageWorld world = new FakeStorageWorld();
        world.putConnector(1, 0, 0, ForgeDirection.WEST.ordinal());
        world.tile(0, 0, 0, target);
        world.unload(0, 0, 0);

        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        assertEquals(0, view.nodeCount());
        assertTrue(
            view.storages()
                .isEmpty());
        assertTrue(
            view.list()
                .isEmpty());
        assertFalse(view.truncated());
    }
}
