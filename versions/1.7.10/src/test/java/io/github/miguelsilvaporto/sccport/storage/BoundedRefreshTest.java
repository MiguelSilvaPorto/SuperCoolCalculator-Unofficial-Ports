package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.SilentStorageScheduleTest.SilentTile;

/** A storage that once announced a change, or never announces one, is still read within bounds. */
class BoundedRefreshTest {

    private static int finishDiscovery(NetworkView view, int tick) {
        view.advanceRefresh(tick);
        while (view.isDiscovering() && tick < 1000) {
            tick++;
            view.advanceRefresh(tick);
        }
        assertFalse(view.isDiscovering(), "discovery finished");
        return tick;
    }

    @Test
    void aStorageThatOnceAnnouncedAChangeIsReadWithinASecondWhileAWindowIsOpen() {
        SpreadChestFixture fixture = SpreadChestFixture.closedLogsToPlanks(128);
        NetworkView view = fixture.view;
        int tick = finishDiscovery(view, 0);
        view.windowOpened("terminal");
        ItemKey logKey = ItemKey.of(new ItemStack(fixture.log, 1));

        SpreadChestFixture.ExternalChest changed = fixture.spots.get(10);
        changed.chest.setInventorySlotContents(20, new ItemStack(fixture.log, 5));
        view.noticeAt(changed.x, 0, changed.z);
        tick++;
        view.advanceRefresh(tick);
        assertEquals(
            Long.valueOf(1275L),
            view.list()
                .get(logKey),
            "the announced change was read");

        // The storage then changes in place without a notice, as hoppers and pipes do.
        changed.chest.setInventorySlotContents(20, new ItemStack(fixture.log, 2));
        for (SpreadChestFixture.ExternalChest spot : fixture.spots) {
            spot.chest.ownReads = 0L;
        }
        for (int waited = 0; waited < 20; waited++) {
            tick++;
            view.advanceRefresh(tick);
        }
        assertEquals(
            Long.valueOf(1272L),
            view.list()
                .get(logKey),
            "the in-place change was seen within one second");
        for (SpreadChestFixture.ExternalChest spot : fixture.spots) {
            assertTrue(spot.chest.ownReads > 0L, "every storage was read within one second while a window was open");
        }
    }

    @Test
    void withoutADemandEveryStorageIsStillReadByTheCheapIdleRound() {
        SpreadChestFixture fixture = SpreadChestFixture.closedLogsToPlanks(128);
        NetworkView view = fixture.view;
        int tick = finishDiscovery(view, 0);
        for (SpreadChestFixture.ExternalChest spot : fixture.spots) {
            spot.chest.ownReads = 0L;
        }

        long maxReadsInATick = 0L;
        for (int i = 0; i < 120; i++) {
            SpreadChestFixture.CountingChest.resetCounters();
            tick++;
            view.advanceRefresh(tick);
            maxReadsInATick = Math.max(maxReadsInATick, SpreadChestFixture.CountingChest.reads);
        }
        boolean allRead = true;
        for (SpreadChestFixture.ExternalChest spot : fixture.spots) {
            if (spot.chest.ownReads <= 0L) {
                allRead = false;
                break;
            }
        }
        assertTrue(allRead, "the idle round reached every storage within 120 ticks");
        assertTrue(maxReadsInATick <= 64L, "idle read share per tick: " + maxReadsInATick);
    }

    @Test
    void aSilentStorageUnchangedForLongStillSeesAHandChangeWithinASecondWithAWindowOpen() {
        Item item = new Item().setMaxStackSize(64);
        FakeStorageWorld world = new FakeStorageWorld();
        List<SilentTile> tiles = new ArrayList<SilentTile>();
        for (int i = 0; i < 128; i++) {
            world.cable(i, 0, 0);
            world.putConnector(i, 0, 1, 3);
            SilentTile tile = new SilentTile(27);
            tile.put(0, new ItemStack(item, 5));
            world.tile(i, 0, 2, tile);
            tiles.add(tile);
        }
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        assertEquals(
            128,
            view.storages()
                .size());
        int tick = finishDiscovery(view, 0);
        view.windowOpened("terminal");
        for (int i = 0; i < 1000; i++) {
            tick++;
            view.advanceRefresh(tick);
        }
        ItemKey key = ItemKey.of(new ItemStack(item, 1));
        assertEquals(
            Long.valueOf(640L),
            view.list()
                .get(key));
        for (SilentTile tile : tiles) {
            tile.reads = 0L;
        }

        // Put something into the drawer/barrel by hand: no markDirty and no notice.
        SilentTile changed = tiles.get(64);
        changed.put(0, new ItemStack(item, 9));
        for (int waited = 0; waited < 20; waited++) {
            tick++;
            view.advanceRefresh(tick);
        }
        assertEquals(
            Long.valueOf(644L),
            view.list()
                .get(key),
            "the silent storage was read within one second");
        for (SilentTile tile : tiles) {
            assertTrue(tile.reads > 0L, "every silent storage was read within one second while a window was open");
        }
    }
}
