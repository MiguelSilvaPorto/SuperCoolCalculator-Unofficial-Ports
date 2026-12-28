package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeSharedTile;
import io.github.miguelsilvaporto.sccport.storage.FakeSpecialInventories.MergeElsewhereInventory;
import io.github.miguelsilvaporto.sccport.storage.FakeSpecialInventories.NoOpSlotInventory;
import io.github.miguelsilvaporto.sccport.storage.FakeSpecialInventories.ThrowAfterWriteInventory;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;
import io.github.miguelsilvaporto.sccport.vault.TileEntityItemVault;

/** Edge cases of the indexed fast path: stale slots, foreign setters, shared chests and filters. */
class SpreadChestFastPathTest {

    private static NetworkView oneInventory(TileEntity inventory) {
        FakeStorageWorld world = new FakeStorageWorld();
        world.cable(0, 0, 0);
        world.putConnector(1, 0, 0, 5);
        world.tile(2, 0, 0, inventory);
        return NetworkScanner.scan(world, 0, 0, 0);
    }

    @Test
    void movedSlotWithoutNoticeIsFoundByTheSameTake() {
        Item item = TestItems.item(64);
        ItemKey key = ItemKey.of(TestItems.stack(item, 1));
        TileEntityChest chest = new TileEntityChest();
        chest.setInventorySlotContents(0, TestItems.stack(item, 10));
        NetworkView view = oneInventory(chest);
        assertEquals(
            Long.valueOf(10L),
            view.list()
                .get(key));

        ItemStack moved = chest.getStackInSlot(0);
        chest.setInventorySlotContents(0, null);
        chest.setInventorySlotContents(5, moved);

        ItemStack got = view.extract(key, 10, false);
        assertNotNull(got, "the visible stack moved to another slot must still be takeable");
        assertEquals(10, got.stackSize);
        assertNull(chest.getStackInSlot(5));
        assertEquals(0L, view.count(key));
    }

    @Test
    void changedSlotBetweenPlanAndTakeReReadsOnlyThatChest() {
        SpreadChestFixture fixture = SpreadChestFixture.logsToPlanks(128);
        ItemKey logKey = ItemKey.of(new ItemStack(fixture.log, 1));
        ConnectorRef first = fixture.view.takeOrder()
            .get(0);
        SpreadChestFixture.ExternalChest affected = null;
        for (SpreadChestFixture.ExternalChest spot : fixture.spots) {
            if (spot.x == first.targetX() && spot.z == first.targetZ()) {
                affected = spot;
                break;
            }
        }
        assertNotNull(affected, "the first take connector points at a fixture chest");
        affected.chest.setInventorySlotContents(20, new ItemStack(fixture.log, 4));

        SpreadChestFixture.CountingChest.resetCounters();
        int refreshesBefore = fixture.view.refreshCalls();
        ItemStack got = fixture.view.extract(logKey, 10, false);
        long reads = SpreadChestFixture.CountingChest.reads;
        int refreshesAfter = fixture.view.refreshCalls();

        assertNotNull(got);
        assertEquals(10, got.stackSize);
        assertNull(affected.chest.getStackInSlot(20), "the changed slot was taken from live");
        assertEquals(1264, countLogs(fixture));
        assertEquals(refreshesBefore, refreshesAfter, "one chest is re-read, not the network");
        assertTrue(reads < 300L, "only the changed chest and the candidate slots were read: " + reads);
        assertEquals(1264L, fixture.view.count(logKey), "the shared stock was corrected in place");
    }

    private static int countLogs(SpreadChestFixture fixture) {
        int total = 0;
        for (SpreadChestFixture.ExternalChest spot : fixture.spots) {
            for (int slot = 0; slot < spot.chest.getSizeInventory(); slot++) {
                ItemStack stack = spot.chest.getStackInSlot(slot);
                if (stack != null && stack.getItem() == fixture.log) {
                    total += stack.stackSize;
                }
            }
        }
        return total;
    }

