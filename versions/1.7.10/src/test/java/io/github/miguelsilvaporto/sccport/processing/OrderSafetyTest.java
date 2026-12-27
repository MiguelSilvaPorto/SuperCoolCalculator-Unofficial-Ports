package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.tool;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.processing.OneAtATimeTest.FaithfulMachine;
import io.github.miguelsilvaporto.sccport.processing.OrderSafetyWorld.FakeCalculator;
import io.github.miguelsilvaporto.sccport.processing.OrderSafetyWorld.FakeHost;
import io.github.miguelsilvaporto.sccport.processing.OrderSafetyWorld.FakeMachine;
import io.github.miguelsilvaporto.sccport.processing.OrderSafetyWorld.FakeNetwork;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.TestFluidStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Regression tests for the faults found in many-machine orders. */
class OrderSafetyTest {

    @BeforeEach
    void resetShare() {
        OrderShare.clear();
    }

    static TaughtRecipe recipe(String id, String machineType, Item out, Item in) {
        return new TaughtRecipe(
            id,
            machineType,
            key(out),
            1,
            Collections.singletonList(RecipeIngredient.of(stack(in, 1), 1)));
    }

    static TaughtRecipe recipeWithTool(String id, String machineType, Item out, Item in, Item toolItem) {
        return new TaughtRecipe(
            id,
            machineType,
            key(out),
            1,
            Arrays.asList(RecipeIngredient.of(stack(in, 1), 1), RecipeIngredient.tool(key(toolItem))));
    }

    static TaughtRecipe recipeWithSpecial(String id, String machineType, Item out, Item in, Item special) {
        return new TaughtRecipe(
            id,
            machineType,
            key(out),
            1,
            Collections.singletonList(RecipeIngredient.of(stack(in, 1), 1)),
            null,
            null,
            Collections.<RecipeFluid>emptyList(),
            false,
            null,
            key(special),
            -1,
            -1);
    }

    static TaughtRecipe recipeWithToolAndSpecial(String id, String machineType, Item out, Item in, Item toolItem,
        Item special) {
        return new TaughtRecipe(
            id,
            machineType,
            key(out),
            1,
            Arrays.asList(RecipeIngredient.of(stack(in, 1), 1), RecipeIngredient.tool(key(toolItem))),
            null,
            null,
            Collections.<RecipeFluid>emptyList(),
            false,
            null,
            key(special),
            -1,
            -1);
    }

