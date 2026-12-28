package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.tool;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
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
import io.github.miguelsilvaporto.sccport.order.OrderPlanning;
import io.github.miguelsilvaporto.sccport.processing.OrderSafetyWorld.FakeCalculator;
import io.github.miguelsilvaporto.sccport.processing.OrderSafetyWorld.FakeHost;
import io.github.miguelsilvaporto.sccport.processing.OrderSafetyWorld.FakeMachine;
import io.github.miguelsilvaporto.sccport.processing.OrderSafetyWorld.FakeNetwork;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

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
        MachineRecipeSource source = new MachineRecipeSource(RecipeSource.empty(), Arrays.asList(recipes));
        CraftPlan plan = CraftPlanner.plan(target, amount, stock, source, FluidStore.empty(), FluidOption.AUTO);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        return plan;
    }

    static CraftPlan planWithFluids(ItemStack target, long amount, Map<ItemKey, Long> stock, FluidStore fluids,
        TaughtRecipe... recipes) {
        MachineRecipeSource source = new MachineRecipeSource(RecipeSource.empty(), Arrays.asList(recipes));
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
        assertEquals(
            1L,
            network.rawStorage.count(key(tool)),
            "the parked mould reached the second machine and came back");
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
        tick(world, host, jobA);
        tick(world, host, jobA);
        assertNull(machine.tile.state.owner(), "order A left the machine");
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
            assertEquals(
                before,
                world.totalItemsWithJobs(Collections.singletonList(job)),
                "conserved while refetching");
        }
        assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
        assertEquals(2L, network.rawStorage.count(key(plate)));
        assertEquals(1L, network.rawStorage.count(key(mould)), "the tool came back after the order");
        assertEquals(0L, network.rawStorage.count(key(ingot)));
        assertTrue(machine.tile.state.tools.isEmpty());
        assertEquals(before, world.totalItemsWithJobs(Collections.singletonList(job)));
    }

    /** A step with a mould whose result waits for a second machine that does not exist: the mould stays parked. */
    private static final class Parked {

        final OrderSafetyWorld world = new OrderSafetyWorld();
        final FakeNetwork network = world.network("parked_net", 0, 64, 0);
        final FakeHost host = network.host();
        final Item mould;
        final FakeMachine machine;
        ProcessingOrderJob job;
        final long before;

        Parked(String name, int machines) {
            Item ingot = item(name + "_ingot");
            Item plate = item(name + "_plate");
            Item gear = item(name + "_gear");
            mould = tool(name + "_mould");
            TaughtRecipe first = recipeWithTool(name + "_first", "test:" + name, plate, ingot, mould);
            TaughtRecipe second = recipe(name + "_second", "test:" + name + "_missing", gear, plate);
            Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
            stock.put(key(ingot), (long) machines);
            stock.put(key(mould), 1L);
            CraftPlan plan = plan(stack(gear, 1), machines, stock, first, second);
            network.rawStorage.put(ingot, machines);
            network.rawStorage.put(mould, machines);
            FakeMachine last = null;
            for (int i = 0; i < machines; i++) {
                last = machine(world, network, "test:" + name, 32 + i * 16, 64, 1, first);
                last.tile.state.cookTicks = 5;
                calculator(world, network, 32 + i * 16, 64, 0, last);
            }
            machine = last;
            job = ProcessingOrderJob.create(14L, 0, 64, 0, "player", plan);
            assertTrue(job.begin(host));
            before = world.totalItemsWithJobs(Collections.singletonList(job));
            for (int i = 0; i < 40; i++) {
                tick(world, host, job);
            }
            assertEquals(machines, parkedMoulds(), "every machine keeps its mould while the order waits");
        }

        int parkedMoulds() {
            int count = 0;
            for (FakeMachine each : world.machines.values()) {
                count += each.tile.state.countTool(key(mould));
            }
            return count;
        }
    }

    @Test
    void playerTakingAParkedMouldDropsItsLedgerEntryAndFinishesTheOrder() {
        Parked parked = new Parked("hand", 1);
        assertEquals(1, parked.world.takeToolByPlayer(parked.machine, key(parked.mould)));
        assertTrue(parked.job.cancel(parked.host));
        runUntilFinished(parked.world, parked.host, parked.job, 50);
        assertEquals(ProcessingOrderJob.State.CANCELLED, parked.job.state());
        assertEquals(1L, parked.world.player.count(key(parked.mould)), "the player keeps the mould");
        assertEquals(0L, parked.network.rawStorage.count(key(parked.mould)), "no second mould");
        assertEquals(parked.before, parked.world.totalItems());
    }

    @Test
    void mouldsOfMachinesThatAreOnlyUnloadedAreNeverForgotten() {
        Parked parked = new Parked("asleep", 3);
        for (FakeMachine each : parked.world.machines.values()) {
            parked.world.unloadChunkAt(each.x, each.z);
        }
        assertTrue(parked.job.cancel(parked.host));
        for (int i = 0; i < 1000; i++) {
            tick(parked.world, parked.host, parked.job);
        }
        assertEquals(ProcessingOrderJob.State.RETURNING, parked.job.state(), "the order waits for the chunks");
        parked.job = ProcessingOrderJob.readFromNBT(parked.job.writeToNBT());
        for (FakeMachine each : parked.world.machines.values()) {
            parked.world.loadChunkAt(each.x, each.z);
        }
        runUntilFinished(parked.world, parked.host, parked.job, 10);
        assertEquals(3L, parked.network.rawStorage.count(key(parked.mould)));
        assertEquals(0, parked.parkedMoulds());
        assertEquals(parked.before, parked.world.totalItems());
    }

    @Test
    void theWaitForAnUnknownMachineCountsOncePerTickAndNotWhileTheNetworkSleeps() {
        // A host that cannot tell where a machine went, as for an order saved by an older version.
        final Parked parked = new Parked("blind", 3);
        final List<ProcessingOrderHost.MachineSlot> none = Collections.emptyList();
        final boolean[] awake = new boolean[1];
        ProcessingTestHost blind = new ProcessingTestHost(parked.host) {

            @Override
            public List<ProcessingOrderHost.MachineSlot> machines() {
                return none;
            }

            @Override
            public io.github.miguelsilvaporto.sccport.storage.ItemStore storage() {
                return awake[0] ? super.storage() : null;
            }
        };
        assertTrue(parked.job.cancel(blind));
        for (int i = 0; i < 1000; i++) {
            parked.job.tick(blind);
        }
        assertEquals(ProcessingOrderJob.State.RETURNING, parked.job.state(), "time without a network does not count");
        parked.job.tick(parked.host);
        assertEquals(3L, parked.network.rawStorage.count(key(parked.mould)));

        final Parked second = new Parked("blind_awake", 3);
        awake[0] = true;
        ProcessingTestHost seeing = new ProcessingTestHost(second.host) {

            @Override
            public List<ProcessingOrderHost.MachineSlot> machines() {
                return none;
            }
        };
        assertTrue(second.job.cancel(seeing));
        for (int i = 0; i < 150; i++) {
            second.job.tick(seeing);
        }
        assertEquals(ProcessingOrderJob.State.RETURNING, second.job.state(), "150 ticks are 150, not 450");
        for (int i = 0; i < 100; i++) {
            second.job.tick(seeing);
        }
        assertEquals(ProcessingOrderJob.State.CANCELLED, second.job.state(), "and the wait does end");
    }

    /** Passes everything on; what an older host does not know stays unknown. */
    private static class ProcessingTestHost implements ProcessingOrderHost {

        private final ProcessingOrderHost inner;

        ProcessingTestHost(ProcessingOrderHost inner) {
            this.inner = inner;
        }

        @Override
        public int anchorX() {
            return inner.anchorX();
        }

        @Override
        public int anchorY() {
            return inner.anchorY();
        }

        @Override
        public int anchorZ() {
            return inner.anchorZ();
        }

        @Override
        public io.github.miguelsilvaporto.sccport.storage.ItemStore storage() {
            return inner.storage();
        }

        @Override
        public List<ProcessingOrderHost.MachineSlot> machines() {
            return inner.machines();
        }

        @Override
        public void progress(int x, int y, int z, boolean working, String status, String message, long delivered,
            long target, long runsDone, long runsPlanned) {}

        @Override
        public void clearProgress(int x, int y, int z) {}
    }

    /** One item recipe, some machines in chunks of their own, one order in the middle of its work. */
    private static final class Working {

        final OrderSafetyWorld world = new OrderSafetyWorld();
        final FakeNetwork network = world.network("working_net", 0, 64, 0);
        final FakeHost host = network.host();
        final Item ingot;
        final Item plate;
        final TaughtRecipe recipe;
        final List<FakeMachine> machines = new ArrayList<FakeMachine>();
        final List<FakeCalculator> calculators = new ArrayList<FakeCalculator>();
        ProcessingOrderJob job;
        final long before;

        Working(String name, int machineCount, int runs) {
            ingot = item(name + "_ingot");
            plate = item(name + "_plate");
            recipe = recipe(name, "test:" + name, plate, ingot);
            Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
            stock.put(key(ingot), (long) runs);
            CraftPlan plan = plan(stack(plate, 1), runs, stock, recipe);
            network.rawStorage.put(ingot, runs);
            for (int i = 0; i < machineCount; i++) {
                FakeMachine machine = machine(world, network, "test:" + name, 32 + i * 16, 64, 1, recipe);
                machine.tile.state.cookTicks = 10;
                machines.add(machine);
                calculators.add(calculator(world, network, 32 + i * 16, 64, 0, machine));
            }
            job = ProcessingOrderJob.create(20L, 0, 64, 0, "player", plan);
            assertTrue(job.begin(host));
            before = world.totalItemsWithJobs(Collections.singletonList(job));
        }

        void ticks(int count) {
            for (int i = 0; i < count; i++) {
                tick(world, host, job);
                conserved();
            }
        }

        void conserved() {
            assertEquals(before, world.totalItemsWithJobs(Collections.singletonList(job)), "tick " + world.ticks);
        }

        void restart() {
            NBTTagCompound saved = job.writeToNBT();
            world.restart();
            OrderShare.clear();
            job = ProcessingOrderJob.readFromNBT(saved);
        }

        void finish(ProcessingOrderJob.State state, long ingots, long plates) {
            int left = 300;
            while (!job.isFinished() && left-- > 0) {
                ticks(1);
            }
            assertEquals(state, job.state(), job.message());
            assertEquals(ingots, network.rawStorage.count(key(ingot)), "ingots");
            assertEquals(plates, network.rawStorage.count(key(plate)), "plates");
            assertEquals(before, world.totalItems());
        }
    }

    // --- defect 4: a chunk is unloaded and loaded again without a restart

    @Test
    void anOrderGoesOnAfterTheChunkOfItsMachineWasUnloadedAndLoadedAgain() {
        for (boolean multiblock : new boolean[] { false, true }) {
            Working work = new Working("reload" + multiblock, 1, 3);
            work.machines.get(0).identityIsId = multiblock;
            work.ticks(5);
            work.world.unloadChunkAt(32, 0);
            work.ticks(30);
            work.world.loadChunkAt(32, 0);
            work.finish(ProcessingOrderJob.State.DONE, 0L, 3L);
        }
    }

    @Test
    void aCancelTakesNothingFromTheDeadTileOfAnUnloadedChunk() {
        for (boolean multiblock : new boolean[] { false, true }) {
            Working work = new Working("reload_cancel" + multiblock, 1, 3);
            FakeMachine machine = work.machines.get(0);
            machine.identityIsId = multiblock;
            machine.tile.state.autoStart = false;
            work.ticks(3);
            assertEquals(1, machine.tile.state.countIngredient(key(work.ingot)));
            work.world.unloadChunkAt(32, 0);
            work.ticks(3);
            work.world.loadChunkAt(32, 0);
            assertTrue(work.job.cancel(work.host));
            work.finish(ProcessingOrderJob.State.CANCELLED, 3L, 0L);
            assertEquals(0, machine.tile.state.totalItems(), "the real machine is empty");
        }
    }

    @Test
    void aSingleCalculatorRebindsToTheNewTileToo() {
        Working work = new Working("reload_single", 1, 2);
        FakeMachine machine = work.machines.get(0);
        ProcessingEngine engine = new ProcessingEngine(work.network.rawStorage);
        work.network.rawStorage.put(work.ingot, 2);
        machine.tile.state.autoStart = false;
        assertTrue(engine.start(work.recipe, 2));
        tickEngine(work, engine);
        assertEquals(1, machine.tile.state.countIngredient(key(work.ingot)));
        work.world.unloadChunkAt(32, 0);
        work.world.loadChunkAt(32, 0);
        assertTrue(engine.cancel());
        tickEngine(work, engine);
        assertTrue(engine.isFinished());
        assertEquals(0, machine.tile.state.totalItems(), "taken from the real machine");
        assertEquals(2L, work.network.rawStorage.count(key(work.ingot)));
    }

    private static void tickEngine(Working work, ProcessingEngine engine) {
        ProcessingOrderHost.MachineSlot slot = work.host.machines()
            .get(0);
        engine.tickOffers(
            Collections.singletonList(new ProcessingEngine.Offer(slot.target, slot.settings, false).at(slot)));
        work.world.tickMachines();
    }

    // --- defect 5: a restart in the middle of a cancel

    @Test
    void aRestartInTheMiddleOfACancelForgetsNothing() {
        Working work = new Working("restart_cancel", 1, 3);
        work.ticks(3);
        assertTrue(work.job.cancel(work.host));
        work.ticks(1);
        assertFalse(work.job.isFinished(), "the machine is still working");
        work.world.unloadChunkAt(32, 0);
        work.restart();
        work.ticks(5);
        assertFalse(work.job.isFinished(), "the order waits for the chunk of its machine");
        work.world.loadChunkAt(32, 0);
        work.finish(ProcessingOrderJob.State.CANCELLED, 2L, 1L);
        assertEquals(0, work.machines.get(0).tile.state.totalItems());
    }

    // --- defect 8: two fluids, the second one short

    @Test
    void aShortSecondFluidRollsTheRunBackAndTheOrderWaitsForMore() {
        Item ingot = item("two_fluid_ingot");
        Item plate = item("two_fluid_plate");
        Fluid water = new Fluid("two_fluid_water");
        Fluid acid = new Fluid("two_fluid_acid");
        FluidNames.nameOf(water);
        FluidNames.nameOf(acid);
        FluidKey waterKey = FluidKey.of(water, null);
        FluidKey acidKey = FluidKey.of(acid, null);
        TaughtRecipe recipe = new TaughtRecipe(
            "two_fluid",
            "test:two_fluid",
            key(plate),
            1,
            Collections.singletonList(RecipeIngredient.of(stack(ingot, 1), 1)),
            Arrays.asList(new RecipeFluid(waterKey, 100), new RecipeFluid(acidKey, 100)),
            null,
            Collections.<RecipeFluid>emptyList(),
            false);
        OrderSafetyWorld world = new OrderSafetyWorld();
        FakeNetwork network = world.network("two_fluid_net", 0, 64, 0);
        network.rawStorage.put(ingot, 2);
        network.rawFluids.put(waterKey, 200);
        network.rawFluids.put(acidKey, 200);
        FakeMachine machine = machine(world, network, "test:two_fluid", 2, 64, 1, recipe);
        calculator(world, network, 2, 64, 0, machine);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 2L);
        CraftPlan plan = planWithFluids(stack(plate, 1), 2, stock, network.rawFluids, recipe);
        ProcessingOrderJob job = ProcessingOrderJob.create(30L, 0, 64, 0, "player", plan);
        FakeHost host = network.host();
        assertTrue(job.begin(host));
        tick(world, host, job);
        // somebody else empties the second tank while the first run is working
        assertEquals(100L, network.rawFluids.drain(acidKey, 100, false));
        for (int i = 0; i < 60; i++) {
            tick(world, host, job);
        }
        assertEquals(ProcessingOrderJob.State.RUNNING, job.state(), "the order waits: " + job.message());
        assertEquals(0, machine.tile.state.totalFluids(), "nothing half loaded stays in the machine");
        assertEquals(100L, network.rawFluids.getAmount(waterKey), "the first fluid came back");
        network.rawFluids.put(acidKey, 100);
        runUntilFinished(world, host, job, 100);
        assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
        assertEquals(2L, network.rawStorage.count(key(plate)));
        assertEquals(0L, world.totalFluids());
    }

    // --- defect 1, between two orders

    @Test
    void twoOrdersWithTheMouldsOfEachOtherDoNotBlockEachOther() {
        twoOrdersAgainstEachOther("cross_tool", true);
    }

    @Test
    void twoOrdersWithTheirMouldsInTheMachinesOfEachOtherDoNotBlockEachOther() {
        twoOrdersAgainstEachOther("cross_machine", false);
    }

    /** Each order parks its mould first; then it needs the mould, or the machine, that the other one holds. */
    private static void twoOrdersAgainstEachOther(String name, boolean sameMoulds) {
        String left = "test:" + name + "_left";
        String right = "test:" + name + "_right";
        Item ingotA = item(name + "_ingot_a");
        Item ingotB = item(name + "_ingot_b");
        Item midA = item(name + "_mid_a");
        Item midB = item(name + "_mid_b");
        Item endA = item(name + "_end_a");
        Item endB = item(name + "_end_b");
        Item one = tool(name + "_mould_one");
        Item two = tool(name + "_mould_two");
        TaughtRecipe a1 = recipeWithTool(name + "_a1", left, midA, ingotA, one);
        TaughtRecipe a2 = sameMoulds ? recipeWithTool(name + "_a2", "test:" + name + "_third", endA, midA, two)
            : recipe(name + "_a2", right, endA, midA);
        TaughtRecipe b1 = recipeWithTool(name + "_b1", right, midB, ingotB, two);
        TaughtRecipe b2 = sameMoulds ? recipeWithTool(name + "_b2", "test:" + name + "_fourth", endB, midB, one)
            : recipe(name + "_b2", left, endB, midB);
        OrderSafetyWorld world = new OrderSafetyWorld();
        FakeNetwork network = world.network(name, 0, 64, 0);
        network.rawStorage.put(ingotA, 1);
        network.rawStorage.put(ingotB, 1);
        network.rawStorage.put(one, 1);
        network.rawStorage.put(two, 1);
        List<String> kinds = Arrays.asList(left, right, "test:" + name + "_third", "test:" + name + "_fourth");
        for (int i = 0; i < 4; i++) {
            FakeMachine machine = machine(world, network, kinds.get(i), 2 + i * 2, 64, 1);
            for (TaughtRecipe recipe : Arrays.asList(a1, a2, b1, b2)) {
                if (recipe.machineType()
                    .equals(kinds.get(i))) {
                    machine.tile.state.attach(recipe);
                }
            }
            calculator(world, network, 2 + i * 2, 64, 0, machine);
        }
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingotA), 1L);
        stock.put(key(ingotB), 1L);
        stock.put(key(one), 1L);
        stock.put(key(two), 1L);
        FakeHost host = network.host();
        ProcessingOrderJob first = ProcessingOrderJob
            .create(41L, 0, 64, 0, "player", plan(stack(endA, 1), 1, stock, a1, a2));
        ProcessingOrderJob second = ProcessingOrderJob
            .create(42L, 0, 64, 0, "player", plan(stack(endB, 1), 1, stock, b1, b2));
        assertTrue(first.begin(host, Collections.singletonMap(key(ingotA), Long.valueOf(1L))));
        assertTrue(second.begin(host, Collections.singletonMap(key(ingotB), Long.valueOf(1L))));
        for (int i = 0; i < 1000 && !(first.isFinished() && second.isFinished()); i++) {
            tick(world, host, first, second);
        }
        assertEquals(ProcessingOrderJob.State.DONE, first.state(), first.message());
        assertEquals(ProcessingOrderJob.State.DONE, second.state(), second.message());
        assertEquals(4L, world.totalItems());
        assertEquals(1L, network.rawStorage.count(key(one)));
        assertEquals(1L, network.rawStorage.count(key(two)));
    }

    // --- defect 6: the calculator is broken or turned while its machine still stands

    @Test
    void otherMachinesTakeOverWhenACalculatorIsBroken() {
        Working work = new Working("broken_calc", 2, 40);
        work.ticks(5);
        work.world.breakCalculator(work.calculators.get(0));
        int left = 900;
        while (!work.job.isFinished() && left-- > 0) {
            work.ticks(1);
        }
        work.finish(ProcessingOrderJob.State.DONE, 0L, 40L);
        assertEquals(0, work.machines.get(0).tile.state.totalItems());
        assertTrue(work.machines.get(0).tile.state.runsFinished <= 1, "no new run without a calculator");
    }

    @Test
    void anUnstartedRunIsTakenOutOfAMachineWithoutCalculator() {
        Working work = new Working("broken_idle", 1, 3);
        work.machines.get(0).tile.state.autoStart = false;
        work.ticks(3);
        work.world.breakCalculator(work.calculators.get(0));
        work.ticks(3);
        assertEquals(0, work.machines.get(0).tile.state.totalItems());
        assertEquals(
            3L,
            work.job.stock()
                .count(key(work.ingot)));
        work.machines.get(0).tile.state.autoStart = true;
        work.ticks(20);
        assertEquals(ProcessingOrderJob.State.RUNNING, work.job.state());
        work.world.putCalculatorBack(work.calculators.get(0));
        work.finish(ProcessingOrderJob.State.DONE, 0L, 3L);
    }

    @Test
    void aCancelWithoutTheCalculatorGivesEverythingBack() {
        for (boolean restart : new boolean[] { false, true }) {
            Working work = new Working("broken_cancel" + restart, 1, 3);
            work.ticks(3);
            work.world.breakCalculator(work.calculators.get(0));
            if (restart) {
                work.restart();
            }
            assertTrue(work.job.cancel(work.host));
            work.finish(ProcessingOrderJob.State.CANCELLED, 2L, 1L);
            assertEquals(0, work.machines.get(0).tile.state.totalItems());
        }
    }

    /** Seen in the real game: this must stay. */
    @Test
    void anOrderWaitsForItsBrokenCalculatorAndGoesOnWhenItIsPutBack() {
        Working work = new Working("broken_back", 1, 3);
        work.ticks(5);
        work.world.breakCalculator(work.calculators.get(0));
        work.ticks(100);
        assertEquals(ProcessingOrderJob.State.RUNNING, work.job.state());
        work.world.putCalculatorBack(work.calculators.get(0));
        work.finish(ProcessingOrderJob.State.DONE, 0L, 3L);
    }

    @Test
    void aCalculatorTurnedToAnotherMachineOfTheSameKindLeavesNothingInTheFirst() {
        Working work = new Working("turned", 1, 3);
        FakeMachine other = machine(work.world, work.network, "test:turned", 32, 64, 3, work.recipe);
        work.ticks(3);
        work.world.turnCalculator(work.calculators.get(0), other);
        work.finish(ProcessingOrderJob.State.DONE, 0L, 3L);
        assertEquals(0, work.machines.get(0).tile.state.totalItems());
        assertEquals(0, other.tile.state.totalItems());
    }

    @Test
    void aMouldParkedInAMachineWithoutCalculatorComesBack() {
        Parked parked = new Parked("parked_broken", 1);
        for (FakeCalculator each : parked.world.calculators.values()) {
            parked.world.breakCalculator(each);
        }
        assertTrue(parked.job.cancel(parked.host));
        runUntilFinished(parked.world, parked.host, parked.job, 10);
        assertEquals(1L, parked.network.rawStorage.count(key(parked.mould)));
        assertEquals(parked.before, parked.world.totalItems());
    }

    @Test
    void aMachineBrokenWhileTheOrderDidNotSeeItEndsTheOrder() {
        Working work = new Working("gone", 1, 3);
        work.ticks(3);
        work.restart();
        work.world.breakMachine(work.machines.get(0), true);
        work.finish(ProcessingOrderJob.State.FAILED, 3L, 0L);
    }

    @Test
    void aMachineReplacedWhileTheNetworkSleptAfterARestartEndsTheOrder() {
        Working work = new Working("replaced", 1, 3);
        work.ticks(3);
        work.world.unloadChunkAt(0, 0);
        work.restart();
        work.ticks(3);
        work.world.breakMachine(work.machines.get(0), true);
        work.world.putMachineBack(work.machines.get(0));
        work.world.loadChunkAt(0, 0);
        work.finish(ProcessingOrderJob.State.FAILED, 3L, 0L);
    }

    // --- defect 7: machines are shared inside one network, and only by orders that can use them

    @Test
    void anOrderThatNoMachineAcceptsTakesNoShareOfTheMachines() {
        Working work = new Working("share", 4, 64);
        TaughtRecipe refused = recipe("share_refused", "test:share", item("share_other"), item("share_other_in"));
        for (FakeMachine machine : work.machines) {
            machine.refused = refused;
        }
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        ItemKey input = refused.ingredients()
            .get(0)
            .item();
        stock.put(input, 8L);
        work.network.rawStorage.put(input.toStack(8));
        ProcessingOrderJob other = ProcessingOrderJob.create(
            21L,
            0,
            64,
            0,
            "somebody",
            plan(
                refused.output()
                    .toStack(1),
                8,
                stock,
                refused));
        assertTrue(other.begin(work.host));
        for (int i = 0; i < 5; i++) {
            tick(work.world, work.host, other, work.job);
        }
        assertEquals(
            4,
            work.job.machineUses()
                .size(),
            "all four machines work for the only order that can use them");
    }

    // --- defect 11: one special item, two machines, several runs each

    @Test
    void oneSpecialItemServesTwoMachinesWithoutAStall() {
        for (boolean special : new boolean[] { true, false }) {
            String name = "one_special" + special;
            Item ingot = item(name + "_ingot");
            Item plate = item(name + "_plate");
            Item lens = tool(name + "_lens");
            TaughtRecipe recipe = special ? recipeWithSpecial(name, "test:" + name, plate, ingot, lens)
                : recipeWithTool(name, "test:" + name, plate, ingot, lens);
            OrderSafetyWorld world = new OrderSafetyWorld();
            FakeNetwork network = world.network(name, 0, 64, 0);
            network.rawStorage.put(ingot, 64);
            network.rawStorage.put(lens, 1);
            for (int i = 0; i < 2; i++) {
                FakeMachine machine = machine(world, network, "test:" + name, 2 + i, 64, 1, recipe);
                calculator(world, network, 2 + i, 64, 0, machine);
            }
            Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
            stock.put(key(ingot), 64L);
            stock.put(key(lens), 1L);
            FakeHost host = network.host();
            ProcessingOrderJob job = ProcessingOrderJob
                .create(50L, 0, 64, 0, "player", plan(stack(plate, 1), 64, stock, recipe));
            assertTrue(job.begin(host));
            runUntilFinished(world, host, job, 1000);
            assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
            assertEquals(64L, network.rawStorage.count(key(plate)));
            assertEquals(1L, network.rawStorage.count(key(lens)));
            assertEquals(65L, world.totalItems());
        }
    }

    // --- finished pieces reach the network as they are made

    @Test
    void finishedTargetsReachTheNetworkAsEachRunFinishes() {
        Item ingot = item("deliver_run_ingot");
        Item glass = item("deliver_run_glass");
        TaughtRecipe recipe = recipe("deliver_run", "test:deliver_run", glass, ingot);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 4L);
        CraftPlan plan = plan(stack(glass, 1), 4, stock, recipe);
        OrderSafetyWorld world = new OrderSafetyWorld();
        FakeNetwork network = world.network("deliver_run_net", 0, 64, 0);
        network.rawStorage.put(ingot, 4);
        FakeMachine machine = machine(world, network, "test:deliver_run", 2, 64, 1, recipe);
        machine.tile.state.cookTicks = 2;
        calculator(world, network, 2, 64, 0, machine);
        FakeHost host = network.host();
        ProcessingOrderJob job = ProcessingOrderJob.create(60L, 0, 64, 0, "player", plan);
        assertNotNull(job);
        assertTrue(job.begin(host));
        long before = world.totalItemsWithJobs(Collections.singletonList(job));
        for (int expected = 1; expected <= 4; expected++) {
            int left = 200;
            while (network.rawStorage.count(key(glass)) < expected && left-- > 0) {
                tick(world, host, job);
                assertEquals(before, world.totalItemsWithJobs(Collections.singletonList(job)));
            }
            assertEquals(expected, network.rawStorage.count(key(glass)), "storage grows to " + expected);
            assertEquals(expected, job.delivered(), "delivered progress at " + expected);
            assertEquals(
                0L,
                job.stock()
                    .count(key(glass)),
                "delivered glass waits in the network, not the job");
            if (expected < 4) {
                assertFalse(job.isFinished(), "the order is still running after " + expected + " of 4");
            }
        }
        runUntilFinished(world, host, job, 50);
        assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
        assertEquals(4L, job.delivered());
        assertEquals(4L, network.rawStorage.count(key(glass)));
        assertTrue(
            job.stock()
                .isEmpty());
        assertEquals(before, world.totalItems());
    }

    @Test
    void finishedTargetsWaitInTheOrderWhenStorageIsFullAndAreTriedAgain() {
        Item ingot = item("deliver_full_ingot");
        Item glass = item("deliver_full_glass");
        TaughtRecipe recipe = recipe("deliver_full", "test:deliver_full", glass, ingot);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 4L);
        CraftPlan plan = plan(stack(glass, 1), 4, stock, recipe);
        OrderSafetyWorld world = new OrderSafetyWorld();
        FakeNetwork network = world.network("deliver_full_net", 0, 64, 0);
        network.rawStorage.put(ingot, 4);
        network.storageFull = true;
        FakeMachine machine = machine(world, network, "test:deliver_full", 2, 64, 1, recipe);
        machine.tile.state.cookTicks = 1;
        calculator(world, network, 2, 64, 0, machine);
        FakeHost host = network.host();
        ProcessingOrderJob job = ProcessingOrderJob.create(61L, 0, 64, 0, "player", plan);
        assertNotNull(job);
        assertTrue(job.begin(host));
        long before = world.totalItemsWithJobs(Collections.singletonList(job));
        int left = 200;
        while (network.rawStorage.count(key(glass)) == 0L && job.state() == ProcessingOrderJob.State.RUNNING
            && left-- > 0) {
            tick(world, host, job);
            assertEquals(before, world.totalItemsWithJobs(Collections.singletonList(job)));
        }
        assertEquals(0L, network.rawStorage.count(key(glass)), "nothing fits into the full storage");
        assertEquals(
            4L,
            job.stock()
                .count(key(glass)),
            "all four finished pieces wait in the order");
        assertEquals(ProcessingOrderJob.State.RETURNING, job.state(), "the order waits for room");
        assertEquals(4L, job.delivered());
        network.storageFull = false;
        runUntilFinished(world, host, job, 20);
        assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
        assertEquals(4L, network.rawStorage.count(key(glass)));
        assertEquals(4L, job.delivered());
        assertEquals(before, world.totalItemsWithJobs(Collections.singletonList(job)));
    }

    @Test
    void piecesDeliveredBeforeACancelStayWithThePlayer() {
        Item ingot = item("deliver_cancel_ingot");
        Item glass = item("deliver_cancel_glass");
        TaughtRecipe recipe = recipe("deliver_cancel", "test:deliver_cancel", glass, ingot);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 4L);
        CraftPlan plan = plan(stack(glass, 1), 4, stock, recipe);
        OrderSafetyWorld world = new OrderSafetyWorld();
        FakeNetwork network = world.network("deliver_cancel_net", 0, 64, 0);
        network.rawStorage.put(ingot, 4);
        FakeMachine machine = machine(world, network, "test:deliver_cancel", 2, 64, 1, recipe);
        machine.tile.state.cookTicks = 1;
        calculator(world, network, 2, 64, 0, machine);
        FakeHost host = network.host();
        ProcessingOrderJob job = ProcessingOrderJob.create(62L, 0, 64, 0, "player", plan);
        assertNotNull(job);
        assertTrue(job.begin(host));
        long before = world.totalItemsWithJobs(Collections.singletonList(job));
        int left = 200;
        while (network.rawStorage.count(key(glass)) < 2L && left-- > 0) {
            tick(world, host, job);
            assertEquals(before, world.totalItemsWithJobs(Collections.singletonList(job)));
        }
        assertEquals(2L, network.rawStorage.count(key(glass)));
        assertEquals(2L, job.delivered());
        assertTrue(job.cancel(host));
        runUntilFinished(world, host, job, 50);
        assertEquals(ProcessingOrderJob.State.CANCELLED, job.state(), job.message());
        assertEquals(2L, network.rawStorage.count(key(glass)), "the two delivered pieces stay with the player");
        assertEquals(2L, network.rawStorage.count(key(ingot)), "the unused ingots come back");
        assertEquals(2L, job.delivered(), "progress keeps what was really delivered");
        assertTrue(
            job.stock()
                .isEmpty());
        assertEquals(before, world.totalItems());
    }

    @Test
    void savedAndLoadedOrderDoesNotDeliverTwoPiecesTwice() {
        Item ingot = item("deliver_load_ingot");
        Item glass = item("deliver_load_glass");
        TaughtRecipe recipe = recipe("deliver_load", "test:deliver_load", glass, ingot);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 4L);
        CraftPlan plan = plan(stack(glass, 1), 4, stock, recipe);
        OrderSafetyWorld world = new OrderSafetyWorld();
        FakeNetwork network = world.network("deliver_load_net", 0, 64, 0);
        network.rawStorage.put(ingot, 4);
        FakeMachine machine = machine(world, network, "test:deliver_load", 2, 64, 1, recipe);
        machine.tile.state.cookTicks = 1;
        calculator(world, network, 2, 64, 0, machine);
        FakeHost host = network.host();
        ProcessingOrderJob job = ProcessingOrderJob.create(63L, 0, 64, 0, "player", plan);
        assertNotNull(job);
        assertTrue(job.begin(host));
        long before = world.totalItemsWithJobs(Collections.singletonList(job));
        int left = 200;
        while (network.rawStorage.count(key(glass)) < 2L && left-- > 0) {
            tick(world, host, job);
        }
        assertEquals(2L, network.rawStorage.count(key(glass)));
        NBTTagCompound saved = job.writeToNBT();
        world.restart();
        OrderShare.clear();
        job = ProcessingOrderJob.readFromNBT(saved);
        assertNotNull(job);
        assertEquals(2L, job.delivered());
        assertEquals(2L, network.rawStorage.count(key(glass)));
        runUntilFinished(world, host, job, 100);
        assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
        assertEquals(4L, network.rawStorage.count(key(glass)), "each of the four pieces reached storage once");
        assertEquals(4L, job.delivered());
        assertTrue(
            job.stock()
                .isEmpty());
        assertEquals(before, world.totalItemsWithJobs(Collections.singletonList(job)));
    }

    @Test
    void finishedTableStepsReachTheNetworkInTheSameTick() {
        Item cobble = item("deliver_table_cobble");
        Item sand = item("deliver_table_sand");
        Item glass = item("deliver_table_glass");
        TaughtRecipe sandRecipe = recipe("deliver_table_sand", "test:deliver_table_machine", sand, cobble);
        RecipeSource table = new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey output) {
                if (key(glass).equals(output)) {
                    return Collections.singletonList(CraftRecipe.of(stack(glass, 1), Ingredient.of(stack(sand, 1))));
                }
                return Collections.emptyList();
            }
        };
        MachineRecipeSource source = new MachineRecipeSource(table, Collections.singletonList(sandRecipe));
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(cobble), 4L);
        CraftPlan plan = CraftPlanner.plan(stack(glass, 1), 4, stock, source, FluidStore.empty(), FluidOption.AUTO);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertEquals(
            2,
            plan.getSteps()
                .size());
        OrderSafetyWorld world = new OrderSafetyWorld();
        FakeNetwork network = world.network("deliver_table_net", 0, 64, 0);
        network.rawStorage.put(cobble, 4);
        FakeMachine machine = machine(world, network, "test:deliver_table_machine", 2, 64, 1, sandRecipe);
        machine.tile.state.cookTicks = 2;
        calculator(world, network, 2, 64, 0, machine);
        FakeHost host = network.host();
        ProcessingOrderJob job = ProcessingOrderJob.create(64L, 0, 64, 0, "player", plan);
        assertNotNull(job);
        assertTrue(job.begin(host));
        long before = world.totalItemsWithJobs(Collections.singletonList(job));
        for (int expected = 1; expected <= 4; expected++) {
            int left = 200;
            while (network.rawStorage.count(key(glass)) < expected && left-- > 0) {
                tick(world, host, job);
                assertEquals(before, world.totalItemsWithJobs(Collections.singletonList(job)));
            }
            assertEquals(expected, network.rawStorage.count(key(glass)), "table step delivers glass " + expected);
            assertEquals(
                0L,
                job.stock()
                    .count(key(glass)),
                "no glass waits in the job stock");
            if (expected < 4) {
                assertFalse(job.isFinished());
            }
        }
        runUntilFinished(world, host, job, 50);
        assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
        assertEquals(4L, job.delivered());
        assertEquals(4L, network.rawStorage.count(key(glass)));
        assertTrue(
            job.stock()
                .isEmpty());
        assertEquals(before, world.totalItems());
    }

    @Test
    void targetUsedAsIngredientIsKeptBackOnlyAsLongAsTheOrderNeedsIt() {
        Item ingot = item("deliver_seed_ingot");
        Item mid = item("deliver_seed_mid");
        Item target = item("deliver_seed_target");
        TaughtRecipe self = new TaughtRecipe(
            "deliver_seed_self",
            "test:deliver_seed",
            key(target),
            2,
            Arrays.asList(RecipeIngredient.of(stack(target, 1), 1), RecipeIngredient.of(stack(mid, 1), 1)));
        RecipeSource table = new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey output) {
                if (key(mid).equals(output)) {
                    return Collections.singletonList(CraftRecipe.of(stack(mid, 1), Ingredient.of(stack(ingot, 1))));
                }
                return Collections.emptyList();
            }
        };
        MachineRecipeSource source = new MachineRecipeSource(table, Collections.singletonList(self));
        Map<ItemKey, Long> live = new LinkedHashMap<ItemKey, Long>();
        live.put(key(ingot), 4L);
        live.put(key(target), 1L);
        Map<ItemKey, Long> seeds = new LinkedHashMap<ItemKey, Long>();
        seeds.put(key(target), 1L);
        CraftPlan plan = OrderPlanning.planCraft(
            stack(target, 1),
            4,
            live,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            seeds,
            Collections.<ItemKey>emptySet());
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertEquals(
            2,
            plan.getSteps()
                .size(),
            "table step for the mid item and self-consuming target step");

        OrderSafetyWorld world = new OrderSafetyWorld();
        FakeNetwork network = world.network("deliver_seed_net", 0, 64, 0);
        network.rawStorage.put(ingot, 4);
        network.rawStorage.put(target, 1);
        FakeMachine machine = machine(world, network, "test:deliver_seed", 2, 64, 1, self);
        machine.tile.state.cookTicks = 2;
        calculator(world, network, 2, 64, 0, machine);
        FakeHost host = network.host();
        ProcessingOrderJob job = ProcessingOrderJob.create(65L, 0, 64, 0, "player", plan);
        assertNotNull(job);
        assertTrue(job.begin(host));
        long before = world.totalItemsWithJobs(Collections.singletonList(job));
        boolean lastStepStarted = false;
        Set<Long> storageCounts = new LinkedHashSet<Long>();
        int ticks = 0;
        while (!job.isFinished() && ticks++ < 500) {
            tick(world, host, job);
            assertEquals(before, world.totalItemsWithJobs(Collections.singletonList(job)));
            if (job.stepIndex() >= 1) {
                lastStepStarted = true;
            }
            if (lastStepStarted && job.state() == ProcessingOrderJob.State.RUNNING) {
                assertTrue(
                    job.stock()
                        .count(key(target)) <= 1L,
                    "only the seed waits in the order, not finished pieces");
                storageCounts.add(Long.valueOf(network.rawStorage.count(key(target))));
            }
        }
        assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
        assertEquals(4L, job.delivered());
        assertEquals(5L, network.rawStorage.count(key(target)), "one seed came back and four were made");
        assertTrue(
            job.stock()
                .isEmpty());
        assertEquals(before, world.totalItems());
        assertTrue(lastStepStarted);
        assertTrue(
            storageCounts.contains(Long.valueOf(1L)),
            "the first net piece reached storage while running: " + storageCounts);
        assertTrue(
            storageCounts.contains(Long.valueOf(2L)),
            "the second net piece reached storage while running: " + storageCounts);
        assertTrue(
            storageCounts.contains(Long.valueOf(3L)),
            "the third net piece reached storage while running: " + storageCounts);
    }
}
