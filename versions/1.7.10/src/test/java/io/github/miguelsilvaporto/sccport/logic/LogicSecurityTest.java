package io.github.miguelsilvaporto.sccport.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityChest;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;
import io.github.miguelsilvaporto.sccport.block.BlockStorageTerminal;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageConnector;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageTerminal;
import io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakePlayer;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;

/** Logic Calculator open/save/surplus/order rights when controller security is on. */
class LogicSecurityTest {

    private static final UUID OWNER = UUID.fromString("50000000-0000-0000-0000-000000000001");
    private static final UUID STRANGER = UUID.fromString("50000000-0000-0000-0000-000000000002");

    private ControllerConfig oldConfig;
    private LogicTestWorld world;
    private TileEntityLogicCalculator tile;
    private TileEntityCalculatorController controller;
    private TileEntityChest chest;
    private FakePlayer stranger;

    @BeforeAll
    static void init() throws Exception {
        try {
            net.minecraft.tileentity.TileEntity
                .addMapping(TileEntityLogicCalculator.class, "scc_logic:logic_calculator");
        } catch (IllegalArgumentException already) {
            // mapped by another test
        }
    }

    @BeforeEach
    void setUp() {
        oldConfig = ControllerConfig.get();
        ControllerConfig config = oldConfig.copy();
        config.setSecurity(true);
        ControllerConfig.setGlobal(config);
        NetworkCache.clear();
        LogicEditHandler.resetForTests();
        LogicOrders.shutdown();
        LogicJobLog.clear();
        world = LogicTestWorld.create();
        tile = new TileEntityLogicCalculator();
        tile.setOwner(STRANGER);
        world.putTile(
            0,
            64,
            0,
            LogicBlocks.block(),
            net.minecraftforge.common.util.ForgeDirection.NORTH.ordinal(),
            tile);
        controller = new TileEntityCalculatorController();
        controller.setOwner(OWNER, "Owner");
        world.putTile(1, 64, 0, new BlockCalculatorController(), 0, controller);
        int east = net.minecraftforge.common.util.ForgeDirection.EAST.ordinal();
        world.putTile(2, 64, 0, new BlockStorageConnector(), east, new TileEntityStorageConnector(east));
        chest = new TileEntityChest();
        world.putTile(3, 64, 0, LogicTestSupport.CHEST_BLOCK, 0, chest);
        // a crafting step needs a Calculation Crafter in the network
        world.putTile(
            1,
            65,
            0,
            new io.github.miguelsilvaporto.sccport.crafter.BlockCalculationCrafter(
                io.github.miguelsilvaporto.sccport.tier.SccTier.BASIC),
            0,
            new io.github.miguelsilvaporto.sccport.crafter.TileEntityCalculationCrafter());
        FakeWorld placeholder = FakeWorld.create();
        stranger = FakePlayer.create(placeholder, "Stranger", STRANGER.toString(), false)
            .at(1.5D, 65.0D, 0.5D);
        stranger.worldObj = world;
        NetworkCache.clear();
    }

    @AfterEach
    void tearDown() {
        ControllerConfig.setGlobal(oldConfig);
        LogicEditHandler.resetForTests();
        LogicOrders.shutdown();
        LogicJobLog.clear();
        NetworkCache.clear();
    }

    private static String plan(String type, String... params) {
        LogicPlan plan = new LogicPlan();
        LogicPlan.Node node = new LogicPlan.Node(1, type, 0, 0);
        for (int i = 0; i + 1 < params.length; i += 2) {
            node.params.put(params[i], params[i + 1]);
        }
        plan.nodes.add(node);
        return plan.encode();
    }

    private void sendSave(String text) throws Exception {
        Method receive = LogicEditHandler.class.getDeclaredMethod(
            "receive",
            net.minecraft.entity.player.EntityPlayerMP.class,
            int.class,
            int.class,
            int.class,
            int.class,
            int.class,
            int.class,
            int.class,
            String.class);
        receive.setAccessible(true);
        java.util.List<LogicEditPayload> chunks = LogicEditPayload
            .createChunks(0, 64, 0, LogicEditPayload.SAVE, text, 1);
        for (LogicEditPayload chunk : chunks) {
            receive
                .invoke(null, stranger, 0, 64, 0, LogicEditPayload.SAVE, 1, chunk.part(), chunk.parts(), chunk.data());
        }
    }

