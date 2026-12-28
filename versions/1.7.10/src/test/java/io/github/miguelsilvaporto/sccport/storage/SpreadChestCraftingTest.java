package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.load.WorkLoad;
import io.github.miguelsilvaporto.sccport.terminal.CraftingGridLogic;
import io.github.miguelsilvaporto.sccport.terminal.CraftingGridState;
import io.github.miguelsilvaporto.sccport.terminal.ShiftCraftSession;

/**
 * A shift click with its ingredients spread over many ordinary chests must be cheap: the chests
 * are read only a bounded number of times, the work fits in a tick or two, and a click that has
 * to go on does so on every following tick, also when the network is marked as heavy.
 */
class SpreadChestCraftingTest {

    @BeforeAll
    static void warmUp() {
        // The server is already running when a player clicks; a just-in-time compiler must not
        // be charged to the first measured click.
        WorkLoad.clear();
        WorkLoad.load(null);
        for (int run = 0; run < 2; run++) {
            SpreadChestFixture fixture = SpreadChestFixture.logsToPlanks(128);
            fixture.runUntilDone(100, false, true);
        }
        WorkLoad.clear();
        WorkLoad.load(null);
        SpreadChestFixture.CountingChest.resetCounters();
    }

    @BeforeEach
    @AfterEach
    void resetLimits() {
        WorkLoad.clear();
        WorkLoad.load(null);
        SpreadChestFixture.CountingChest.resetCounters();
    }

    @Test
    void outsideChangeBetweenGroupPlanAndTakeConservesEveryItem() {
        final SpreadChestFixture fixture = SpreadChestFixture.planksToChests(128, 14);
        final long external = 7L;
        final ItemStore mutating = new ItemStore() {

            private boolean mutated;

            @Override
            public java.util.Map<ItemKey, Long> list() {
                return fixture.view.list();
            }

            @Override
            public long count(ItemKey key) {
                return fixture.view.count(key);
            }

            @Override
            public ItemStack insert(ItemStack input, boolean simulate) {
                return fixture.view.insert(input, simulate);
            }

            @Override
            public ItemStack extract(ItemKey key, int amount, boolean simulate) {
                ItemStack result = fixture.view.extract(key, amount, simulate);
                if (simulate && !mutated) {
                    mutated = true;
                    fixture.spots.get(0).chest.setInventorySlotContents(20, new ItemStack(fixture.planks, 7));
                }
                return result;
            }
        };
        ShiftCraftSession session = CraftingGridLogic
            .startShiftCraft(fixture.grid, fixture.finder, fixture.player, fixture.homeless, null);
        int guard = 0;
        while (!session.isDone() && guard++ < 500) {
            session.step(mutating, System.nanoTime() + WorkLoad.slice(WorkLoad.Kind.CRAFTING));
            fixture.view.list();
        }
        assertTrue(session.isDone(), "the click ended");
        long chestPlanks = 0L;
        for (SpreadChestFixture.ExternalChest spot : fixture.spots) {
            for (int slot = 0; slot < spot.chest.getSizeInventory(); slot++) {
                ItemStack stack = spot.chest.getStackInSlot(slot);
                if (stack != null && stack.getItem() == fixture.planks) {
                    chestPlanks += stack.stackSize;
                }
            }
        }
        long gridPlanks = 0L;
        for (int slot = 0; slot < CraftingGridState.SLOTS; slot++) {
            ItemStack stack = fixture.grid.stack(slot);
            if (stack != null && stack.getItem() == fixture.planks) {
                gridPlanks += stack.stackSize;
            }
        }
        long resultChests = fixture.countInPlayer(fixture.resultChest);
        assertEquals(0L, chestPlanks, "the plan and take used every real plank");
        assertEquals(224L, resultChests);
        assertEquals(1L, gridPlanks);
        assertEquals(
            14L * 128L + 8L,
            resultChests * 8L + chestPlanks + gridPlanks + external,
            "nothing was lost or doubled");
        assertEquals(0, fixture.countInPlayer(fixture.planks));
        assertTrue(fixture.homeless.isEmpty());
    }

    @Test
    void shiftClickAfterOutsideChangesTo128ChestsUsesEveryPlankEvenBeforeTheNetworkReadThemAll() {
        assertOutsideChangesAreUsedByShiftClick(128, 6);
    }

