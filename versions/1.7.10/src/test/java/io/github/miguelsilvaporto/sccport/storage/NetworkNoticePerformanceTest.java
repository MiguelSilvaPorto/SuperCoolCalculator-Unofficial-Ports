package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

/** Counted reads and times for the notice, idle, pipe and discovery goals. */
class NetworkNoticePerformanceTest {

    private static String ms(long nanos) {
        return String.format(Locale.ROOT, "%.3f", Double.valueOf(nanos / 1_000_000.0D));
    }

    private static long logsIn(NetworkView view, SpreadChestFixture fixture) {
        Long value = view.list()
            .get(ItemKey.of(new ItemStack(fixture.log, 1)));
        return value == null ? 0L : value.longValue();
    }

    @Test
    void idleNoticePipeAndAllChangedReadsAt128512And2000Chests() {
        int[] chestCounts = { 128, 512, 2000 };
        for (int chests : chestCounts) {
            SpreadChestFixture fixture = SpreadChestFixture.logsAndKindsToPlanks(chests, chests);
            NetworkView view = fixture.view;
            ItemKey logKey = ItemKey.of(new ItemStack(fixture.log, 1));

            // Idle: one tick each, both without and with an open window.
            view.windowOpened("terminal");
            SpreadChestFixture.CountingChest.resetCounters();
            long idleStart = System.nanoTime();
            for (int tick = 1; tick <= 100; tick++) {
                view.advanceRefresh(tick);
                view.list();
            }
            long idleNanos = System.nanoTime() - idleStart;
            long idleReads = SpreadChestFixture.CountingChest.reads;
            System.out.println(
                "NOTICE idle chests=" + chests
                    + " ticks=100 reads="
                    + idleReads
                    + " msPerTick="
                    + ms(idleNanos / 100L));
            assertTrue(idleReads > 0L, "the demand round reads the stock");
            assertTrue(
                idleReads <= 100L * NetworkView.DEMAND_SLOT_BUDGET,
                "the demand round reads a bounded share per tick: " + idleReads);
            assertEquals(
                Long.valueOf(10L * chests),
                view.list()
                    .get(logKey));

            // One chest changed: the next tick reads only that chest.
            SpreadChestFixture.ExternalChest changedSpot = fixture.spots.get(fixture.spots.size() - 1);
            changedSpot.chest.setInventorySlotContents(20, new ItemStack(fixture.log, 5));
            view.noticeAt(changedSpot.x, 0, changedSpot.z);
            SpreadChestFixture.CountingChest.resetCounters();
            long oneStart = System.nanoTime();
            view.advanceRefresh(101L);
            long oneNanos = System.nanoTime() - oneStart;
            long oneReads = SpreadChestFixture.CountingChest.reads;
            long seenAfterOne = logsIn(view, fixture);
            System.out.println(
                "NOTICE one chests=" + chests
                    + " reads="
                    + oneReads
                    + " ms="
                    + ms(oneNanos)
                    + " seen="
                    + (seenAfterOne == 10L * chests - 5L));
            assertEquals(10L * chests - 5L, seenAfterOne, "one changed chest is seen in the next tick");
            assertTrue(oneReads <= 27L, "only the changed chest was read: " + oneReads);

            // A pipe that changes one chest every tick.
            SpreadChestFixture.CountingChest.resetCounters();
            long pipeStart = System.nanoTime();
            long maxPipeReads = 0L;
            long maxPipeNanos = 0L;
            for (int round = 0; round < 20; round++) {
                SpreadChestFixture.ExternalChest spot = fixture.spots.get(round % chests);
                spot.chest.setInventorySlotContents(20, new ItemStack(fixture.log, 4));
                view.noticeAt(spot.x, 0, spot.z);
                long tickStart = System.nanoTime();
                view.advanceRefresh(102L + round);
                long tickNanos = System.nanoTime() - tickStart;
                maxPipeNanos = Math.max(maxPipeNanos, tickNanos);
                maxPipeReads = Math.max(maxPipeReads, SpreadChestFixture.CountingChest.reads);
                SpreadChestFixture.CountingChest.resetCounters();
            }
            long pipeNanos = System.nanoTime() - pipeStart;
            System.out.println(
                "NOTICE pipe chests=" + chests
                    + " ticks=20 maxReadsPerTick="
                    + maxPipeReads
                    + " maxTickMs="
                    + ms(maxPipeNanos)
                    + " totalMs="
                    + ms(pipeNanos));
            assertTrue(maxPipeReads <= 27L, "the pipe reads only the one chest: " + maxPipeReads);
            assertEquals(10L * chests - 5L - 6L * 20L, logsIn(view, fixture));

            // All chests changed in one tick.
            for (SpreadChestFixture.ExternalChest spot : fixture.spots) {
                spot.chest.setInventorySlotContents(20, new ItemStack(fixture.log, 5));
            }
            for (SpreadChestFixture.ExternalChest spot : fixture.spots) {
                view.noticeAt(spot.x, 0, spot.z);
            }
            SpreadChestFixture.CountingChest.resetCounters();
            int ticks = 0;
            long maxAllNanos = 0L;
            long allStart = System.nanoTime();
            long seenAll = 0L;
            while (ticks < 500) {
                ticks++;
                long tickStart = System.nanoTime();
                view.advanceRefresh(1000L + ticks);
                seenAll = logsIn(view, fixture);
                maxAllNanos = Math.max(maxAllNanos, System.nanoTime() - tickStart);
                if (seenAll == 5L * chests) {
                    break;
                }
            }
            long allNanos = System.nanoTime() - allStart;
            System.out.println(
                "NOTICE all changed chests=" + chests
                    + " ticks="
                    + ticks
                    + " reads="
                    + SpreadChestFixture.CountingChest.reads
                    + " maxTickMs="
                    + ms(maxAllNanos)
                    + " totalMs="
                    + ms(allNanos));
            assertEquals(5L * chests, logsIn(view, fixture));
            if (chests == 128) {
                assertTrue(ticks <= 2, "all 128 changed are seen within two ticks: " + ticks);
            }
        }
    }

