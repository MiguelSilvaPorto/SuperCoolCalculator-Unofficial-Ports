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
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.CableBoxes;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;

class NetworkViewTest {

    private Item itemA;
    private Item itemB;

    @BeforeEach
    void setUp() {
        itemA = TestItems.item(64);
        itemB = TestItems.item(64);
    }

    @Test
    void twoConnectorsOnOneChestAreCountedOnce() {
        TileEntityChest chest = new TileEntityChest();
        chest.setInventorySlotContents(0, TestItems.stack(itemA, 10));
        FakeStorageWorld world = new FakeStorageWorld().chest(0, 0, 0, 0, chest)
            .cable(-1, 0, -1);
        world.putConnector(-1, 0, 0, ForgeDirection.EAST.ordinal());
        world.putConnector(0, 0, -1, ForgeDirection.SOUTH.ordinal());

        NetworkView view = NetworkScanner.scan(world, -1, 0, -1);

        assertEquals(3, view.nodeCount());
        assertEquals(
            2,
            view.storages()
                .size());
        assertEquals(
            1,
            view.counted()
                .size());
        assertEquals(Long.valueOf(10L), view.count(ItemKey.of(TestItems.stack(itemA, 1))));
        assertEquals(
            1,
            view.list()
                .size());

        assertNull(view.insert(TestItems.stack(itemA, 5), false));
        assertEquals(15, chest.getStackInSlot(0).stackSize);
        assertEquals(Long.valueOf(15L), view.count(ItemKey.of(TestItems.stack(itemA, 1))));

        ItemStack extracted = view.extract(ItemKey.of(TestItems.stack(itemA, 1)), 20, false);
        assertNotNull(extracted);
        assertEquals(15, extracted.stackSize);
        assertNull(chest.getStackInSlot(0));
    }

    @Test
    void twoConnectorsOnOneChestExposeTheUnionOfTheirReadFilters() {
        TileEntityChest chest = new TileEntityChest();
        chest.setInventorySlotContents(0, TestItems.stack(itemA, 10));
        chest.setInventorySlotContents(1, TestItems.stack(itemB, 20));
        FakeStorageWorld world = new FakeStorageWorld().chest(0, 0, 0, 0, chest)
            .cable(-1, 0, 0)
            .cable(0, 0, -1)
            .cable(-1, 0, -1);
        ItemFilter filter = new ItemFilter(27, TestItems.lookup(), TestItems.oreLookup());
        filter.set(0, "i:" + TestItems.id(itemA));
        ConnectorState filtering = new ConnectorState(filter);
        filtering.setPriority(10);
        filtering.setFilterReads(true);
        world.getCable(-1, 0, 0)
            .addPart(ForgeDirection.EAST.ordinal(), filtering);
        world.getCable(0, 0, -1)
            .addPart(ForgeDirection.SOUTH.ordinal(), new ConnectorState());

        NetworkView view = NetworkScanner.scan(world, -1, 0, -1);

        assertEquals(Long.valueOf(10L), view.count(ItemKey.of(TestItems.stack(itemA, 1))));
        assertEquals(Long.valueOf(20L), view.count(ItemKey.of(TestItems.stack(itemB, 1))));
        assertEquals(
            Long.valueOf(10L),
            view.list()
                .get(ItemKey.of(TestItems.stack(itemA, 1))));
        assertEquals(
            Long.valueOf(20L),
            view.list()
                .get(ItemKey.of(TestItems.stack(itemB, 1))));
        assertEquals(2L, view.slotUsage()[0], "both occupied slots are visible once through the two connectors");
        assertEquals(27L, view.slotUsage()[1], "the chest's 27 slots are counted once through both connectors");
    }