    private int count(Item item) {
        int total = 0;
        for (int i = 0; i < chest.getSizeInventory(); i++) {
            ItemStack stack = chest.getStackInSlot(i);
            if (stack != null && stack.getItem() == item) {
                total += stack.stackSize;
            }
        }
        return total;
    }

    private void evaluate(long now) {
        tile.evaluateForTests(now, true);
    }

    @Test
    void openingAndSavingALogicBlockAsksForBuild() throws Exception {
        BlockLogicCalculator block = new BlockLogicCalculator();
        // Stranger is the tile owner but has no controller right, so the controller decides.
        world.time = 100;
        assertTrue(block.onBlockActivated(world, 0, 64, 0, stranger, 1, 0.5F, 0.5F, 0.5F));
        assertTrue(stranger.messages.contains("scc.logic.err.rights"), "open was not refused");
        stranger.messages.clear();
        String planText = plan("const", "value", "7");
        sendSave(planText);
        assertEquals(LogicPlan.HEADER + "\n", tile.planText(), "save was accepted without Build");
        controller.trust(STRANGER, "Stranger", SccSecurity.Right.BUILD.bit());
        assertTrue(block.onBlockActivated(world, 0, 64, 0, stranger, 1, 0.5F, 0.5F, 0.5F));
        assertFalse(stranger.messages.contains("scc.logic.err.rights"), "trusted builder was refused");
        LogicEditHandler.resetForTests();
        world.time = 101;
        sendSave(planText);
        assertEquals(planText, tile.planText(), "trusted builder could not save");
    }

    @Test
    void savingAndEvaluatingSurplusAsksForTake() {
        String surplus = plan(
            "surplus",
            "item",
            "logic_test:ruby",
            "on",
            "1",
            "destroy",
            "1",
            "keep",
            "0",
            "rate",
            "64");
        controller.trust(STRANGER, "Stranger", SccSecurity.Right.BUILD.bit());
        assertEquals("rightstake", tile.applyFromEditor(stranger, surplus));
        controller.trust(STRANGER, "Stranger", SccSecurity.Right.BUILD.bit() | SccSecurity.Right.TAKE.bit());
        chest.setInventorySlotContents(0, new ItemStack(LogicTestSupport.RUBY, 5));
        NetworkCache.clear();
        assertNull(tile.applyFromEditor(stranger, surplus));
        world.time = 100;
        evaluate(100);
        assertEquals(
            0,
            count(LogicTestSupport.RUBY),
            "trusted surplus did not move items; error=" + tile.errorOf(1) + " value=" + tile.valueOf(1));
        controller.trust(STRANGER, "Stranger", SccSecurity.Right.BUILD.bit());
        chest.setInventorySlotContents(0, new ItemStack(LogicTestSupport.RUBY, 4));
        world.time = 160;
        evaluate(160);
        assertEquals(4, count(LogicTestSupport.RUBY), "revoked Take still removed items");
        assertEquals("rightstake", tile.errorOf(1));
    }

