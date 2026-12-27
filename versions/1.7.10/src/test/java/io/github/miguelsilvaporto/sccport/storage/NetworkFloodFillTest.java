package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.TileEntityCable;

class NetworkFloodFillTest {

    private static final int NORMAL_CHEST = 0;
    private static final int TRAPPED_CHEST = 1;

    private Item itemA;
    private Item itemB;

    @BeforeEach
    void setUp() {
        itemA = TestItems.item(64);
        itemB = TestItems.item(64);
    }

    @Test
    void findsSingleChest() {
        TileEntityChest chest = new TileEntityChest();
        chest.setInventorySlotContents(0, TestItems.stack(itemA, 10));
        FakeStorageWorld world = new FakeStorageWorld().chest(1, 0, 0, NORMAL_CHEST, chest)
            .cable(0, 0, 0);
        world.getCable(0, 0, 0)
            .addPart(ForgeDirection.EAST.ordinal(), new ConnectorState());

        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);

        assertEquals(
            1,
            view.storages()
                .size());
        assertEquals(1, view.nodeCount());
        Map<ItemKey, Long> items = view.list();
        assertEquals(1, items.size());
        assertEquals(Long.valueOf(10L), items.get(ItemKey.of(TestItems.stack(itemA, 1))));
        StorageAccess.Storage storage = StorageAccess.at(world, 1, 0, 0, ForgeDirection.WEST.ordinal());
        assertNotNull(storage);
        assertEquals(27, storage.slotCount());
    }

    @Test
    void doubleChestAlongXReachedFromFirstHalf() {
        assertDoubleChest(1, 0, false);
    }

    @Test
    void doubleChestAlongXReachedFromSecondHalf() {
        assertDoubleChest(1, 0, true);
    }

    @Test
    void doubleChestAlongZReachedFromFirstHalf() {
        assertDoubleChest(0, 1, false);
    }

    @Test
    void doubleChestAlongZReachedFromSecondHalf() {
        assertDoubleChest(0, 1, true);
    }

    @Test
    void doubleChestReachedFromBothHalvesByTwoConnectorsIsCountedOnce() {
        TileEntityChest first = new TileEntityChest();
        first.setInventorySlotContents(0, TestItems.stack(itemA, 10));
        TileEntityChest second = new TileEntityChest();
        second.setInventorySlotContents(0, TestItems.stack(itemA, 20));
        second.setInventorySlotContents(1, TestItems.stack(itemB, 5));
        FakeStorageWorld world = new FakeStorageWorld().chest(0, 1, 0, NORMAL_CHEST, first)
            .chest(1, 1, 0, NORMAL_CHEST, second);
        world.putConnector(0, 0, 0, ForgeDirection.UP.ordinal());
        world.putConnector(1, 0, 0, ForgeDirection.UP.ordinal());

        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);

        assertEquals(2, view.nodeCount());
        assertEquals(
            2,
            view.storages()
                .size());
        assertEquals(
            1,
            view.counted()
                .size());
        Map<ItemKey, Long> items = view.list();
        assertEquals(2, items.size());
        assertEquals(Long.valueOf(30L), items.get(ItemKey.of(TestItems.stack(itemA, 1))));
        assertEquals(Long.valueOf(5L), items.get(ItemKey.of(TestItems.stack(itemB, 1))));
        assertEquals(54L, view.slotUsage()[1]);

        ItemStack inserted = view.insert(TestItems.stack(itemA, 50), false);
        assertNull(inserted);
        assertEquals(60, first.getStackInSlot(0).stackSize);
        assertEquals(20, second.getStackInSlot(0).stackSize);
        assertEquals(Long.valueOf(80L), view.count(ItemKey.of(TestItems.stack(itemA, 1))));

        ItemStack extracted = view.extract(ItemKey.of(TestItems.stack(itemA, 1)), 10, false);
        assertNotNull(extracted);
        assertEquals(10, extracted.stackSize);
        assertEquals(Long.valueOf(70L), view.count(ItemKey.of(TestItems.stack(itemA, 1))));
    }

    @Test
    void normalChestNextToTrappedChestIsNotDoubleChest() {
        TileEntityChest normal = new TileEntityChest();
        TileEntityChest trapped = new TileEntityChest();
        normal.setInventorySlotContents(0, TestItems.stack(itemA, 4));
        trapped.setInventorySlotContents(0, TestItems.stack(itemB, 6));
        FakeStorageWorld world = new FakeStorageWorld().chest(0, 1, 0, NORMAL_CHEST, normal)
            .chest(1, 1, 0, TRAPPED_CHEST, trapped);
        world.putConnector(0, 0, 0, ForgeDirection.UP.ordinal());
        world.putConnector(1, 0, 0, ForgeDirection.UP.ordinal());

        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);

        assertEquals(
            2,
            view.storages()
                .size());
        assertEquals(
            2,
            view.counted()
                .size());
        Map<ItemKey, Long> items = view.list();
        assertEquals(2, items.size());
        assertEquals(Long.valueOf(4L), items.get(ItemKey.of(TestItems.stack(itemA, 1))));
        assertEquals(Long.valueOf(6L), items.get(ItemKey.of(TestItems.stack(itemB, 1))));
        assertEquals(54L, view.slotUsage()[1]);
    }

    @Test
    void followsChainThroughDoubleChestAndCables() {
        TileEntityChest first = new TileEntityChest();
        TileEntityChest second = new TileEntityChest();
        TileEntityChest single = new TileEntityChest();
        first.setInventorySlotContents(0, TestItems.stack(itemA, 10));
        second.setInventorySlotContents(0, TestItems.stack(itemA, 20));
        second.setInventorySlotContents(26, TestItems.stack(itemB, 7));
        single.setInventorySlotContents(3, TestItems.stack(itemA, 3));
        single.setInventorySlotContents(4, TestItems.stack(itemB, 4));
        FakeStorageWorld world = new FakeStorageWorld().chest(0, 1, 0, NORMAL_CHEST, first)
            .chest(1, 1, 0, NORMAL_CHEST, second)
            .chest(3, 1, 0, NORMAL_CHEST, single);
        for (int x = 0; x <= 3; x++) {
            world.cable(x, 0, 0);
        }
        world.getCable(0, 0, 0)
            .addPart(ForgeDirection.UP.ordinal(), new ConnectorState());
        world.getCable(3, 0, 0)
            .addPart(ForgeDirection.UP.ordinal(), new ConnectorState());

        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);

        assertEquals(4, view.nodeCount());
        assertEquals(
            2,
            view.storages()
                .size());
        assertEquals(
            2,
            view.counted()
                .size());
        Map<ItemKey, Long> items = view.list();
        assertEquals(2, items.size());
        assertEquals(Long.valueOf(33L), items.get(ItemKey.of(TestItems.stack(itemA, 1))));
        assertEquals(Long.valueOf(11L), items.get(ItemKey.of(TestItems.stack(itemB, 1))));
        long[] usage = view.slotUsage();
        assertEquals(5L, usage[0]);
        assertEquals(81L, usage[1]);
    }

    @Test
    void handlesLoopsOfCables() {
        TileEntityChest chest = new TileEntityChest();
        chest.setInventorySlotContents(0, TestItems.stack(itemA, 8));
        FakeStorageWorld world = new FakeStorageWorld().chest(0, 1, 0, NORMAL_CHEST, chest)
            .cable(0, 0, 0)
            .cable(1, 0, 0)
            .cable(1, 0, 1)
            .cable(0, 0, 1);
        world.getCable(0, 0, 0)
            .addPart(ForgeDirection.UP.ordinal(), new ConnectorState());

        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);

        assertEquals(4, view.nodeCount());
        assertEquals(
            1,
            view.storages()
                .size());
        assertEquals(Long.valueOf(8L), view.count(ItemKey.of(TestItems.stack(itemA, 1))));
    }

    @Test
    void diagonalNeighboursAreNotConnected() {
        FakeStorageWorld world = new FakeStorageWorld().cable(0, 0, 0);
        // Put the connector and its chest diagonally above the cable.
        TileEntityChest chest = new TileEntityChest();
        chest.setInventorySlotContents(0, TestItems.stack(itemA, 2));
        world.putConnector(1, 1, 0, ForgeDirection.UP.ordinal());
        world.chest(1, 2, 0, NORMAL_CHEST, chest);

        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);

        assertEquals(1, view.nodeCount());
        assertTrue(
            view.storages()
                .isEmpty());
        assertTrue(
            view.list()
                .isEmpty());
    }

    @Test
    void readsFurnaceThroughTheTouchedSideOnly() {
        TileEntityFurnace furnace = new TileEntityFurnace();
        furnace.setInventorySlotContents(0, TestItems.stack(itemA, 5));
        furnace.setInventorySlotContents(2, TestItems.stack(itemB, 9));
        FakeStorageWorld world = new FakeStorageWorld().tile(0, 1, 0, furnace);
        world.putConnector(0, 0, 0, ForgeDirection.UP.ordinal());

        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);

        Map<ItemKey, Long> items = view.list();
        assertEquals(1, items.size());
        assertEquals(Long.valueOf(9L), items.get(ItemKey.of(TestItems.stack(itemB, 1))));
        assertFalse(items.containsKey(ItemKey.of(TestItems.stack(itemA, 1))));
    }

    @Test
    void doesNotReadOrCrossUnloadedPosition() {
        TileEntityChest unreachable = new TileEntityChest();
        unreachable.setInventorySlotContents(0, TestItems.stack(itemA, 9));
        FakeStorageWorld world = new FakeStorageWorld().cable(0, 0, 0)
            .cable(2, 0, 0)
            .chest(3, 0, 0, NORMAL_CHEST, unreachable);
        world.chest(-1, 0, 0, NORMAL_CHEST, new TileEntityChest())
            .chest(0, 1, 0, NORMAL_CHEST, new TileEntityChest())
            .chest(0, -1, 0, NORMAL_CHEST, new TileEntityChest())
            .chest(0, 0, 1, NORMAL_CHEST, new TileEntityChest())
            .chest(0, 0, -1, NORMAL_CHEST, new TileEntityChest());
        world.getCable(2, 0, 0)
            .addPart(ForgeDirection.EAST.ordinal(), new ConnectorState());

        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);

        assertEquals(1, view.nodeCount());
        assertTrue(
            view.storages()
                .isEmpty());
        assertTrue(
            view.list()
                .isEmpty());
        assertEquals(
            1,
            view.asleep()
                .size());
        NetworkView.Asleep asleep = view.asleep()
            .get(0);
        assertEquals(1, asleep.x());
        assertEquals(0, asleep.y());
        assertEquals(0, asleep.z());
        assertEquals("cable", asleep.kind());
    }

    @Test
    void unloadedNeighbourIsListedAsleep() {
        FakeStorageWorld world = new FakeStorageWorld().cable(0, 0, 0);
        for (int side = 0; side < 6; side++) {
            ForgeDirection direction = ForgeDirection.getOrientation(side);
            int nx = direction.offsetX;
            int ny = direction.offsetY;
            int nz = direction.offsetZ;
            if (nx == 1 && ny == 0 && nz == 0) {
                continue;
            }
            world.chest(nx, ny, nz, NORMAL_CHEST, new TileEntityChest());
        }

        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);

        assertEquals(1, view.nodeCount());
        assertEquals(
            1,
            view.asleep()
                .size());
        assertEquals(
            1,
            view.asleep()
                .get(0)
                .x());
        assertEquals(
            "cable",
            view.asleep()
                .get(0)
                .kind());
    }

    @Test
    void limitsNetworkAtMaxNetworkBlocks() {
        FakeStorageWorld world = new FakeStorageWorld();
        for (int x = 0; x <= 5000; x++) {
            if (x % 2 == 0) {
                world.cable(x, 0, 0);
            } else {
                world.putConnector(x, 0, 0, ForgeDirection.NORTH.ordinal());
            }
        }

        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);

        assertTrue(view.truncated());
        assertEquals(NetworkScanner.MAX_NODES, view.nodeCount());
        assertEquals(
            2048,
            view.storages()
                .size());
    }

    @Test
    void doubleChestFitsExactlyOnNetworkLimit() {
        FakeStorageWorld world = new FakeStorageWorld();
        for (int x = 0; x <= 4094; x++) {
            world.cable(x, 0, 0);
        }
        world.putConnector(4095, 0, 0, ForgeDirection.UP.ordinal());
        world.cable(4096, 0, 0);
        TileEntityChest first = new TileEntityChest();
        TileEntityChest second = new TileEntityChest();
        first.setInventorySlotContents(0, TestItems.stack(itemA, 3));
        second.setInventorySlotContents(0, TestItems.stack(itemA, 4));
        world.chest(4095, 1, 0, NORMAL_CHEST, first);
        world.chest(4095, 1, 1, NORMAL_CHEST, second);

        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);

        assertTrue(view.truncated());
        assertEquals(4096, view.nodeCount());
        assertEquals(
            1,
            view.storages()
                .size());
        assertEquals(54L, view.slotUsage()[1]);
        assertEquals(Long.valueOf(7L), view.count(ItemKey.of(TestItems.stack(itemA, 1))));
    }

    @Test
    void doesNotDuplicateInventoriesAndListsExactItemTotals() {
        TileEntityChest first = new TileEntityChest();
        TileEntityChest second = new TileEntityChest();
        TileEntityChest single = new TileEntityChest();
        first.setInventorySlotContents(0, TestItems.stack(itemA, 10));
        second.setInventorySlotContents(0, TestItems.stack(itemA, 20));
        second.setInventorySlotContents(26, TestItems.stack(itemB, 7));
        single.setInventorySlotContents(3, TestItems.stack(itemA, 3));
        single.setInventorySlotContents(4, TestItems.stack(itemB, 4));
        FakeStorageWorld world = new FakeStorageWorld().chest(0, 0, 0, NORMAL_CHEST, first)
            .chest(1, 0, 0, NORMAL_CHEST, second)
            .chest(1, 1, 1, NORMAL_CHEST, single)
            .cable(0, 1, 0)
            .cable(1, 1, 0);
        world.getCable(0, 1, 0)
            .addPart(ForgeDirection.DOWN.ordinal(), new ConnectorState());
        world.getCable(1, 1, 0)
            .addPart(ForgeDirection.SOUTH.ordinal(), new ConnectorState());

        NetworkView view = NetworkScanner.scan(world, 0, 1, 0);

        assertEquals(2, view.nodeCount());
        assertEquals(
            2,
            view.storages()
                .size());
        assertEquals(
            2,
            view.counted()
                .size());
        Map<ItemKey, Long> totals = view.list();
        assertEquals(2, totals.size());
        assertEquals(Long.valueOf(33L), totals.get(ItemKey.of(TestItems.stack(itemA, 1))));
        assertEquals(Long.valueOf(11L), totals.get(ItemKey.of(TestItems.stack(itemB, 1))));
        long[] usage = view.slotUsage();
        assertEquals(5L, usage[0]);
        assertEquals(81L, usage[1]);
        assertEquals(
            44L,
            view.count(ItemKey.of(TestItems.stack(itemA, 1))) + view.count(ItemKey.of(TestItems.stack(itemB, 1))));
    }

    @Test
    void sixConnectorsOnOneCableBlockAllWork() {
        FakeStorageWorld world = new FakeStorageWorld().cable(0, 0, 0);
        TileEntityCable cable = world.getCable(0, 0, 0);
        for (int side = 0; side < 6; side++) {
            ForgeDirection direction = ForgeDirection.getOrientation(side);
            int cx = direction.offsetX;
            int cy = direction.offsetY;
            int cz = direction.offsetZ;
            TileEntityChest chest = new TileEntityChest();
            chest.setInventorySlotContents(0, TestItems.stack(itemA, side + 1));
            world.chest(cx, cy, cz, NORMAL_CHEST, chest);
            ConnectorState state = new ConnectorState();
            state.setPriority(side);
            assertNotNull(cable.addPart(side, state));
        }

        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);

        assertEquals(6, cable.partCount());
        assertEquals(1, view.nodeCount());
        assertEquals(
            6,
            view.storages()
                .size());
        assertEquals(
            6,
            view.counted()
                .size());
        assertEquals(Long.valueOf(21L), view.count(ItemKey.of(TestItems.stack(itemA, 1))));
        long[] usage = view.slotUsage();
        assertEquals(6L, usage[0]);
        assertEquals(162L, usage[1]);
        assertEquals(
            5,
            view.storages()
                .get(0)
                .state()
                .priority());
        assertEquals(
            0,
            view.storages()
                .get(5)
                .state()
                .priority());
    }

    private void assertDoubleChest(int dx, int dz, boolean startFromSecondHalf) {
        TileEntityChest first = new TileEntityChest();
        TileEntityChest second = new TileEntityChest();
        first.setInventorySlotContents(0, TestItems.stack(itemA, 10));
        second.setInventorySlotContents(0, TestItems.stack(itemA, 20));
        second.setInventorySlotContents(1, TestItems.stack(itemB, 7));
        FakeStorageWorld world = new FakeStorageWorld().chest(0, 1, 0, NORMAL_CHEST, first)
            .chest(dx, 1, dz, NORMAL_CHEST, second);
        int startX = startFromSecondHalf ? dx : 0;
        int startZ = startFromSecondHalf ? dz : 0;
        world.putConnector(startX, 0, startZ, ForgeDirection.UP.ordinal());

        NetworkView view = NetworkScanner.scan(world, startX, 0, startZ);

        assertNotNull(view);
        assertEquals(
            1,
            view.counted()
                .size());
        Map<ItemKey, Long> items = view.list();
        assertEquals(2, items.size());
        assertEquals(Long.valueOf(30L), items.get(ItemKey.of(TestItems.stack(itemA, 1))));
        assertEquals(Long.valueOf(7L), items.get(ItemKey.of(TestItems.stack(itemB, 1))));
        assertEquals(54L, view.slotUsage()[1]);
        assertEquals(
            1,
            view.storages()
                .size());
        assertNotNull(world.getConnector(startX, 0, startZ));
    }
}