    static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, TaughtRecipe... recipes) {
        MachineRecipeSource source = new MachineRecipeSource(
            RecipeSource.empty(),
            Arrays.asList(recipes));
        CraftPlan plan = CraftPlanner.plan(target, amount, stock, source, FluidStore.empty(), FluidOption.AUTO);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        return plan;
    }

    static CraftPlan planWithFluids(ItemStack target, long amount, Map<ItemKey, Long> stock, FluidStore fluids,
        TaughtRecipe... recipes) {
        MachineRecipeSource source = new MachineRecipeSource(
            RecipeSource.empty(),
            Arrays.asList(recipes));
        CraftPlan plan = CraftPlanner.plan(target, amount, stock, source, fluids, FluidOption.AUTO);
        assertTrue(plan.isPossible(), "missing items=" + plan.getMissingItems() + " fluids=" + plan.getMissingFluids());
        return plan;
    }

    static FakeMachine machine(OrderSafetyWorld world, FakeNetwork network, String type, int x, int y, int z,
        TaughtRecipe... recipes) {
        FakeMachine machine = world.placeMachine(network, type, x, y, z);
        for (TaughtRecipe recipe : recipes) {
            machine.tile.state.attach(recipe);
        }
        return machine;
    }

    static FakeCalculator calculator(OrderSafetyWorld world, FakeNetwork network, int x, int y, int z,
        FakeMachine machine) {
        return world.placeCalculator(network, x, y, z, machine, new ProcessingSettings(), SccTier.BASIC);
    }

    static void tick(OrderSafetyWorld world, FakeHost host, ProcessingOrderJob... jobs) {
        world.ticks++;
        for (ProcessingOrderJob job : jobs) {
            if (job != null && !job.isFinished()) {
                job.tick(host);
            }
        }
        world.tickMachines();
    }

    static void runUntilFinished(OrderSafetyWorld world, FakeHost host, ProcessingOrderJob job, int maxTicks) {
        int ticks = 0;
        while (!job.isFinished() && ticks++ < maxTicks) {
            tick(world, host, job);
        }
        assertTrue(
            job.isFinished(),
            "order did not finish in " + maxTicks + " ticks: state=" + job.state() + " message=" + job.message());
    }

    private static Item singleIngot(String name) {
        return item(name);
    }

    @Test
    void parkedMouldOfOneStepDoesNotBlockTheNextStepOnTheSameMachine() {
        Item ingot = item("mould_ingot");
        Item rod = item("mould_rod");
        Item gear = item("mould_gear");
        Item tool1 = tool("mould_tool_one");
        Item tool2 = tool("mould_tool_two");
        TaughtRecipe first = recipeWithTool("mould_first", "test:mould_machine", rod, ingot, tool1);
        TaughtRecipe second = recipeWithTool("mould_second", "test:mould_machine", gear, rod, tool2);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 1L);
        stock.put(key(tool1), 1L);
        stock.put(key(tool2), 1L);
        CraftPlan plan = plan(stack(gear, 1), 1, stock, first, second);
        assertTrue(
            plan.getSteps()
                .size() >= 2,
            "the plan has two machine steps");

        OrderSafetyWorld world = new OrderSafetyWorld();
        FakeNetwork network = world.network("mould_net", 0, 64, 0);
        network.rawStorage.put(ingot, 1);
        network.rawStorage.put(tool1, 1);
        network.rawStorage.put(tool2, 1);
        FakeMachine machine = machine(world, network, "test:mould_machine", 2, 64, 0, first, second);
        machine.tile.state.cookTicks = 1;
        calculator(world, network, 1, 64, 0, machine);
        FakeHost host = network.host();
        ProcessingOrderJob job = ProcessingOrderJob.create(1L, 0, 64, 0, "player", plan);
        assertNotNull(job);
        assertTrue(job.begin(host));
        long before = world.totalItemsWithJobs(Collections.singletonList(job));
        runUntilFinished(world, host, job, 200);
        assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
        assertEquals(1L, network.rawStorage.count(key(gear)));
        assertEquals(1L, network.rawStorage.count(key(tool1)), "the first parked mould came back");
        assertEquals(1L, network.rawStorage.count(key(tool2)), "the second parked mould came back");
        assertTrue(machine.tile.state.tools.isEmpty(), "no mould is left behind");
        assertEquals(before, world.totalItemsWithJobs(Collections.singletonList(job)));
    }

    @Test
    void parkedMouldInOneMachineIsRecoveredForAnotherMachineThatNeedsIt() {
        Item ingot = item("move_tool_ingot");
        Item rod = item("move_tool_rod");
        Item gear = item("move_tool_gear");
        Item tool = tool("move_tool_mould");
        TaughtRecipe lathe = recipeWithTool("move_lathe", "test:move_lathe", rod, ingot, tool);
        TaughtRecipe press = recipeWithTool("move_press", "test:move_press", gear, rod, tool);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 1L);
        stock.put(key(tool), 1L);
        CraftPlan plan = plan(stack(gear, 1), 1, stock, lathe, press);
        assertEquals(
            2,
            plan.getSteps()
                .size());

        OrderSafetyWorld world = new OrderSafetyWorld();
        FakeNetwork network = world.network("move_tool_net", 0, 64, 0);
        network.rawStorage.put(ingot, 1);
        network.rawStorage.put(tool, 1);
        FakeMachine latheMachine = machine(world, network, "test:move_lathe", 2, 64, 0, lathe);
        latheMachine.tile.state.cookTicks = 1;
        FakeMachine pressMachine = machine(world, network, "test:move_press", 4, 64, 0, press);
        pressMachine.tile.state.cookTicks = 1;
        calculator(world, network, 1, 64, 0, latheMachine);
        calculator(world, network, 3, 64, 0, pressMachine);
        FakeHost host = network.host();
        ProcessingOrderJob job = ProcessingOrderJob.create(2L, 0, 64, 0, "player", plan);
        assertNotNull(job);
        assertTrue(job.begin(host));
        long before = world.totalItemsWithJobs(Collections.singletonList(job));
        runUntilFinished(world, host, job, 200);
        assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
        assertEquals(1L, network.rawStorage.count(key(gear)));
        assertEquals(1L, network.rawStorage.count(key(tool)), "the parked mould reached the second machine and came back");
        assertTrue(latheMachine.tile.state.tools.isEmpty());
        assertTrue(pressMachine.tile.state.tools.isEmpty());
        assertEquals(before, world.totalItemsWithJobs(Collections.singletonList(job)));
    }

    @Test
    void finishingOrderNeverTakesTheMouldFromAMachineAnotherOrderOwns() {
        Item ingotA = item("owner_ingot_a");
        Item ingotB = item("owner_ingot_b");
        Item plateA = item("owner_plate_a");
        Item plateB = item("owner_plate_b");
        Item gearA = item("owner_gear_a");
        Item mould = tool("owner_mould");
        TaughtRecipe recipeA = recipeWithTool("owner_step_a", "test:owner_shared", plateA, ingotA, mould);
        TaughtRecipe recipeB = recipeWithTool("owner_step_b", "test:owner_shared", plateB, ingotB, mould);
        TaughtRecipe recipeOther = recipe("owner_other", "test:owner_other", gearA, plateA);
        Map<ItemKey, Long> stockA = new LinkedHashMap<ItemKey, Long>();
        stockA.put(key(ingotA), 1L);
        stockA.put(key(mould), 1L);
        CraftPlan planA = plan(stack(gearA, 1), 1, stockA, recipeA, recipeOther);
        Map<ItemKey, Long> stockB = new LinkedHashMap<ItemKey, Long>();
        stockB.put(key(ingotB), 1L);
        stockB.put(key(mould), 1L);
        CraftPlan planB = plan(stack(plateB, 1), 1, stockB, recipeB);

        OrderSafetyWorld world = new OrderSafetyWorld();
        FakeNetwork network = world.network("owner_net", 0, 64, 0);
        network.rawStorage.put(ingotA, 1);
        network.rawStorage.put(ingotB, 1);
        network.rawStorage.put(mould, 1);
        FakeMachine machine = machine(world, network, "test:owner_shared", 2, 64, 0, recipeA, recipeB);
        machine.tile.state.cookTicks = 8;
        calculator(world, network, 1, 64, 0, machine);
        FakeHost host = network.host();
        ProcessingOrderJob jobA = ProcessingOrderJob.create(11L, 0, 64, 0, "player", planA);
        assertNotNull(jobA);
        assertTrue(jobA.begin(host));
        int ticks = 0;
        while (!(machine.tile.state.runsFinished >= 1 && jobA.state() == ProcessingOrderJob.State.RUNNING)
            && ticks++ < 100) {
            tick(world, host, jobA);
        }
        assertEquals(1, machine.tile.state.runsFinished, "order A finished its first machine step");
        assertEquals(ProcessingOrderJob.State.RUNNING, jobA.state(), "order A waits for its second machine type");
        assertEquals(1, machine.tile.state.countTool(key(mould)), "the mould stays parked in the machine");

        ProcessingOrderJob jobB = ProcessingOrderJob.create(12L, 0, 64, 0, "player", planB);
        assertNotNull(jobB);
        Map<ItemKey, Long> takeB = new LinkedHashMap<ItemKey, Long>();
        takeB.put(key(ingotB), 1L);
        assertTrue(jobB.begin(host, takeB));
        ticks = 0;
        while (!(machine.tile.state.owner() != null && machine.tile.state.countIngredient(key(ingotB)) > 0
            || machine.tile.state.owner() != null && machine.tile.state.running) && ticks++ < 50) {
            tick(world, host, jobB);
        }
        assertNotNull(machine.tile.state.owner(), "order B claimed the machine and borrowed the mould");
        assertEquals(1, machine.tile.state.countTool(key(mould)));

        assertTrue(jobA.cancel(host));
        tick(world, host, jobA);
        assertEquals(
            1,
            machine.tile.state.countTool(key(mould)),
            "a finishing order must not take a mould out of a machine another order owns");
        assertNotNull(machine.tile.state.owner(), "order B still owns the machine");

        ticks = 0;
        while (!jobB.isFinished() && ticks++ < 200) {
            tick(world, host, jobB);
        }
        assertEquals(ProcessingOrderJob.State.DONE, jobB.state(), jobB.message());
        assertTrue(machine.tile.state.owner() == null, "order B released the machine");

        ticks = 0;
        while (!jobA.isFinished() && ticks++ < 50) {
            world.ticks++;
            jobA.tick(host);
        }
        assertEquals(ProcessingOrderJob.State.CANCELLED, jobA.state(), jobA.message());
        assertEquals(1L, network.rawStorage.count(key(mould)), "the parked mould returned to the network once");
        assertEquals(1L, network.rawStorage.count(key(plateA)), "order A's first output returned");
        assertEquals(1L, network.rawStorage.count(key(plateB)), "order B finished");
        assertEquals(0L, network.rawStorage.count(key(ingotA)));
        assertEquals(0L, network.rawStorage.count(key(ingotB)));
        assertEquals(3L, world.totalItems());
    }

    @Test
    void stalledUseFetchesItsToolAgainFromTheNetwork() {
        Item ingot = item("refetch_ingot");
        Item plate = item("refetch_plate");
        Item mould = tool("refetch_mould");
        TaughtRecipe recipe = recipeWithTool("refetch_recipe", "test:refetch", plate, ingot, mould);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 2L);
        stock.put(key(mould), 1L);
        CraftPlan plan = plan(stack(plate, 2), 2, stock, recipe);

        OrderSafetyWorld world = new OrderSafetyWorld();
        FakeNetwork network = world.network("refetch_net", 0, 64, 0);
        network.rawStorage.put(ingot, 2);
        network.rawStorage.put(mould, 1);
        FakeMachine machine = machine(world, network, "test:refetch", 2, 64, 0, recipe);
        machine.tile.state.cookTicks = 1;
        machine.tile.state.inputCapacity = 1;
        ProcessingSettings settings = new ProcessingSettings();
        settings.setBatchMultiplier(2);
        world.placeCalculator(network, 1, 64, 0, machine, settings, SccTier.BASIC);
        FakeHost host = network.host();
        ProcessingOrderJob job = ProcessingOrderJob.create(13L, 0, 64, 0, "player", plan);
        assertNotNull(job);
        assertTrue(job.begin(host));
        long before = world.totalItemsWithJobs(Collections.singletonList(job));

        tick(world, host, job);
        world.tickMachines();
        assertEquals(1, machine.tile.state.runsFinished, "first run finished with the mould in place");
        assertEquals(1, world.takeToolByPlayer(machine, key(mould)), "player took the mould out by hand");
        assertEquals(0, machine.tile.state.countTool(key(mould)));

        for (int i = 0; i < 5; i++) {
            tick(world, host, job);
            assertEquals(before, world.totalItemsWithJobs(Collections.singletonList(job)), "conserved while stalled");
        }
        assertEquals(ProcessingOrderJob.State.RUNNING, job.state());

        world.returnPlayerItemsToStorage(network);
        int ticks = 0;
        while (!job.isFinished() && ticks++ < 200) {
            tick(world, host, job);
            assertEquals(before, world.totalItemsWithJobs(Collections.singletonList(job)), "conserved while refetching");
        }
        assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
        assertEquals(2L, network.rawStorage.count(key(plate)));
        assertEquals(1L, network.rawStorage.count(key(mould)), "the tool came back after the order");
        assertEquals(0L, network.rawStorage.count(key(ingot)));
        assertTrue(machine.tile.state.tools.isEmpty());
        assertEquals(before, world.totalItemsWithJobs(Collections.singletonList(job)));
    }

    @Test
    void playerTakingAParkedMouldDropsItsLedgerEntryAndFinishesTheOrder() {
        Item ingot = item("hand_ingot");
        Item plate = item("hand_plate");
        Item mould = tool("hand_mould");
        TaughtRecipe recipe = recipeWithTool("hand_recipe", "test:hand", plate, ingot, mould);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 1L);
        stock.put(key(mould), 1L);
        CraftPlan plan = plan(stack(plate, 1), 1, stock, recipe);

        OrderSafetyWorld world = new OrderSafetyWorld();
        FakeNetwork network = world.network("hand_net", 0, 64, 0);
        network.rawStorage.put(ingot, 1);
        network.rawStorage.put(mould, 1);
        FakeMachine machine = machine(world, network, "test:hand", 2, 64, 0, recipe);
        machine.tile.state.cookTicks = 1;
        calculator(world, network, 1, 64, 0, machine);
        FakeHost host = network.host();
        ProcessingOrderJob job = ProcessingOrderJob.create(14L, 0, 64, 0, "player", plan);
        assertNotNull(job);
        assertTrue(job.begin(host));
        long before = world.totalItemsWithJobs(Collections.singletonList(job));
        int ticks = 0;
        while (!(machine.tile.state.runsFinished >= 1 && job.state() == ProcessingOrderJob.State.RETURNING)
            && ticks++ < 100) {
            tick(world, host, job);
        }
        assertEquals(ProcessingOrderJob.State.RETURNING, job.state());
        assertEquals(1, world.takeToolByPlayer(machine, key(mould)), "player lifted the parked mould by hand");

        ticks = 0;
        while (!job.isFinished() && ticks++ < 200) {
            tick(world, host, job);
            assertEquals(before, world.totalItemsWithJobs(Collections.singletonList(job)), "conserved after hand take");
        }
        assertTrue(job.isFinished(), "order must not stay RETURNING for ever: " + job.state());
        assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
        assertEquals(1L, network.rawStorage.count(key(plate)));
        assertEquals(1L, world.player.count(key(mould)), "the player keeps the mould");
        assertEquals(0L, network.rawStorage.count(key(mould)), "the ledger did not invent a second mould");
        assertTrue(machine.tile.state.tools.isEmpty());
        assertEquals(before, world.totalItemsWithJobs(Collections.singletonList(job)));
    }
}