    @Test
    void delayedOrderOutcomeRechecksOrderAfterRevocation() throws Exception {
        world.putTile(1, 64, 1, new BlockStorageTerminal(), 2, new TileEntityStorageTerminal());
        NetworkCache.clear();
        LogicPlan plan = new LogicPlan();
        LogicPlan.Node order = new LogicPlan.Node(1, "order", 0, 0);
        order.params.put("item", "logic_test:ruby");
        order.params.put("mode", "fill");
        order.params.put("on", "1");
        order.params.put("target", "10");
        order.params.put("batch", "0");
        order.params.put("cooldown", "10");
        plan.nodes.add(order);
        controller.trust(STRANGER, "Stranger", SccSecurity.Right.ALL);
        assertNull(tile.applyFromEditor(stranger, plan.encode()));
        Field stateField = TileEntityLogicCalculator.class.getDeclaredField("state");
        stateField.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<Integer, long[]> state = (Map<Integer, long[]>) stateField.get(tile);
        long[] memory = new long[5];
        memory[2] = 1300L;
        state.put(Integer.valueOf(1), memory);

        final ItemKey ruby = ItemKey.of(LogicTestSupport.stack(LogicTestSupport.RUBY, 1));
        final ItemKey emerald = ItemKey.of(LogicTestSupport.stack(LogicTestSupport.EMERALD_TEST, 1));
        RecipeSource source = new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey output) {
                if (ruby.equals(output)) {
                    CraftRecipe recipe = CraftRecipe.of(
                        LogicTestSupport.stack(LogicTestSupport.RUBY, 1),
                        Collections
                            .singletonList(Ingredient.of(LogicTestSupport.stack(LogicTestSupport.EMERALD_TEST, 1))),
                        "logic_test:ruby_recipe");
                    return Collections.singletonList(recipe);
                }
                return Collections.emptyList();
            }

            @Override
            public Set<ItemKey> outputKeys() {
                return Collections.singleton(ruby);
            }
        };
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(emerald, Long.valueOf(3L));
        CraftPlan craftPlan = CraftPlanner.plan(
            LogicTestSupport.stack(LogicTestSupport.RUBY, 1),
            1,
            stock,
            source,
            FluidStore.empty(),
            FluidOption.AUTO);
        assertTrue(craftPlan.isPossible(), craftPlan.getProblemMessage());
        chest.setInventorySlotContents(0, new ItemStack(LogicTestSupport.EMERALD_TEST, 3));
        NetworkCache.clear();

        // The worker finished a valid order plan, but the player lost Order before delivery.
        controller.trust(STRANGER, "Stranger", SccSecurity.Right.BUILD.bit() | SccSecurity.Right.TAKE.bit());
        world.time = 700;
        tile.applyPlanOutcome(1, LogicOrders.PlanOutcome.success(craftPlan), 700);
        assertEquals("rights", tile.errorOf(1), "revoked Order right still applied the plan");
        assertEquals(0L, tile.memoryOf(1)[2], "revoked outcome stayed active for a retry");
        assertEquals(3, count(LogicTestSupport.EMERALD_TEST), "revoked outcome consumed ingredients");
        assertEquals(0, count(LogicTestSupport.RUBY), "revoked outcome crafted an item");

        // A still-trusted owner applies the same delayed outcome normally.
        controller.trust(STRANGER, "Stranger", SccSecurity.Right.ALL);
        memory[2] = 1300L;
        tile.applyPlanOutcome(1, LogicOrders.PlanOutcome.success(craftPlan), 750);
        assertNull(tile.errorOf(1));
        // the crafter does the work in its own time
        assertEquals(
            3,
            count(LogicTestSupport.EMERALD_TEST) + count(LogicTestSupport.RUBY));
    }

    @Test
    void orderNodeEvaluationAsksForOrder() {
        LogicPlan plan = new LogicPlan();
        LogicPlan.Node order = new LogicPlan.Node(1, "order", 0, 0);
        order.params.put("item", "logic_test:ruby");
        order.params.put("mode", "fill");
        order.params.put("on", "1");
        order.params.put("target", "10");
        order.params.put("batch", "0");
        order.params.put("cooldown", "10");
        plan.nodes.add(order);
        controller.trust(STRANGER, "Stranger", SccSecurity.Right.BUILD.bit() | SccSecurity.Right.TAKE.bit());
        assertNull(tile.applyFromEditor(stranger, plan.encode()));
        world.time = 100;
        evaluate(100);
        assertFalse("noterminal".equals(tile.errorOf(1)), "order check did not run");
        assertFalse("noplanner".equals(tile.errorOf(1)), "order check did not run");
        assertTrue(
            "rights".equals(tile.errorOf(1)) || "rightsorder".equals(tile.errorOf(1)),
            "expected a rights error, got " + tile.errorOf(1));
        controller.trust(STRANGER, "Stranger", SccSecurity.Right.ALL);
        world.time = 500;
        evaluate(500);
        assertEquals("noterminal", tile.errorOf(1), "trusted Order right did not reach the terminal check");
    }
}