    @Test
    void exactReadFilterHidesTheDamageAndNbtVariantsItRejects() {
        ItemFilter filter = new ItemFilter(27, TestItems.lookup(), TestItems.oreLookup());
        filter.set(0, "x:" + TestItems.id(itemA) + "|0");
        ConnectorState state = new ConnectorState(filter);
        state.setFilterReads(true);
        TileEntityChest chest = new TileEntityChest();
        chest.setInventorySlotContents(0, TestItems.stack(itemA, 5, 0));
        chest.setInventorySlotContents(1, TestItems.stack(itemA, 7, 1));
        chest.setInventorySlotContents(2, TestItems.tagged(itemA, 3, 0, "kind", "other"));
        FakeStorageWorld world = new FakeStorageWorld().chest(0, 0, 0, 0, chest)
            .cable(-1, 0, 0);
        world.getCable(-1, 0, 0)
            .addPart(ForgeDirection.EAST.ordinal(), state);

        NetworkView view = NetworkScanner.scan(world, -1, 0, 0);

        ItemKey plain = ItemKey.of(TestItems.stack(itemA, 1, 0));
        ItemKey damaged = ItemKey.of(TestItems.stack(itemA, 1, 1));
        ItemKey tagged = ItemKey.of(TestItems.tagged(itemA, 1, 0, "kind", "other"));
        assertEquals(
            1,
            view.list()
                .size());
        assertEquals(
            Long.valueOf(5L),
            view.list()
                .get(plain));
        assertEquals(5L, view.count(plain));
        assertEquals(0L, view.count(damaged));
        assertEquals(0L, view.count(tagged));
        assertNull(view.extract(damaged, 1, false));
        assertNotNull(view.extract(plain, 5, false));
    }

    @Test
    void slotUsageCountsVisibleSlotsAndLeavesHiddenSlotsOut() {
        TileEntityChest chest = new TileEntityChest();
        chest.setInventorySlotContents(0, TestItems.stack(itemA, 5));
        chest.setInventorySlotContents(1, TestItems.stack(itemA, 10));
        chest.setInventorySlotContents(2, TestItems.stack(itemB, 7));
        FakeStorageWorld world = new FakeStorageWorld().chest(0, 0, 0, 0, chest)
            .cable(-1, 0, 0);
        ItemFilter filter = new ItemFilter(27, TestItems.lookup(), TestItems.oreLookup());
        filter.set(0, "i:" + TestItems.id(itemA));
        ConnectorState state = new ConnectorState(filter);
        state.setFilterReads(true);
        world.getCable(-1, 0, 0)
            .addPart(ForgeDirection.EAST.ordinal(), state);

        NetworkView view = NetworkScanner.scan(world, -1, 0, 0);

        long[] usage = view.slotUsage();
        assertEquals(2L, usage[0]);
        assertEquals(26L, usage[1], "only the slot hidden by the filter is left out");
    }

    @Test
    void connectorOnEachOfTheSixSidesWorksAndFacesItsTarget() {
        for (int side = 0; side < 6; side++) {
            ForgeDirection direction = ForgeDirection.getOrientation(side);
            FakeStorageWorld world = new FakeStorageWorld().cable(0, 0, 0);
            TileEntityCable cable = world.getCable(0, 0, 0);
            ConnectorState state = new ConnectorState();
            assertNotNull(cable.addPart(side, state));
            FakeSidedInventory target = new FakeSidedInventory(1);
            target.put(0, TestItems.stack(itemA, side + 1));
            world.tile(direction.offsetX, direction.offsetY, direction.offsetZ, target);

            NetworkView view = NetworkScanner.scan(world, 0, 0, 0);

            assertEquals(
                1,
                view.storages()
                    .size(),
                "side " + side);
            ConnectorRef ref = view.storages()
                .get(0);
            assertEquals(side, ref.facing(), "facing " + side);
            assertEquals(side, ref.side(), "part side " + side);
            assertEquals(direction.offsetX, ref.targetX());
            assertEquals(direction.offsetY, ref.targetY());
            assertEquals(direction.offsetZ, ref.targetZ());
            assertEquals(
                direction.getOpposite()
                    .ordinal(),
                ref.targetSide());
            assertEquals(
                Long.valueOf(side + 1),
                view.count(ItemKey.of(TestItems.stack(itemA, 1))),
                "item count side " + side);

            double[] plate = CableBoxes.plate(side);
            double thickness;
            if (direction.offsetY != 0) {
                thickness = plate[4] - plate[1];
            } else if (direction.offsetX != 0) {
                thickness = plate[3] - plate[0];
            } else {
                thickness = plate[5] - plate[2];
            }
            assertEquals(3.0D / 16.0D, thickness, 1e-9D, "plate thickness side " + side);
            assertTrue(cable.parts()[side] == state);
        }
    }