    @Test
    void foreignSetterMergingElsewhereIsReconciledWithThatChest() {
        Item item = TestItems.item(64);
        MergeElsewhereInventory inventory = new MergeElsewhereInventory(2, 10, 1);
        inventory.put(0, TestItems.stack(item, 10));
        NetworkView view = oneInventory(inventory);
        ItemKey key = ItemKey.of(TestItems.stack(item, 1));
        assertEquals(
            Long.valueOf(10L),
            view.list()
                .get(key));

        int refreshesBefore = view.refreshCalls();
        ItemStack left = view.insert(TestItems.stack(item, 5), false);

        assertNull(left, "the foreign setter reported the five items as inserted");
        assertEquals(15, inventory.getStackInSlot(0).stackSize, "the setter merged them into slot 0");
        assertNull(inventory.getStackInSlot(1));
        assertEquals(
            refreshesBefore,
            view.refreshCalls(),
            "reconcileWith updated the one chest without a network pass");
        assertEquals(Long.valueOf(15L), Long.valueOf(view.count(key)));
    }

    @Test
    void setterThatDoesNothingIsNotCountedAsAccepted() {
        Item item = TestItems.item(64);
        NoOpSlotInventory inventory = new NoOpSlotInventory(2, 64, 1);
        inventory.put(0, TestItems.stack(item, 60));
        NetworkView view = oneInventory(inventory);
        ItemKey key = ItemKey.of(TestItems.stack(item, 1));
        assertEquals(
            Long.valueOf(60L),
            view.list()
                .get(key));

        int refreshesBefore = view.refreshCalls();
        ItemStack left = view.insert(TestItems.stack(item, 10), false);

        assertNotNull(left);
        assertEquals(6, left.stackSize, "the no-op slot accepted nothing");
        assertEquals(64, inventory.getStackInSlot(0).stackSize);
        assertNull(inventory.getStackInSlot(1));
        assertEquals(refreshesBefore, view.refreshCalls(), "a matching touched slot is updated in place");
        assertEquals(Long.valueOf(64L), Long.valueOf(view.count(key)));
    }

    @Test
    void setterThatThrowsAfterWritingIsReconciledWithoutALoss() {
        Item item = TestItems.item(64);
        ThrowAfterWriteInventory inventory = new ThrowAfterWriteInventory(1, 4);
        NetworkView view = oneInventory(inventory);
        ItemKey key = ItemKey.of(TestItems.stack(item, 1));
        assertTrue(
            view.list()
                .isEmpty());

        int refreshesBefore = view.refreshCalls();
        ItemStack left = view.insert(TestItems.stack(item, 10), false);

        assertNotNull(left);
        assertEquals(6, left.stackSize, "only the four items that really arrived were accepted");
        assertNotNull(inventory.getStackInSlot(0));
        assertEquals(4, inventory.getStackInSlot(0).stackSize);
        assertEquals(refreshesBefore, view.refreshCalls(), "the written slot is read back, not the network");
        assertEquals(Long.valueOf(4L), Long.valueOf(view.count(key)));
    }

    @Test
    void insertIntoAStorageThatChangedToKeyedReconcilesTheSnapshot() {
        Item item = TestItems.item(64);
        ItemKey key = ItemKey.of(TestItems.stack(item, 1));
        TileEntityChest oldChest = new TileEntityChest();
        FakeStorageWorld world = new FakeStorageWorld();
        world.cable(0, 0, 0);
        world.putConnector(1, 0, 0, 5);
        world.chest(2, 0, 0, 0, oldChest);
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        assertTrue(
            view.list()
                .isEmpty());

        TileEntityItemVault vault = new TileEntityItemVault(StorageTier.SINGULARITY);
        world.tile(2, 0, 0, vault);
        long before = view.version();
        ItemStack left = view.insert(TestItems.stack(item, 3), false);

        assertNull(left);
        assertEquals(3L, vault.countKey(key));
        assertTrue(view.version() != before, "the snapshot was corrected after the insert");
        assertEquals(Long.valueOf(3L), Long.valueOf(view.count(key)));
        assertEquals(
            Long.valueOf(3L),
            view.list()
                .get(key));
    }

