package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.ConnectorInventory;
import io.github.miguelsilvaporto.sccport.craft.CraftExecutor;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.ExecutionResult;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.crafter.TileEntityCalculationCrafter;
import io.github.miguelsilvaporto.sccport.parts.RequesterOrders;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrderHost;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrderJob;
import io.github.miguelsilvaporto.sccport.terminal.TerminalClick;
import io.github.miguelsilvaporto.sccport.terminal.TerminalClicks;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.transfer.MoveResult;
import io.github.miguelsilvaporto.sccport.transfer.TransferEngine;
import io.github.miguelsilvaporto.sccport.transfer.TransferSettings;

/**
 * Measures the item movement of every consumer that uses the network with 128 spread chests.
 * The counts are deterministic; times are printed for docs/research/crafting-speed.md.
 */
class SpreadChestConsumerTest {

    @BeforeEach
    @AfterEach
    void reset() {
        SpreadChestFixture.CountingChest.resetCounters();
    }

    private static final class Measure {

        long nanos;
        long reads;
        long writes;
        int refreshCalls;
        int refreshPasses;
        int extractCalls;

        double millis() {
            return nanos / 1_000_000.0D;
        }
    }

    private interface Action {

        void run() throws Exception;
    }

    private static Measure measure(SpreadChestFixture fixture, Action action) throws Exception {
        SpreadChestFixture.CountingChest.resetCounters();
        int refreshCalls = fixture.view.refreshCalls();
        int refreshPasses = fixture.view.refreshPasses();
        int extractCalls = fixture.view.extractCalls();
        long start = System.nanoTime();
        action.run();
        long nanos = System.nanoTime() - start;
        Measure measure = new Measure();
        measure.nanos = nanos;
        measure.reads = SpreadChestFixture.CountingChest.reads;
        measure.writes = SpreadChestFixture.CountingChest.writes;
        measure.refreshCalls = fixture.view.refreshCalls() - refreshCalls;
        measure.refreshPasses = fixture.view.refreshPasses() - refreshPasses;
        measure.extractCalls = fixture.view.extractCalls() - extractCalls;
        return measure;
    }