    @Test
    void standaloneConnectorWorksOnEachOfTheSixSides() {
        for (int side = 0; side < 6; side++) {
            ForgeDirection direction = ForgeDirection.getOrientation(side);
            FakeSidedInventory target = new FakeSidedInventory(1);
            target.put(0, TestItems.stack(itemA, side + 2));
            FakeStorageWorld world = new FakeStorageWorld().tile(0, 0, 0, target);
            world.putConnector(-direction.offsetX, -direction.offsetY, -direction.offsetZ, side);

            NetworkView view = NetworkScanner.scan(world, -direction.offsetX, -direction.offsetY, -direction.offsetZ);

            assertEquals(
                1,
                view.storages()
                    .size(),
                "side " + side);
            ConnectorRef ref = view.storages()
                .get(0);
            assertEquals(-1, ref.side());
            assertEquals(side, ref.facing());
            assertEquals(0, ref.targetX());
            assertEquals(0, ref.targetY());
            assertEquals(0, ref.targetZ());
            assertEquals(Long.valueOf(side + 2), view.count(ItemKey.of(TestItems.stack(itemA, 1))));
        }
    }

    @Test
    void storePriorityAndWhitelistPreference() {
        FakeStorageWorld world = new FakeStorageWorld().cable(0, 0, 0);
        TileEntityCable cable = world.getCable(0, 0, 0);
        FakeSidedInventory low = new FakeSidedInventory(1);
        FakeSidedInventory high = new FakeSidedInventory(1);
        FakeSidedInventory middle = new FakeSidedInventory(1);
        world.tile(0, 1, 0, high);
        world.tile(1, 0, 0, middle);
        world.tile(0, 0, 1, low);
        ConnectorState highState = new ConnectorState();
        highState.setPriority(10);
        ConnectorState middleState = new ConnectorState();
        middleState.setPriority(5);
        ConnectorState lowState = new ConnectorState();
        lowState.setPriority(0);
        cable.addPart(ForgeDirection.UP.ordinal(), highState);
        cable.addPart(ForgeDirection.EAST.ordinal(), middleState);
        cable.addPart(ForgeDirection.SOUTH.ordinal(), lowState);

        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        assertEquals(
            3,
            view.storages()
                .size());
        assertEquals(
            10,
            view.storages()
                .get(0)
                .state()
                .priority());
        assertEquals(
            5,
            view.storages()
                .get(1)
                .state()
                .priority());
        assertEquals(
            0,
            view.storages()
                .get(2)
                .state()
                .priority());

        assertNull(view.insert(TestItems.stack(itemA, 70), false));
        assertEquals(64, high.getStackInSlot(0).stackSize);
        assertEquals(6, middle.getStackInSlot(0).stackSize);
        assertNull(low.getStackInSlot(0));

        FakeSidedInventory plain = new FakeSidedInventory(1);
        FakeSidedInventory preferred = new FakeSidedInventory(1);
        FakeStorageWorld equal = new FakeStorageWorld().cable(0, 0, 0);
        equal.tile(0, 1, 0, plain);
        equal.tile(1, 0, 0, preferred);
        TileEntityCable equalCable = equal.getCable(0, 0, 0);
        ConnectorState plainState = new ConnectorState();
        ConnectorState preferredState = new ConnectorState(
            new ItemFilter(27, TestItems.lookup(), TestItems.oreLookup()));
        preferredState.filter()
            .set(0, "i:" + TestItems.id(itemA));
        equalCable.addPart(ForgeDirection.UP.ordinal(), plainState);
        equalCable.addPart(ForgeDirection.EAST.ordinal(), preferredState);

        NetworkView equalView = NetworkScanner.scan(equal, 0, 0, 0);
        assertNull(equalView.insert(TestItems.stack(itemA, 10), false));
        assertEquals(10, preferred.getStackInSlot(0).stackSize);
        assertNull(plain.getStackInSlot(0));

        assertNull(equalView.insert(TestItems.stack(itemB, 10), false));
        assertEquals(10, plain.getStackInSlot(0).stackSize);
    }

