package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityChest;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.storage.FakeSpecialInventories.SimpleInventory;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;
import io.github.miguelsilvaporto.sccport.vault.TileEntityItemVault;

/** Notices during rebuilds, across dimensions, while unloading and from our own failing insert. */
class NoticeEdgeTest {

    private static final class CallbackInventory extends SimpleInventory {

        final NetworkView[] view = new NetworkView[1];
        final Item item;
        final int x;
        final int z;
        boolean armed;

        CallbackInventory(Item item, int count, int x, int z) {
            super(27, 64);
            this.item = item;
            this.x = x;
            this.z = z;
            put(0, new ItemStack(item, count));
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            ItemStack old = super.getStackInSlot(slot);
            if (armed && slot == 0) {
                armed = false;
                put(0, new ItemStack(item, 9));
                if (view[0] != null) {
                    view[0].noticeAt(x, 0, z);
                }
            }
            return old;
        }
    }

    private static final class ThrowAfterWriteChest extends TileEntityChest {

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            super.setInventorySlotContents(slot, stack);
            throw new IllegalStateException("setter failed after writing");
        }
    }

    private static final class UnloadingStorageWorld extends FakeStorageWorld {

        boolean unloading;

        @Override
        public Integer getChestType(int x, int y, int z) {
            if (unloading) {
                throw new IllegalStateException("chunk is unloading");
            }
            return super.getChestType(x, y, z);
        }

        @Override
        public net.minecraft.tileentity.TileEntity getTileEntity(int x, int y, int z) {
            if (unloading) {
                return null;
            }
            return super.getTileEntity(x, y, z);
        }
    }

    private static FakeStorageWorld chain(FakeStorageWorld world, Item item, int count, CallbackInventory callback) {
        for (int i = 0; i < count; i++) {
            world.cable(i, 0, 0);
            world.putConnector(i, 0, 1, 3);
            if (callback != null && i == count - 1) {
                world.tile(i, 0, 2, callback);
            } else {
                SilentStorageScheduleTest.SilentTile tile = new SilentStorageScheduleTest.SilentTile(27);
                tile.put(0, new ItemStack(item, 5));
                world.tile(i, 0, 2, tile);
            }
        }
        return world;
    }

    @BeforeEach
    @AfterEach
    void clear() {
        NetworkCache.clear();
    }

    @Test
    void aNoticeArrivingWhileTheSnapshotIsBuiltIsNotLost() {
        Item item = new Item().setMaxStackSize(64);
        CallbackInventory callback = new CallbackInventory(item, 5, 127, 2);
        NetworkView view = NetworkScanner.scan(chain(new FakeStorageWorld(), item, 128, callback), 0, 0, 0);
        callback.view[0] = view;
        callback.armed = true;
        ItemKey key = ItemKey.of(new ItemStack(item, 1));

        assertEquals(
            Long.valueOf(640L),
            view.list()
                .get(key));
        assertTrue(view.isRefreshing(), "a notice during the snapshot build stays pending");
        view.advanceRefresh(1L);
        assertEquals(
            Long.valueOf(644L),
            view.list()
                .get(key),
            "the pending notice was read on the next tick");
    }

    @Test
    void aNoticeArrivingWhileTheViewIsRestructuredIsNotLost() {
        Item item = new Item().setMaxStackSize(64);
        ItemKey key = ItemKey.of(new ItemStack(item, 1));
        FakeStorageWorld world = new FakeStorageWorld();
        for (int i = 0; i < 127; i++) {
            world.cable(i, 0, 0);
            world.putConnector(i, 0, 1, 3);
            SilentStorageScheduleTest.SilentTile tile = new SilentStorageScheduleTest.SilentTile(27);
            tile.put(0, new ItemStack(item, 5));
            world.tile(i, 0, 2, tile);
        }
        world.cable(127, 0, 0);
        world.putConnector(127, 0, 1, 3);
        TileEntityItemVault vault = new TileEntityItemVault(StorageTier.SINGULARITY);
        vault.insertKey(key, 5L, false);
        world.tile(127, 0, 2, vault);
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        assertEquals(
            Long.valueOf(640L),
            view.list()
                .get(key));

        CallbackInventory callback = new CallbackInventory(item, 5, 127, 2);
        callback.view[0] = view;
        callback.armed = true;
        world.tile(127, 0, 2, callback);
        view.noticeAt(127, 0, 2);
        view.advanceRefresh(1L);
        assertTrue(view.isRefreshing(), "the notice during restructuring stays pending");
        view.advanceRefresh(2L);
        assertEquals(
            Long.valueOf(644L),
            view.list()
                .get(key),
            "the notice was read after restructuring");
    }

    @Test
    void aNoticeInAnotherDimensionAtTheSameCoordinatesStaysThere() {
        Item item = new Item().setMaxStackSize(64);
        NoticeNetworkTest.NoticeWorld firstWorld = chestWorld(item, 5);
        NoticeNetworkTest.NoticeWorld secondWorld = chestWorld(item, 7);
        NetworkView first = NetworkCache.view(firstWorld, 1, 0, 0);
        NetworkView second = NetworkCache.view(secondWorld, 1, 0, 0);
        ItemKey key = ItemKey.of(new ItemStack(item, 1));
        assertEquals(
            Long.valueOf(5L),
            first.list()
                .get(key));
        assertEquals(
            Long.valueOf(7L),
            second.list()
                .get(key));

        ((TileEntityChest) secondWorld.getTileEntity(2, 0, 0)).setInventorySlotContents(0, new ItemStack(item, 9));
        assertTrue(second.isRefreshing(), "the second dimension heard its notice");
        assertFalse(first.isRefreshing(), "the first dimension did not hear it");
        second.advanceRefresh(1L);
        assertEquals(
            Long.valueOf(9L),
            second.list()
                .get(key));
        assertEquals(
            Long.valueOf(5L),
            first.list()
                .get(key),
            "the first dimension stock is unchanged");
    }

    private static NoticeNetworkTest.NoticeWorld chestWorld(Item item, int count) {
        NoticeNetworkTest.NoticeWorld world = NoticeNetworkTest.NoticeWorld.create();
        TileEntityCable cable = new TileEntityCable(true);
        cable.addPart(5, new ConnectorState());
        world.put(1, 0, 0, new BlockCable(), BlockCable.META_CABLE, cable);
        TileEntityChest chest = new TileEntityChest();
        chest.setInventorySlotContents(0, new ItemStack(item, count));
        world.put(2, 0, 0, new NoticeNetworkTest.TestChestBlock(), 0, chest);
        return world;
    }

    @Test
    void aNoticeForAViewThatWasThrownAwayDoesNotStrandTheHeldView() {
        Item item = new Item().setMaxStackSize(64);
        NoticeNetworkTest.NoticeWorld world = chestWorld(item, 5);
        NetworkView old = NetworkCache.view(world, 1, 0, 0);
        ItemKey key = ItemKey.of(new ItemStack(item, 1));
        assertEquals(
            Long.valueOf(5L),
            old.list()
                .get(key));
        old.windowOpened("terminal");
        NetworkCache.invalidate(world);

        ((TileEntityChest) world.getTileEntity(2, 0, 0)).setInventorySlotContents(0, new ItemStack(item, 9));
        for (int tick = 1; tick <= 20; tick++) {
            old.advanceRefresh(tick);
        }
        assertEquals(
            Long.valueOf(9L),
            old.list()
                .get(key),
            "the held view still reaches its stock in one second");
    }

    @Test
    void aNoticeFromAChunkThatIsJustUnloadingClearsTheStockWithoutReadingIt() {
        Item item = new Item().setMaxStackSize(64);
        UnloadingStorageWorld world = new UnloadingStorageWorld();
        world.cable(0, 0, 0);
        world.putConnector(1, 0, 0, 5);
        NoticeNetworkTest.CountingChest chest = new NoticeNetworkTest.CountingChest();
        chest.setInventorySlotContents(0, new ItemStack(item, 5));
        world.chest(2, 0, 0, 0, chest);
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        ItemKey key = ItemKey.of(new ItemStack(item, 1));
        assertEquals(
            Long.valueOf(5L),
            view.list()
                .get(key));

        world.unloading = true;
        chest.reads = 0L;
        view.noticeAt(2, 0, 0);
        view.advanceRefresh(1L);
        assertTrue(
            view.list()
                .isEmpty(),
            "the unloading storage leaves the stock");
        assertEquals(0L, chest.reads, "an unloading chunk is not read");
    }

    @Test
    void thousandsOfNoticesInOneTickStayBoundedAndAreAllSeen() {
        Item item = new Item().setMaxStackSize(64);
        FakeStorageWorld world = new FakeStorageWorld();
        java.util.List<SilentStorageScheduleTest.SilentTile> tiles = new java.util.ArrayList<SilentStorageScheduleTest.SilentTile>();
        for (int i = 0; i < 128; i++) {
            world.cable(i, 0, 0);
            world.putConnector(i, 0, 1, 3);
            SilentStorageScheduleTest.SilentTile tile = new SilentStorageScheduleTest.SilentTile(27);
            tile.put(0, new ItemStack(item, 5));
            world.tile(i, 0, 2, tile);
            tiles.add(tile);
        }
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        ItemKey key = ItemKey.of(new ItemStack(item, 1));
        assertEquals(
            Long.valueOf(640L),
            view.list()
                .get(key));
        for (SilentStorageScheduleTest.SilentTile tile : tiles) {
            tile.reads = 0L;
            tile.put(0, new ItemStack(item, 9));
        }
        for (int round = 0; round < 80; round++) {
            for (int i = 0; i < 128; i++) {
                view.noticeAt(i, 0, 2);
            }
        }
        long readsAfterNotices = 0L;
        for (SilentStorageScheduleTest.SilentTile tile : tiles) {
            readsAfterNotices += tile.reads;
        }
        assertEquals(0L, readsAfterNotices, "notices themselves read no slots");
        view.advanceRefresh(1L);
        long firstTickReads = 0L;
        for (SilentStorageScheduleTest.SilentTile tile : tiles) {
            firstTickReads += tile.reads;
        }
        assertTrue(firstTickReads <= 2048L, "one notice turn is bounded: " + firstTickReads);
        int ticks = 0;
        while (view.list()
            .get(key)
            .longValue() != 1152L && ticks < 20) {
            ticks++;
            view.advanceRefresh(1L + ticks);
        }
        assertEquals(
            Long.valueOf(1152L),
            view.list()
                .get(key),
            "all notices were seen");
    }

    @Test
    void aNoticeFromInsideOurOwnThrowingInsertIsHandledAndLosesNothing() {
        Item item = new Item().setMaxStackSize(64);
        ThrowAfterWriteChest chest = new ThrowAfterWriteChest();
        NoticeNetworkTest.NoticeWorld world = NoticeNetworkTest.NoticeWorld.create();
        TileEntityCable cable = new TileEntityCable(true);
        cable.addPart(5, new ConnectorState());
        world.put(1, 0, 0, new BlockCable(), BlockCable.META_CABLE, cable);
        world.put(2, 0, 0, new NoticeNetworkTest.TestChestBlock(), 0, chest);
        NetworkView view = NetworkCache.view(world, 1, 0, 0);
        ItemKey key = ItemKey.of(new ItemStack(item, 1));
        assertTrue(
            view.list()
                .isEmpty());

        ItemStack remainder = view.insert(new ItemStack(item, 10), false);
        assertNull(remainder, "the setter wrote before throwing, so all ten arrived");
        assertTrue(view.isRefreshing(), "the notice from the setter is pending");
        assertEquals(Long.valueOf(10L), view.count(key));
        view.advanceRefresh(1L);
        assertEquals(Long.valueOf(10L), view.count(key));
        assertEquals(10, chest.getStackInSlot(0).stackSize, "no item was lost or doubled");
    }
}