    @Test
    void twoConnectorsSharingOneBackingStorageStillCountAndChangeOnce() {
        Item item = TestItems.item(64);
        ItemKey key = ItemKey.of(TestItems.stack(item, 1));
        FakeInventory shared = new FakeInventory(3, 64);
        shared.put(0, TestItems.stack(item, 10));
        FakeSharedTile tileA = new FakeSharedTile(shared);
        FakeSharedTile tileB = new FakeSharedTile(shared);
        FakeStorageWorld world = new FakeStorageWorld();
        world.cable(0, 0, 0);
        world.putConnector(1, 0, 0, 5);
        world.putConnector(-1, 0, 0, 4);
        world.tile(2, 0, 0, tileA);
        world.tile(-2, 0, 0, tileB);
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        assertEquals(
            2,
            view.storages()
                .size());
        assertEquals(
            1,
            view.counted()
                .size());
        assertEquals(
            Long.valueOf(10L),
            view.list()
                .get(key));

        ItemStack got = view.extract(key, 4, false);
        assertNotNull(got);
        assertEquals(4, got.stackSize);
        assertEquals(6, shared.getStackInSlot(0).stackSize);
        assertEquals(Long.valueOf(6L), Long.valueOf(view.count(key)));

        assertNull(view.insert(TestItems.stack(item, 10), false));
        assertEquals(16, shared.getStackInSlot(0).stackSize);
        assertEquals(Long.valueOf(16L), Long.valueOf(view.count(key)));
    }

    @Test
    void filteredFastPathNeverOffersOrTouchesHiddenSlots() {
        Item itemA = TestItems.item(64);
        Item itemB = TestItems.item(64);
        TileEntityChest target = new TileEntityChest();
        target.setInventorySlotContents(0, TestItems.stack(itemA, 10));
        target.setInventorySlotContents(1, TestItems.stack(itemB, 20));
        FakeStorageWorld world = new FakeStorageWorld();
        world.chest(0, 0, 0, 0, target);
        TileEntityCable host = world.putCable(-1, 0, 0, true);
        ConnectorState state = new ConnectorState(new ItemFilter(27, TestItems.lookup(), TestItems.oreLookup()));
        host.addPart(ForgeDirection.EAST.ordinal(), state);
        state.filter()
            .set(0, "i:" + TestItems.id(itemA));
        state.setFilterReads(true);
        NetworkView view = NetworkScanner.scan(world, -1, 0, 0);
        ItemKey keyA = ItemKey.of(TestItems.stack(itemA, 1));
        ItemKey keyB = ItemKey.of(TestItems.stack(itemB, 1));
        assertEquals(
            Long.valueOf(10L),
            view.list()
                .get(keyA));
        assertNull(
            view.list()
                .get(keyB));

        int refreshesBefore = view.refreshCalls();
        assertNull(view.extract(keyB, 5, false));
        ItemStack rejected = view.insert(TestItems.stack(itemB, 3), false);
        assertNotNull(rejected);
        assertEquals(3, rejected.stackSize);
        ItemStack extracted = view.extract(keyA, 3, false);
        assertNotNull(extracted);
        assertEquals(3, extracted.stackSize);
        assertNull(view.insert(TestItems.stack(itemA, 3), false));
        assertEquals(10, target.getStackInSlot(0).stackSize);
        assertEquals(20, target.getStackInSlot(1).stackSize);
        assertEquals(refreshesBefore, view.refreshCalls(), "shown slots are updated in place");
        assertEquals(Long.valueOf(10L), Long.valueOf(view.count(keyA)));
        assertEquals(0L, view.count(keyB));
    }

    @Test
    void unloadedChestIsNotReadAndReturnsWhenLoadedAgain() {
        Item item = TestItems.item(64);
        ItemKey key = ItemKey.of(TestItems.stack(item, 1));
        TileEntityChest chest = new TileEntityChest();
        chest.setInventorySlotContents(0, TestItems.stack(item, 7));
        FakeStorageWorld world = new FakeStorageWorld();
        world.cable(0, 0, 0);
        world.putConnector(1, 0, 0, 5);
        world.chest(2, 0, 0, 0, chest);
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        assertEquals(
            Long.valueOf(7L),
            view.list()
                .get(key));

        world.unload(2, 0, 0);
        assertNull(view.extract(key, 3, false));
        assertEquals(0L, view.count(key));

        world.chest(2, 0, 0, 0, chest);
        // The small network refreshes completely in one call.
        assertEquals(Long.valueOf(7L), Long.valueOf(view.count(key)));
        assertEquals(
            Long.valueOf(7L),
            Long.valueOf(
                view.list()
                    .get(key)));
    }
}
