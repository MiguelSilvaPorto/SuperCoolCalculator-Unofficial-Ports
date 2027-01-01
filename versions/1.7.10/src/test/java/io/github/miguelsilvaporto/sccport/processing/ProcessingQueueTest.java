package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import foreign.test.DistributorTestBlocks;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageConnector;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.distributor.DistributorTestWorld;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Queue admission, pause/resume, move and restart of ProcessingOrders with a real saved world. */
class ProcessingQueueTest {

    private static final int SOUTH = 3;

    private DistributorTestWorld world;
    private SidedTestMachine storage;

    @BeforeEach
    void setUp() {
        world = DistributorTestWorld.create();
        world.emptySavedData();
        world.loadChunk(0, 0);
        storage = new SidedTestMachine(storageSlots());
        world.putTile(0, 64, 2, DistributorTestBlocks.STONE, 0, storage);
        world.putTile(0, 64, 1, new BlockStorageConnector(), SOUTH, new TileEntityStorageConnector(SOUTH));
        world.putBlock(1, 64, 1, new BlockCable(), BlockCable.META_CABLE);
        ProcessingOrders.serverStarted();
    }

    private static SidedTestMachine.Slot[] storageSlots() {
        SidedTestMachine.Slot[] kinds = new SidedTestMachine.Slot[27];
        java.util.Arrays.fill(kinds, SidedTestMachine.Slot.INPUT);
        return kinds;
    }

    private CraftPlan plan(Item input, Item output, NetworkView view) {
        final ItemKey inputKey = key(input);
        final ItemKey outputKey = key(output);
        final CraftRecipe recipe = CraftRecipe.of(stack(output, 1), Ingredient.of(stack(input, 1)));
        RecipeSource source = new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey item) {
                return outputKey.equals(item) ? Collections.singletonList(recipe)
                    : Collections.<CraftRecipe>emptyList();
            }
        };
        CraftPlan plan = CraftPlanner
            .plan(stack(output, 1), 1, Collections.singletonMap(inputKey, Long.valueOf(1L)), source);
        assertTrue(plan.isPossible());
        return plan;
    }

    private long totalItems(Item input, Item output) {
        long total = 0L;
        for (ItemStack stack : storage.slots) {
            if (stack != null) {
                total += stack.stackSize;
            }
        }
        for (ProcessingOrderJob job : ProcessingOrders.jobs(world)) {
            for (Long value : job.stock()
                .list()
                .values()) {
                total += value == null ? 0L : value.longValue();
            }
            for (Long value : job.pendingItems()
                .values()) {
                total += value == null ? 0L : value.longValue();
            }
        }
        return total;
    }

    @Test
    void thirteenthOrderQueuesMovePausesSurvivesRestartAndCancelReturnsEverything() {
        Item input = item("queue_in");
        Item output = item("queue_out");
        storage.accept(input);
        storage.slots[0] = stack(input, 64);
        CraftPlan plan = plan(input, output, null);
        List<ProcessingOrderJob> started = new ArrayList<ProcessingOrderJob>();
        for (int i = 0; i < 14; i++) {
            ProcessingOrderJob job = ProcessingOrders.start(world, 1, 64, 1, null, plan);
            assertNotNull(job, "order " + i + " starts with stock");
            started.add(job);
        }
        assertEquals(12, ProcessingOrders.activeCount(ProcessingOrders.jobs(world)));
        assertFalse(
            started.get(11)
                .isQueued(),
            "the twelfth admitted order runs");
        assertTrue(
            started.get(12)
                .isQueued(),
            "the thirteenth order waits in the queue");
        assertTrue(
            started.get(13)
                .isQueued(),
            "the fourteenth order waits in the queue");
        assertEquals(64 - 14, storage.slots[0].stackSize, "queued orders hold their initial take");
        assertEquals(64, totalItems(input, output), "starter stock plus jobs is conserved");

        assertTrue(
            ProcessingOrders.moveQueued(
                world,
                started.get(13)
                    .id(),
                -1));
        assertTrue(
            ProcessingOrders.moveQueued(
                world,
                started.get(13)
                    .id(),
                1));

        for (ProcessingOrderJob job : started) {
            assertTrue(ProcessingOrders.pauseById(world, job.id(), true));
        }
        for (int i = 0; i < 3; i++) {
            ProcessingOrders.tickWorld(world);
            assertEquals(64, totalItems(input, output), "after tick " + i);
        }
        assertTrue(
            started.get(0)
                .isPaused(),
            "paused job stays paused");
        assertTrue(
            started.get(12)
                .isQueued(),
            "queued job stays queued while paused");
        assertTrue(
            ProcessingOrders.jobs(world)
                .contains(started.get(0)));
        assertTrue(
            ProcessingOrders.pauseById(
                world,
                started.get(0)
                    .id(),
                false));
        assertFalse(
            started.get(0)
                .isPaused());
        assertTrue(
            ProcessingOrders.pauseById(
                world,
                started.get(0)
                    .id(),
                true));

        ProcessingOrders.SavedData data = (ProcessingOrders.SavedData) world.perWorldStorage
            .loadData(ProcessingOrders.SavedData.class, "scc_processing_orders");
        NBTTagCompound tag = new NBTTagCompound();
        data.writeToNBT(tag);
        ProcessingOrders.SavedData loaded = new ProcessingOrders.SavedData("scc_processing_orders");
        loaded.readFromNBT(tag);
        world.perWorldStorage.setData("scc_processing_orders", loaded);
        assertTrue(
            ProcessingOrders.byId(
                world,
                started.get(12)
                    .id())
                .isQueued(),
            "queued flag survives restart");
        assertTrue(
            ProcessingOrders.byId(
                world,
                started.get(0)
                    .id())
                .isPaused(),
            "paused flag survives restart");

        ProcessingOrders.cancelAll(world);
        for (int i = 0; i < 60 && !ProcessingOrders.jobs(world)
            .isEmpty(); i++) {
            ProcessingOrders.tickWorld(world);
            assertEquals(64, totalItems(input, output), "return tick " + i);
        }
        assertTrue(
            ProcessingOrders.jobs(world)
                .isEmpty(),
            "all cancelled jobs finish and leave the store");
        assertEquals(64, storage.slots[0].stackSize, "every item returned");
    }
}