    @Test
    void shiftClickAfterOutsideChangesTo512ChestsUsesEveryPlankEvenBeforeTheNetworkReadThemAll() {
        assertOutsideChangesAreUsedByShiftClick(512, 3);
    }

    private static void assertOutsideChangesAreUsedByShiftClick(int chestCount, int partialTurns) {
        SpreadChestFixture fixture = SpreadChestFixture.planksToChests(chestCount, 0);
        ItemStack planks = new ItemStack(fixture.planks, 14);
        for (SpreadChestFixture.ExternalChest spot : fixture.spots) {
            spot.chest.setInventorySlotContents(20, planks.copy());
        }
        for (int turn = 0; turn < partialTurns; turn++) {
            fixture.view.list();
        }
        long seenAtClick = fixture.view.list()
            .get(ItemKey.of(new ItemStack(fixture.planks, 1)));
        long total = 14L * chestCount;
        assertTrue(
            seenAtClick > 0L && seenAtClick < total,
            "the click must happen before the network read everything: " + seenAtClick + " of " + total);
        SpreadChestFixture.TickResult result = fixture.runUntilDone(2000, false, true);
        if (chestCount > 128) {
            assertTrue(result.ticks > 1, "the large pass went on in turns instead of ending the click");
        }
        long expectedCrafts = (total + 8L) / 8L;
        assertEquals(expectedCrafts, fixture.session.craftsDone());
        assertEquals(0, fixture.countInPlayer(fixture.planks));
        assertTrue(fixture.session.isDone());
        long planksLeft = 0L;
        for (SpreadChestFixture.ExternalChest spot : fixture.spots) {
            for (int slot = 0; slot < spot.chest.getSizeInventory(); slot++) {
                ItemStack stack = spot.chest.getStackInSlot(slot);
                if (stack != null && stack.getItem() == fixture.planks) {
                    planksLeft += stack.stackSize;
                }
            }
        }
        assertEquals(0L, planksLeft, "all planks in the chests were used");
        long resultChests = fixture.countInPlayer(fixture.resultChest);
        long gridPlanks = 0L;
        for (int slot = 0; slot < io.github.miguelsilvaporto.sccport.terminal.CraftingGridState.SLOTS; slot++) {
            net.minecraft.item.ItemStack stored = fixture.grid.stack(slot);
            if (stored != null && stored.getItem() == fixture.planks) {
                gridPlanks += stored.stackSize;
            }
        }
        assertEquals(0L, gridPlanks);
        assertEquals(total + 8L, resultChests * 8L + planksLeft + gridPlanks);
        ItemKey plankKey = ItemKey.of(new ItemStack(fixture.planks, 1));
        for (int slot = 0; slot < CraftingGridState.SLOTS; slot++) {
            if (slot == 4) {
                assertEquals(null, fixture.grid.patternKey(slot));
            } else {
                assertEquals(plankKey, fixture.grid.patternKey(slot), "the pattern of slot " + slot + " stays");
            }
        }
        assertEquals(chestCount * SpreadChestFixture.KINDS_PER_CHEST * 5L, countKinds(fixture));
    }

    @Test
    void shiftClickFor2304PlanksFrom128SpreadChestsFinishesInTwoTicksWithFewReads() {
        SpreadChestFixture fixture = SpreadChestFixture.logsToPlanks(128);
        SpreadChestFixture.TickResult result = fixture.runUntilDone(50, false, true);
        long reads = SpreadChestFixture.CountingChest.reads;
        long writes = SpreadChestFixture.CountingChest.writes;
        report("128 chests, 2560 kinds, 2304 planks", fixture, result, reads, writes);
        assertEquals(576, fixture.session.craftsDone());
        assertEquals(2304, fixture.countInPlayer(fixture.planks));
        assertTrue(fixture.session.isDone());
        assertTrue(result.ticks <= 2, "took " + result.ticks + " ticks");
        assertTrue(result.maxTickMillis() <= 15.0D, "worst tick " + result.maxTickMillis() + " ms");
        assertTrue(result.maxTickMillis() <= 25.0D);
        assertTrue(
            reads < 3L * fixture.totalSlots(),
            "chest slot reads " + reads + " for " + fixture.totalSlots() + " slots");
        assertTrue(result.changedEveryTick, "the click waited in a tick");
        assertTrue(
            result.stepRefreshCalls == 0,
            "the step itself refreshed foreign chests " + result.stepRefreshCalls + " times");
        assertEquals(704L, fixture.view.count(ItemKey.of(new net.minecraft.item.ItemStack(fixture.log, 1))));
        assertEquals(12800, countKinds(fixture));
    }