    @Test
    void silentStoragesStayBoundedIdleAndReachAHandChangeWhileOpenAt128512And2000Chests() {
        int[] chestCounts = { 128, 512, 2000 };
        for (int chests : chestCounts) {
            Item item = new Item().setMaxStackSize(64);
            ItemKey key = ItemKey.of(new ItemStack(item, 1));
            List<SilentStorageScheduleTest.SilentTile> tiles = new ArrayList<SilentStorageScheduleTest.SilentTile>();
            FakeStorageWorld world = new FakeStorageWorld();
            world.cable(0, 0, 0);
            for (int i = 0; i < chests; i++) {
                if (i > 0) {
                    world.cable(i, 0, 0);
                }
                world.putConnector(i, 0, 1, 3);
                SilentStorageScheduleTest.SilentTile tile = new SilentStorageScheduleTest.SilentTile(27);
                tile.put(0, new ItemStack(item, 5));
                world.tile(i, 0, 2, tile);
                tiles.add(tile);
            }
            NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
            assertEquals(
                Long.valueOf(5L * chests),
                view.list()
                    .get(key));
            for (SilentStorageScheduleTest.SilentTile tile : tiles) {
                tile.reads = 0L;
            }
            long idleStart = System.nanoTime();
            for (int tick = 1; tick <= 100; tick++) {
                view.advanceRefresh(tick);
                view.list();
            }
            long idleNanos = System.nanoTime() - idleStart;
            long idleReads = totalReads(tiles);
            System.out.println(
                "SILENT idle chests=" + chests
                    + " ticks=100 reads="
                    + idleReads
                    + " msPerTick="
                    + ms(idleNanos / 100L));
            assertTrue(idleReads > 0L, "the idle rounds read the silent storages");
            assertTrue(
                idleReads <= 100L * NetworkView.IDLE_SLOT_BUDGET,
                "idle silent reads stay within the cheap budget: " + idleReads);

            SilentStorageScheduleTest.SilentTile last = tiles.get(chests - 1);
            for (SilentStorageScheduleTest.SilentTile tile : tiles) {
                tile.reads = 0L;
            }
            last.put(0, new ItemStack(item, 9));
            view.windowOpened("terminal");
            int ticksToSee = 0;
            long maxWait = (chests * 27L + NetworkView.DEMAND_SLOT_BUDGET - 1L) / NetworkView.DEMAND_SLOT_BUDGET + 12L;
            while (ticksToSee < maxWait) {
                ticksToSee++;
                view.advanceRefresh(100L + ticksToSee);
                Long count = view.list()
                    .get(key);
                if (count != null && count.longValue() == 5L * chests + 4L) {
                    break;
                }
            }
            System.out.println(
                "SILENT hand change chests=" + chests + " ticks=" + ticksToSee + " reads=" + totalReads(tiles));
            assertEquals(
                Long.valueOf(5L * chests + 4L),
                view.list()
                    .get(key));
            if (chests == 128) {
                assertTrue(ticksToSee <= 20, "a silent change at 128 chests is seen within one second: " + ticksToSee);
            }
        }
    }