    private static RecipeSource logToPlanks(final Item log, final Item planks) {
        final CraftRecipe recipe = CraftRecipe.of(new ItemStack(planks, 4), Ingredient.of(new ItemStack(log, 1)));
        final ItemKey planksKey = ItemKey.of(new ItemStack(planks, 1));
        return new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey key) {
                return planksKey.equals(key) ? Collections.singletonList(recipe) : Collections.<CraftRecipe>emptyList();
            }
        };
    }

    private static CraftPlan plan(SpreadChestFixture fixture, RecipeSource source, Map<ItemKey, Long> stock) {
        CraftPlan plan = CraftPlanner
            .plan(new ItemStack(fixture.planks, 1), 64, stock, source, FluidStore.empty(), FluidOption.AUTO);
        assertTrue(plan.isPossible(), "plan must be possible: " + plan.getProblem());
        return plan;
    }

    private static void report(String name, Measure measure) {
        System.out.println(
            "CONSUMER " + name
                + ": ms="
                + String.format(java.util.Locale.ROOT, "%.3f", Double.valueOf(measure.millis()))
                + " readSlots="
                + measure.reads
                + " writeSlots="
                + measure.writes
                + " refreshCalls="
                + measure.refreshCalls
                + " refreshPasses="
                + measure.refreshPasses
                + " extractCalls="
                + measure.extractCalls);
    }

    private static int countInChests(SpreadChestFixture fixture, Item item) {
        int total = 0;
        for (SpreadChestFixture.CountingChest chest : fixture.chests) {
            for (int slot = 0; slot < chest.getSizeInventory(); slot++) {
                ItemStack stack = chest.getStackInSlot(slot);
                if (stack != null && stack.getItem() == item) {
                    total += stack.stackSize;
                }
            }
        }
        return total;
    }

    @Test
    void terminalClickOnOneItemFrom128SpreadChestsIsMeasured() throws Exception {
        final SpreadChestFixture fixture = SpreadChestFixture.logsToPlanks(128);
        final ItemKey logKey = ItemKey.of(new ItemStack(fixture.log, 1));
        Measure measure = measure(fixture, new Action() {

            @Override
            public void run() {
                ItemStack cursor = TerminalClicks.apply(
                    fixture.view,
                    fixture.player,
                    null,
                    TerminalClick.storage(TerminalClick.BUTTON_LEFT, false, logKey));
                assertNotNull(cursor);
                assertEquals(64, cursor.stackSize);
            }
        });
        report("terminal click 64 logs", measure);
        assertEquals(1280 - 64, countInChests(fixture, fixture.log));
        assertTrue(measure.reads < fixture.totalSlots() / 4L, "reads " + measure.reads);
        assertEquals(0, measure.refreshCalls, "no refresh from our own extract");
    }

    @Test
    void terminalClickThatWouldOtherwiseTakeOnlyPartReadsTheMissingPart() {
        SpreadChestFixture fixture = SpreadChestFixture.planksToChests(128, 0);
        ItemStack one = new ItemStack(fixture.planks, 1);
        for (SpreadChestFixture.ExternalChest spot : fixture.spots) {
            spot.chest.setInventorySlotContents(20, one.copy());
        }
        fixture.view.list();
        ItemStack cursor = TerminalClicks.apply(
            fixture.view,
            fixture.player,
            null,
            TerminalClick.storage(TerminalClick.BUTTON_LEFT, false, ItemKey.of(one)));
        assertNotNull(cursor);
        assertEquals(64, cursor.stackSize, "the terminal click read the unread chests before taking");
        assertEquals(128 - 64, countInChests(fixture, fixture.planks));
    }

    @Test
    void orderThatWouldOtherwiseFailForMissingItemsReadsTheMissingPart() {
        SpreadChestFixture fixture = SpreadChestFixture.planksToChests(128, 0);
        ItemStack logs = new ItemStack(fixture.log, 10);
        for (SpreadChestFixture.ExternalChest spot : fixture.spots) {
            spot.chest.setInventorySlotContents(20, logs.copy());
        }
        for (int turn = 0; turn < 4; turn++) {
            fixture.view.list();
        }
        ItemKey logKey = ItemKey.of(new ItemStack(fixture.log, 1));
        Map<ItemKey, Long> fullStock = new LinkedHashMap<ItemKey, Long>();
        fullStock.put(logKey, Long.valueOf(1280L));
        CraftPlan plan = CraftPlanner.plan(
            new ItemStack(fixture.planks, 1),
            2304,
            fullStock,
            logToPlanks(fixture.log, fixture.planks),
            FluidStore.empty(),
            FluidOption.AUTO);
        assertTrue(plan.isPossible(), "the plan needs 576 logs from all 128 chests");
        ExecutionResult result = CraftExecutor.execute(plan, fixture.view, FluidStore.empty());
        assertTrue(result.isSuccess(), "order failed: " + result.getReason());
        assertEquals(1280 - 576, countInChests(fixture, fixture.log));
        assertEquals(2304, countInChests(fixture, fixture.planks));
    }

    @Test
    void orderOn128SpreadChestsIsMeasured() throws Exception {
        final SpreadChestFixture fixture = SpreadChestFixture.logsToPlanks(128);
        final Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>(fixture.view.list());
        final CraftPlan plan = plan(fixture, logToPlanks(fixture.log, fixture.planks), stock);
        final ItemStore store = fixture.view;
        final ProcessingOrderHost host = new ProcessingOrderHost() {

            @Override
            public int anchorX() {
                return 0;
            }

            @Override
            public int anchorY() {
                return 0;
            }

            @Override
            public int anchorZ() {
                return 0;
            }

            @Override
            public ItemStore storage() {
                return store;
            }

            @Override
            public List<MachineSlot> machines() {
                return Collections.emptyList();
            }

            @Override
            public void progress(int x, int y, int z, boolean working, String status, String message, long delivered,
                long target, long runsDone, long runsPlanned) {}

            @Override
            public void clearProgress(int x, int y, int z) {}
        };
        final ProcessingOrderJob job = ProcessingOrderJob.create(1L, 0, 0, 0, "player", plan);
        assertNotNull(job);
        Measure measure = measure(fixture, new Action() {

            @Override
            public void run() {
                assertTrue(job.begin(host));
                int guard = 0;
                while (!job.isFinished() && guard++ < 1000) {
                    job.tick(host);
                }
                assertTrue(job.isFinished());
                assertEquals(ProcessingOrderJob.State.DONE, job.state());
            }
        });
        report("order 16 crafts (64 planks)", measure);
        assertEquals(1280 - 16, countInChests(fixture, fixture.log));
        assertEquals(64, countInChests(fixture, fixture.planks));
        assertTrue(measure.reads < fixture.totalSlots() / 4L, "reads " + measure.reads);
        assertTrue(measure.refreshCalls <= 1, "refreshes " + measure.refreshCalls);
    }

    @Test
    void crafterOn128SpreadChestsIsMeasured() throws Exception {
        final SpreadChestFixture fixture = SpreadChestFixture.logsToPlanks(128);
        final Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>(fixture.view.list());
        final CraftPlan plan = plan(fixture, logToPlanks(fixture.log, fixture.planks), stock);
        final TileEntityCalculationCrafter crafter = new TileEntityCalculationCrafter(SccTier.SINGULARITY);
        assertTrue(crafter.startPlanJob(plan, "player"));
        Measure measure = measure(fixture, new Action() {

            @Override
            public void run() {
                int guard = 0;
                while (crafter.isBusy() && guard++ < 1000) {
                    crafter.tickJobs(fixture.view, FluidStore.empty(), true);
                }
                assertTrue(!crafter.isBusy(), "crafter finished");
            }
        });
        report("crafter 16 crafts (64 planks)", measure);
        assertEquals(1280 - 16, countInChests(fixture, fixture.log));
        assertEquals(64, countInChests(fixture, fixture.planks));
        assertTrue(measure.reads < fixture.totalSlots() / 4L, "reads " + measure.reads);
        assertTrue(measure.refreshCalls <= 1, "refreshes " + measure.refreshCalls);
    }

    @Test
    void requesterOn128SpreadChestsIsMeasured() throws Exception {
        final SpreadChestFixture fixture = SpreadChestFixture.logsToPlanks(128);
        final Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>(fixture.view.list());
        final RecipeSource source = logToPlanks(fixture.log, fixture.planks);
        final ItemKey planksKey = ItemKey.of(new ItemStack(fixture.planks, 1));
        final RequesterOrders.PlannedOrder order = RequesterOrders
            .planOrder(new ItemStack(fixture.planks, 1), 64, stock, source, FluidStore.empty(), RecipeChoices.NONE, 0);
        assertNotNull(order);
        assertTrue(
            order.getPlan()
                .isPossible(),
            "requester plan must be possible");
        final long[] advertised = { -1L };
        Measure measure = measure(fixture, new Action() {

            @Override
            public void run() {
                ExecutionResult result = CraftExecutor.execute(order.getPlan(), fixture.view, FluidStore.empty());
                assertTrue(result.isSuccess(), "requester execution succeeded");
                advertised[0] = fixture.view.count(planksKey);
            }
        });
        report("requester order 16 crafts (64 planks)", measure);
        assertEquals(64L, advertised[0], "requester sees the finished planks");
        assertEquals(1280 - 16, countInChests(fixture, fixture.log));
        assertEquals(64, countInChests(fixture, fixture.planks));
        assertTrue(measure.reads < fixture.totalSlots() / 2L, "reads " + measure.reads);
        assertTrue(measure.refreshCalls <= 2, "refreshes " + measure.refreshCalls);
    }

    @Test
    void transferCalculatorOn128SpreadChestsIsMeasured() throws Exception {
        final SpreadChestFixture fixture = SpreadChestFixture.logsToPlanks(128);
        final List<IInventory> network = new ArrayList<IInventory>();
        for (ConnectorRef connector : fixture.view.takeOrder()) {
            if (connector.alive()) {
                network.add(new ConnectorInventory(connector));
            }
        }
        final FakeInventory container = new FakeInventory(27);
        container.put(0, new ItemStack(fixture.log, 64));
        final TransferEngine engine = new TransferEngine(new TransferSettings());
        final int[] moved = { 0 };
        Measure measure = measure(fixture, new Action() {

            @Override
            public void run() {
                MoveResult result = engine.work(network, container, 0, false);
                assertNotNull(result);
                assertTrue(result.getMoved() > 0, "the calculator moved some logs");
                moved[0] = result.getMoved();
            }
        });
        report("transfer calculator one work call", measure);
        assertEquals(1280 + moved[0], countInChests(fixture, fixture.log));
        assertTrue(measure.reads < fixture.totalSlots() / 4L, "reads " + measure.reads);
        assertEquals(0, measure.refreshCalls, "transfer uses its own read budget");
    }

    @Test
    void standingOrderConversionOn128SpreadChestsIsMeasured() throws Exception {
        final SpreadChestFixture fixture = SpreadChestFixture.logsToPlanks(128);
        final Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>(fixture.view.list());
        final CraftPlan plan = plan(fixture, logToPlanks(fixture.log, fixture.planks), stock);
        Measure measure = measure(fixture, new Action() {

            @Override
            public void run() {
                Map<ItemKey, Long> seen = new LinkedHashMap<ItemKey, Long>(fixture.view.list());
                assertTrue(!seen.isEmpty());
                ExecutionResult result = CraftExecutor.execute(plan, fixture.view, FluidStore.empty());
                assertTrue(result.isSuccess(), "standing order conversion succeeded");
                seen.putAll(fixture.view.list());
            }
        });
        report("standing order conversion 16 crafts (64 planks)", measure);
        assertEquals(1280 - 16, countInChests(fixture, fixture.log));
        assertEquals(64, countInChests(fixture, fixture.planks));
        assertTrue(measure.reads < fixture.totalSlots() / 2L, "reads " + measure.reads);
        assertTrue(measure.refreshCalls <= 3, "refreshes " + measure.refreshCalls);
    }
}