    @Test
    void takePriorityOrdersExtractionAndFallsBackToStorePriority() {
        FakeStorageWorld world = new FakeStorageWorld().cable(0, 0, 0);
        TileEntityCable cable = world.getCable(0, 0, 0);
        FakeSidedInventory chestA = new FakeSidedInventory(1);
        FakeSidedInventory chestB = new FakeSidedInventory(1);
        FakeSidedInventory chestC = new FakeSidedInventory(1);
        chestA.put(0, TestItems.stack(itemA, 10));
        chestB.put(0, TestItems.stack(itemA, 10));
        chestC.put(0, TestItems.stack(itemA, 10));
        world.tile(0, 1, 0, chestA);
        world.tile(1, 0, 0, chestB);
        world.tile(0, 0, 1, chestC);
        ConnectorState stateA = new ConnectorState();
        stateA.setPriority(10);
        ConnectorState stateB = new ConnectorState();
        stateB.setPriority(0);
        ConnectorState stateC = new ConnectorState();
        stateC.setPriority(5);
        cable.addPart(ForgeDirection.UP.ordinal(), stateA);
        cable.addPart(ForgeDirection.EAST.ordinal(), stateB);
        cable.addPart(ForgeDirection.SOUTH.ordinal(), stateC);

        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        ItemKey key = ItemKey.of(TestItems.stack(itemA, 1));

        ItemStack first = view.extract(key, 5, false);
        assertNotNull(first);
        assertEquals(5, first.stackSize);
        assertEquals(5, chestA.getStackInSlot(0).stackSize);
        assertEquals(10, chestB.getStackInSlot(0).stackSize);
        assertEquals(10, chestC.getStackInSlot(0).stackSize);

        stateB.setExtractPriority(100);
        stateC.setExtractPriority(50);
        assertTrue(stateB.hasOwnExtractPriority());
        assertEquals(100, stateB.extractPriority());

        ItemStack second = view.extract(key, 15, false);
        assertNotNull(second);
        assertEquals(15, second.stackSize);
        assertNull(chestB.getStackInSlot(0));
        assertEquals(5, chestC.getStackInSlot(0).stackSize);
        assertEquals(5, chestA.getStackInSlot(0).stackSize);

        stateB.clearExtractPriority();
        assertFalse(stateB.hasOwnExtractPriority());
        assertEquals(0, stateB.extractPriority());
        ItemStack third = view.extract(key, 5, false);
        assertNotNull(third);
        assertEquals(5, third.stackSize);
        assertNull(chestC.getStackInSlot(0));
        assertEquals(5, chestA.getStackInSlot(0).stackSize);
        ItemStack fourth = view.extract(key, 10, false);
        assertNotNull(fourth);
        assertEquals(5, fourth.stackSize);
        assertNull(chestA.getStackInSlot(0));
        assertNull(view.extract(key, 10, false));
        assertEquals(0L, view.count(key));
    }