    @Test
    void shiftClickFor224ChestsFrom1792PlanksSpread14PerChestFinishesInTwoTicks() {
        SpreadChestFixture fixture = SpreadChestFixture.planksToChests(128, 14);
        SpreadChestFixture.TickResult result = fixture.runUntilDone(50, false, true);
        long reads = SpreadChestFixture.CountingChest.reads;
        long writes = SpreadChestFixture.CountingChest.writes;
        report("128 chests, 14 planks each (1792), 224 chests", fixture, result, reads, writes);
        // The 1792 planks in the chests make 224 chests; the eight already in the grid make one
        // more, as the real client's shift click did (ProvaBaus reported 225).
        assertEquals(225, fixture.session.craftsDone());
        assertEquals(225, fixture.countInPlayer(fixture.resultChest));
        assertTrue(fixture.session.isDone());
        assertTrue(result.ticks <= 2, "took " + result.ticks + " ticks");
        assertTrue(result.maxTickMillis() <= 15.0D, "worst tick " + result.maxTickMillis() + " ms");
        assertTrue(result.maxTickMillis() <= 25.0D);
        assertTrue(
            reads < 3L * fixture.totalSlots(),
            "chest slot reads " + reads + " for " + fixture.totalSlots() + " slots");
        assertTrue(result.changedEveryTick, "the click waited in a tick");
        assertTrue(
            result.stepRefreshCalls == 0,
            "the step itself refreshed foreign chests " + result.stepRefreshCalls + " times");
        assertEquals(12800, countKinds(fixture));
    }

    @Test
    void shiftClickWith512SpreadChestsAnd10000KindsReportsItsNumbersAndNeverWaits() {
        SpreadChestFixture fixture = SpreadChestFixture.logsAndKindsToPlanks(512, 10000);
        SpreadChestFixture.TickResult result = fixture.runUntilDone(400, false, true);
        long reads = SpreadChestFixture.CountingChest.reads;
        long writes = SpreadChestFixture.CountingChest.writes;
        report("512 chests, 10000 kinds, 2304 planks", fixture, result, reads, writes);
        assertEquals(576, fixture.session.craftsDone());
        assertEquals(2304, fixture.countInPlayer(fixture.planks));
        assertTrue(fixture.session.isDone());
        assertTrue(result.maxTickMillis() <= 25.0D, "worst tick " + result.maxTickMillis() + " ms");
        assertTrue(result.changedEveryTick, "the click waited in a tick");
        assertTrue(
            result.stepRefreshCalls == 0,
            "the step itself refreshed foreign chests " + result.stepRefreshCalls + " times");
        assertEquals(50_000, countKinds(fixture));
    }

    @Test
    void heavyNetworkDoesNotPauseShiftClicksAt128Or512Chests() {
        SpreadChestFixture small = SpreadChestFixture.logsToPlanks(128);
        SpreadChestFixture.TickResult smallResult = small.runUntilDone(50, true, true);
        long smallReads = SpreadChestFixture.CountingChest.reads;
        long smallWrites = SpreadChestFixture.CountingChest.writes;
        report("HEAVY 128 chests, 2304 planks", small, smallResult, smallReads, smallWrites);
        assertEquals(576, small.session.craftsDone());
        assertEquals(2304, small.countInPlayer(small.planks));
        assertTrue(smallResult.ticks <= 2, "heavy 128 took " + smallResult.ticks + " ticks");
        assertTrue(smallResult.maxTickMillis() <= 15.0D, "heavy 128 worst tick " + smallResult.maxTickMillis() + " ms");
        assertTrue(smallResult.changedEveryTick, "heavy 128 waited in a tick");
        assertTrue(smallResult.stepRefreshCalls == 0);

        SpreadChestFixture.CountingChest.resetCounters();
        WorkLoad.clear();
        WorkLoad.load(null);
        SpreadChestFixture large = SpreadChestFixture.logsAndKindsToPlanks(512, 10000);
        SpreadChestFixture.TickResult largeResult = large.runUntilDone(400, true, true);
        long largeReads = SpreadChestFixture.CountingChest.reads;
        long largeWrites = SpreadChestFixture.CountingChest.writes;
        report("HEAVY 512 chests, 10000 kinds, 2304 planks", large, largeResult, largeReads, largeWrites);
        assertEquals(576, large.session.craftsDone());
        assertEquals(2304, large.countInPlayer(large.planks));
        assertTrue(largeResult.maxTickMillis() <= 25.0D, "heavy 512 worst tick " + largeResult.maxTickMillis() + " ms");
        assertTrue(largeResult.changedEveryTick, "heavy 512 waited in a tick");
        assertTrue(largeResult.stepRefreshCalls == 0);
    }

