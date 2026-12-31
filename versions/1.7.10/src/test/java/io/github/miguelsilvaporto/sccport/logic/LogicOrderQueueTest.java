package io.github.miguelsilvaporto.sccport.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;
import io.github.miguelsilvaporto.sccport.block.BlockStorageTerminal;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageConnector;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageTerminal;
import io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.crafter.BlockCalculationCrafter;
import io.github.miguelsilvaporto.sccport.crafter.TileEntityCalculationCrafter;
import io.github.miguelsilvaporto.sccport.jobs.JobCatalog;
import io.github.miguelsilvaporto.sccport.jobs.JobSource;
import io.github.miguelsilvaporto.sccport.jobs.JobView;
import io.github.miguelsilvaporto.sccport.order.OrderQueue;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Logic order nodes submit through the shared queue and watch their queued id to completion. */
class LogicOrderQueueTest {

    private static final UUID OWNER = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final ItemKey RUBY_KEY = ItemKey.of(LogicTestSupport.stack(LogicTestSupport.RUBY, 1));
    private static final ItemKey GEM_KEY = ItemKey.of(LogicTestSupport.stack(LogicTestSupport.EMERALD_TEST, 1));

    private LogicTestWorld world;
    private TileEntityLogicCalculator tile;
    private TileEntityChest chest;
    private TileEntityCalculationCrafter crafter;