    @Test
    void flowBothImportExportControlsReadingWritingAndTaking() {
        FakeSidedInventory target = new FakeSidedInventory(3);
        target.put(0, TestItems.stack(itemA, 10));
        FakeStorageWorld world = new FakeStorageWorld();
        world.putConnector(-1, 0, 0, ForgeDirection.EAST.ordinal());
        world.tile(0, 0, 0, target);
        NetworkView view = NetworkScanner.scan(world, -1, 0, 0);
        ConnectorState state = view.storages()
            .get(0)
            .state();
        ItemKey keyA = ItemKey.of(TestItems.stack(itemA, 1));
        ItemKey keyB = ItemKey.of(TestItems.stack(itemB, 1));

        assertEquals(ConnectorState.Flow.BOTH, state.flow());
        assertTrue(
            state.flow()
                .reads());
        assertTrue(
            state.flow()
                .writes());
        assertEquals(Long.valueOf(10L), view.count(keyA));

        state.setFlow(ConnectorState.Flow.IMPORT);
        assertEquals(Long.valueOf(10L), view.count(keyA));
        ItemStack refused = view.insert(TestItems.stack(itemB, 4), false);
        assertNotNull(refused);
        assertEquals(4, refused.stackSize);
        assertNull(target.getStackInSlot(1));
        assertNotNull(view.extract(keyA, 4, false));
        assertEquals(6, target.getStackInSlot(0).stackSize);

        target.put(0, TestItems.stack(itemA, 10));
        target.put(1, null);
        state.setFlow(ConnectorState.Flow.EXPORT);
        assertTrue(
            view.list()
                .isEmpty());
        assertEquals(0L, view.count(keyA));
        assertNull(view.extract(keyA, 4, false));
        assertNull(view.insert(TestItems.stack(itemB, 4), false));
        assertEquals(4, target.getStackInSlot(1).stackSize);

        state.setFlow(ConnectorState.Flow.IMPORT);
        assertEquals(
            2,
            view.list()
                .size());
        assertEquals(Long.valueOf(4L), view.count(keyB));
        assertEquals(Long.valueOf(10L), view.count(keyA));

        state.setFlow(ConnectorState.Flow.BOTH);
        assertNull(view.insert(TestItems.stack(itemA, 54), false));
        assertEquals(64, target.getStackInSlot(0).stackSize);
        assertNotNull(view.extract(keyA, 64, false));
    }

    @Test
    void flowCycleOrder() {
        assertEquals(ConnectorState.Flow.BOTH, ConnectorState.Flow.of("unknown"));
        assertEquals(ConnectorState.Flow.IMPORT, ConnectorState.Flow.BOTH.next());
        assertEquals(ConnectorState.Flow.EXPORT, ConnectorState.Flow.IMPORT.next());
        assertEquals(ConnectorState.Flow.BOTH, ConnectorState.Flow.EXPORT.next());
        assertEquals(ConnectorState.Flow.IMPORT, ConnectorState.Flow.of("import"));
        assertEquals(ConnectorState.Flow.EXPORT, ConnectorState.Flow.of("export"));
        assertFalse(ConnectorState.Flow.IMPORT.writes());
        assertFalse(ConnectorState.Flow.EXPORT.reads());
    }

    @Test
    void filterRulesOnTheConnectorAndFilterHides() {
        FakeSidedInventory target = new FakeSidedInventory(4);
        target.put(0, TestItems.stack(itemA, 10));
        target.put(1, TestItems.stack(itemB, 20));
        FakeStorageWorld world = new FakeStorageWorld();
        world.tile(0, 0, 0, target);
        TileEntityCable host = world.putCable(-1, 0, 0, true);
        ConnectorState state = new ConnectorState(new ItemFilter(27, TestItems.lookup(), TestItems.oreLookup()));
        host.addPart(ForgeDirection.EAST.ordinal(), state);
        NetworkView view = NetworkScanner.scan(world, -1, 0, 0);
        ItemKey keyA = ItemKey.of(TestItems.stack(itemA, 1));
        ItemKey keyB = ItemKey.of(TestItems.stack(itemB, 1));

        state.filter()
            .set(0, "i:" + TestItems.id(itemA));
        assertFalse(state.filterReads());
        assertEquals(Long.valueOf(10L), view.count(keyA));
        assertEquals(Long.valueOf(20L), view.count(keyB));
        assertEquals(
            2,
            view.list()
                .size());

        state.setFilterReads(true);
        assertEquals(Long.valueOf(10L), view.count(keyA));
        assertEquals(0L, view.count(keyB));
        assertEquals(
            1,
            view.list()
                .size());
        assertNull(view.extract(keyB, 5, false));
        assertEquals(20, target.getStackInSlot(1).stackSize);
        assertNotNull(view.extract(keyA, 5, false));

        ItemStack rejected = view.insert(TestItems.stack(itemB, 3), false);
        assertNotNull(rejected);
        assertEquals(3, rejected.stackSize);
        assertNull(view.insert(TestItems.stack(itemA, 3), false));
        assertEquals(8, target.getStackInSlot(0).stackSize);

        state.setFilterReads(false);
        assertEquals(
            2,
            view.list()
                .size());
        assertEquals(Long.valueOf(20L), view.count(keyB));

        state.filter()
            .set(1, "!" + "i:" + TestItems.id(itemA));
        ItemStack excluded = view.insert(TestItems.stack(itemA, 2), false);
        assertNotNull(excluded);
        assertEquals(2, excluded.stackSize);
        assertEquals(8, target.getStackInSlot(0).stackSize);

        state.filter()
            .set(0, null);
        state.filter()
            .set(1, null);
        state.filter()
            .setBlacklist(true);
        state.filter()
            .set(0, "i:" + TestItems.id(itemB));
        assertNotNull(view.insert(TestItems.stack(itemB, 2), false));
        assertNull(view.insert(TestItems.stack(itemA, 2), false));
        assertEquals(10, target.getStackInSlot(0).stackSize);
        state.setFilterReads(true);
        assertEquals(
            1,
            view.list()
                .size());
        assertEquals(Long.valueOf(10L), view.count(keyA));
        assertEquals(0L, view.count(keyB));
    }