    private static long totalReads(List<SilentStorageScheduleTest.SilentTile> tiles) {
        long reads = 0L;
        for (SilentStorageScheduleTest.SilentTile tile : tiles) {
            reads += tile.reads;
        }
        return reads;
    }

    @Test
    void discoveryAt128512And2000ChestsStaysWithinASmallTickShare() {
        int[] chestCounts = { 128, 512, 2000 };
        for (int chests : chestCounts) {
            SpreadChestFixture fixture = SpreadChestFixture.closedLogsAndKindsToPlanks(chests, chests);
            NetworkView view = fixture.view;
            SpreadChestFixture.CountingChest.resetCounters();
            int ticks = 1;
            long start = System.nanoTime();
            view.advanceRefresh(0L);
            long maxTickNanos = System.nanoTime() - start;
            long firstTickNanos = maxTickNanos;
            long maxAfterFirstNanos = 0L;
            while (view.isDiscovering() && ticks < 1000) {
                long tickStart = System.nanoTime();
                view.advanceRefresh(ticks);
                long tickNanos = System.nanoTime() - tickStart;
                maxAfterFirstNanos = Math.max(maxAfterFirstNanos, tickNanos);
                maxTickNanos = Math.max(maxTickNanos, tickNanos);
                ticks++;
            }
            long totalNanos = System.nanoTime() - start;
            long reads = SpreadChestFixture.CountingChest.reads;
            System.out.println(
                "DISCOVERY chests=" + chests
                    + " slots="
                    + fixture.totalSlots()
                    + " ticks="
                    + ticks
                    + " reads="
                    + reads
                    + " totalMs="
                    + ms(totalNanos)
                    + " maxTickMs="
                    + ms(maxTickNanos)
                    + " firstTickMs="
                    + ms(firstTickNanos)
                    + " maxAfterFirstMs="
                    + ms(maxAfterFirstNanos));
            assertFalse(view.isDiscovering());
            ItemKey logKey = ItemKey.of(new ItemStack(fixture.log, 1));
            assertEquals(
                Long.valueOf(10L * chests),
                view.list()
                    .get(logKey));
            assertTrue(maxTickNanos < 50_000_000L, "no discovery tick is huge: " + ms(maxTickNanos) + " ms");
            if (chests == 2000) {
                assertTrue(maxTickNanos <= 5_000_000L, "2000 chests discovery tick " + ms(maxTickNanos) + " ms");
            }
        }
    }
}