    @BeforeAll
    static void mapTileEntities() {
        try {
            net.minecraft.tileentity.TileEntity
                .addMapping(TileEntityLogicCalculator.class, "scc_logic:logic_calculator_queue");
        } catch (IllegalArgumentException alreadyMapped) {
            // Another test or the mod mapped it first.
        }
        try {
            net.minecraft.tileentity.TileEntity
                .addMapping(TileEntityCalculationCrafter.class, "scc_logic:queue_crafter");
        } catch (IllegalArgumentException alreadyMapped) {
            // Another test or the mod mapped it first.
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        NetworkCache.clear();
        LogicRadio.clear();
        LogicJobLog.clear();
        LogicOrders.shutdown();
        world = LogicTestWorld.create();
        tile = new TileEntityLogicCalculator();
        world.putTile(0, 64, 0, LogicBlocks.block(), ForgeDirection.NORTH.ordinal(), tile);
        world.putTile(1, 64, 0, new BlockCable(), BlockCable.META_CABLE, new TileEntityCable(true));
        int east = ForgeDirection.EAST.ordinal();
        world.putTile(2, 64, 0, new BlockStorageConnector(), east, new TileEntityStorageConnector(east));
        chest = new TileEntityChest();
        world.putTile(3, 64, 0, LogicTestSupport.CHEST_BLOCK, 0, chest);
        world.putTile(1, 64, 1, new BlockStorageTerminal(), 2, new TileEntityStorageTerminal());
        TileEntityCalculatorController controller = new TileEntityCalculatorController();
        Field online = TileEntityCalculatorController.class.getDeclaredField("online");
        online.setAccessible(true);
        online.setBoolean(controller, true);
        world.putTile(0, 64, 1, new BlockCalculatorController(), 0, controller);
        crafter = new TileEntityCalculationCrafter(SccTier.BASIC);
        world.putTile(0, 64, -1, new BlockCalculationCrafter(SccTier.BASIC), 0, crafter);
        NetworkCache.clear();
    }

    @AfterEach
    void tearDown() {
        NetworkCache.clear();
        LogicRadio.clear();
        LogicJobLog.clear();
        LogicOrders.shutdown();
    }

    @Test
    void orderNodeUsesTheSharedQueueAndWatchesItsJobIdToDone() throws Exception {
        chest.setInventorySlotContents(0, new ItemStack(LogicTestSupport.EMERALD_TEST, 3));
        LogicPlan logic = new LogicPlan();
        LogicPlan.Node order = new LogicPlan.Node(1, "order", 0, 0);
        order.params.put("item", "logic_test:ruby");
        order.params.put("mode", "fill");
        order.params.put("on", "1");
        order.params.put("target", "1");
        order.params.put("batch", "0");
        order.params.put("cooldown", "0");
        logic.nodes.add(order);
        assertNull(tile.applyFromEditor(null, logic.encode()));

        CraftPlan plan = rubyPlan();
        assertTrue(plan.isPossible(), plan.getProblemMessage());
        NetworkView view = NetworkCache.view(world, 0, 64, 0);
        assertNotNull(view);
        view.keepFresh(tile);
        while (view.isDiscovering()) {
            assertTrue(view.readMissing());
        }
        setActiveWaiting(1, 1300L);
        NetworkCache.view(world, 0, 64, 0)
            .keepFresh(tile);
        tile.applyPlanOutcome(1, LogicOrders.PlanOutcome.success(plan), 700L);
        assertNull(tile.errorOf(1));
        assertEquals(1, jobIds().size());
        long jobId = jobIds().get(Integer.valueOf(1))
            .longValue();
        JobView listed = JobCatalog.find(world, view, JobSource.CRAFTER, jobId);
        assertNotNull(listed, "logic order runs through the shared queue id");
        assertTrue(!listed.queued);
        assertEquals("logic", listed.origin);

        int guard = 0;
        while (guard++ < 1000 && (crafter.isBusy() || OrderQueue.alive(world, view, jobId))) {
            world.time++;
            OrderQueue.tickWorld(world);
            if (crafter.isBusy()) {
                crafter.updateEntity();
            }
        }
        assertTrue(!crafter.isBusy(), "crafter idle");
        assertEquals(1, count(LogicTestSupport.RUBY));
        assertEquals(2, count(LogicTestSupport.EMERALD_TEST));

        world.time++;
        tile.evaluateForTests(world.time, true);
        assertTrue(jobIds().isEmpty(), "logic forgot the finished queue job");
        assertNull(tile.errorOf(1));
    }

    private CraftPlan rubyPlan() {
        RecipeSource source = new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey output) {
                if (RUBY_KEY.equals(output)) {
                    return Collections.singletonList(
                        CraftRecipe.of(
                            LogicTestSupport.stack(LogicTestSupport.RUBY, 1),
                            Collections
                                .singletonList(Ingredient.of(LogicTestSupport.stack(LogicTestSupport.EMERALD_TEST, 1))),
                            "logic_queue_test:ruby"));
                }
                return Collections.emptyList();
            }

            @Override
            public java.util.Set<ItemKey> outputKeys() {
                return Collections.singleton(RUBY_KEY);
            }
        };
        Map<ItemKey, Long> stock = Collections.singletonMap(GEM_KEY, Long.valueOf(3L));
        return CraftPlanner.plan(
            LogicTestSupport.stack(LogicTestSupport.RUBY, 1),
            1L,
            stock,
            source,
            FluidStore.empty(),
            FluidOption.AUTO);
    }

    @SuppressWarnings("unchecked")
    private Map<Integer, Long> jobIds() throws Exception {
        Field field = TileEntityLogicCalculator.class.getDeclaredField("jobIds");
        field.setAccessible(true);
        return (Map<Integer, Long>) field.get(tile);
    }

    @SuppressWarnings("unchecked")
    private void setActiveWaiting(int nodeId, long now) throws Exception {
        Field field = TileEntityLogicCalculator.class.getDeclaredField("state");
        field.setAccessible(true);
        Map<Integer, long[]> state = (Map<Integer, long[]>) field.get(tile);
        long[] memory = state.get(Integer.valueOf(nodeId));
        if (memory == null) {
            memory = new long[5];
            state.put(Integer.valueOf(nodeId), memory);
        }
        memory[2] = now;
    }

    private int count(net.minecraft.item.Item item) {
        int total = 0;
        for (int slot = 0; slot < chest.getSizeInventory(); slot++) {
            ItemStack stack = chest.getStackInSlot(slot);
            if (stack != null && stack.getItem() == item) {
                total += stack.stackSize;
            }
        }
        return total;
    }
}