    @Test
    void connectorStateDefaultsAndClamping() {
        ConnectorState state = new ConnectorState();
        assertEquals(ConnectorState.Flow.BOTH, state.flow());
        assertEquals(0, state.priority());
        assertEquals(0, state.extractPriority());
        assertFalse(state.hasOwnExtractPriority());
        assertFalse(state.filterReads());
        assertFalse(state.hidesFiltered());
        assertEquals(ConnectorState.NORTH, state.facing());
        assertEquals(
            27,
            state.filter()
                .size());
        state.setPriority(5000);
        assertEquals(999, state.priority());
        state.setPriority(-5000);
        assertEquals(-999, state.priority());
        state.setExtractPriority(-5000);
        assertEquals(-999, state.extractPriority());
        assertTrue(state.hasOwnExtractPriority());
        state.setExtractPriority(5000);
        assertEquals(999, state.extractPriority());
        state.setPriority(7);
        state.clearExtractPriority();
        assertEquals(7, state.extractPriority());
        assertFalse(state.hasOwnExtractPriority());
        state.setFacing(99);
        assertEquals(ConnectorState.NORTH, state.facing());
        state.setFacing(ForgeDirection.EAST.ordinal());
        assertEquals(ForgeDirection.EAST.ordinal(), state.facing());
        state.filter()
            .set(0, "i:x");
        state.setFilterReads(true);
        assertTrue(state.hidesFiltered());
        ConnectorState copy = state.copy();
        copy.setFlow(ConnectorState.Flow.IMPORT);
        copy.setPriority(11);
        copy.filter()
            .set(1, "i:y");
        assertEquals(ConnectorState.Flow.BOTH, state.flow());
        assertEquals(7, state.priority());
        assertNull(
            state.filter()
                .entry(1));
        assertEquals(ForgeDirection.EAST.ordinal(), copy.facing());
    }

    @Test
    void outputHasNoStaleContentsWhenItemsMoveDirectlyInTheChest() {
        TileEntityChest chest = new TileEntityChest();
        FakeStorageWorld world = new FakeStorageWorld().chest(0, 0, 0, 0, chest);
        world.putConnector(-1, 0, 0, ForgeDirection.EAST.ordinal());
        NetworkView view = NetworkScanner.scan(world, -1, 0, 0);
        ItemKey keyA = ItemKey.of(TestItems.stack(itemA, 1));
        ItemKey keyB = ItemKey.of(TestItems.stack(itemB, 1));

        assertTrue(
            view.list()
                .isEmpty());
        chest.setInventorySlotContents(0, TestItems.stack(itemA, 4));
        assertEquals(Long.valueOf(4L), view.count(keyA));
        chest.setInventorySlotContents(0, null);
        chest.setInventorySlotContents(1, TestItems.stack(itemB, 6));
        Map<ItemKey, Long> items = view.list();
        assertEquals(1, items.size());
        assertEquals(Long.valueOf(6L), items.get(keyB));
        assertNull(items.get(keyA));
    }
}