    @Test
    void slowClicksAt128And512ChestsChangeEveryTickEvenOnAHeavyNetwork() {
        SpreadChestFixture small = SpreadChestFixture.slowLogsToPlanks(128);
        SpreadChestFixture.TickResult smallResult = small.runUntilDone(1000, true, true);
        report(
            "HEAVY SLOW 128 chests, 2304 planks",
            small,
            smallResult,
            SpreadChestFixture.CountingChest.reads,
            SpreadChestFixture.CountingChest.writes);
        assertEquals(576, small.session.craftsDone());
        assertEquals(2304, small.countInPlayer(small.planks));
        assertTrue(smallResult.ticks > 2, "the slow path took " + smallResult.ticks + " ticks");
        assertTrue(smallResult.changedEveryTick, "the slow click waited in a tick");
        assertTrue(smallResult.maxTickMillis() <= 25.0D, "worst slow tick " + smallResult.maxTickMillis() + " ms");
        assertTrue(smallResult.stepRefreshCalls == 0);

        SpreadChestFixture.CountingChest.resetCounters();
        WorkLoad.clear();
        WorkLoad.load(null);
        SpreadChestFixture large = SpreadChestFixture.slowLogsAndKindsToPlanks(512, 10000);
        SpreadChestFixture.TickResult largeResult = large.runUntilDone(1000, true, true);
        report(
            "HEAVY SLOW 512 chests, 10000 kinds, 2304 planks",
            large,
            largeResult,
            SpreadChestFixture.CountingChest.reads,
            SpreadChestFixture.CountingChest.writes);
        assertEquals(576, large.session.craftsDone());
        assertEquals(2304, large.countInPlayer(large.planks));
        assertTrue(largeResult.ticks > 2, "the slow path took " + largeResult.ticks + " ticks");
        assertTrue(largeResult.changedEveryTick, "the slow click waited in a tick");
        assertTrue(largeResult.maxTickMillis() <= 25.0D, "worst slow tick " + largeResult.maxTickMillis() + " ms");
        assertTrue(largeResult.stepRefreshCalls == 0);
    }

    private static int countKinds(SpreadChestFixture fixture) {
        int total = 0;
        for (SpreadChestFixture.CountingChest chest : fixture.chests) {
            for (int slot = 0; slot < SpreadChestFixture.KINDS_PER_CHEST; slot++) {
                net.minecraft.item.ItemStack stack = chest.getStackInSlot(slot);
                if (stack != null) {
                    total += stack.stackSize;
                }
            }
        }
        return total;
    }

    private static void report(String name, SpreadChestFixture fixture, SpreadChestFixture.TickResult result,
        long reads, long writes) {
        System.out.println(
            "SPREAD " + name
                + ": slots="
                + fixture.totalSlots()
                + " ticks="
                + result.ticks
                + " total="
                + format(result.totalMillis())
                + "ms worstTick="
                + format(result.maxTickMillis())
                + "ms step="
                + format(result.stepNanos / 1_000_000.0D)
                + "ms list="
                + format(result.listNanos / 1_000_000.0D)
                + "ms reads="
                + reads
                + " ("
                + format(reads / (double) fixture.totalSlots())
                + "x slots) writes="
                + writes
                + " extracts="
                + result.extractCalls
                + " refreshCallsStep="
                + result.stepRefreshCalls
                + " refreshPassesStep="
                + result.stepRefreshPasses
                + " refreshCallsList="
                + result.listRefreshCalls
                + " refreshPassesList="
                + result.listRefreshPasses
                + " ticks["
                + result.tickDetails
                + "]");
    }

    private static String format(double value) {
        return String.format(java.util.Locale.ROOT, "%.3f", Double.valueOf(value));
    }
}
