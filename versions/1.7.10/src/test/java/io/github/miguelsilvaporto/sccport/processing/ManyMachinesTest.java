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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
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
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.TestFluidStore;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.TestStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;

/** One order shares a step over every free machine of the right kind and runs steps as a graph. */
class ManyMachinesTest {

    @BeforeEach
    void clearShareState() {
        OrderShare.clear();
    }

    static final class MultiHost implements ProcessingOrderHost {

        final TestStore storage = new TestStore();
        final TestFluidStore fluids = new TestFluidStore();
        final List<MachineSlot> slots = new ArrayList<MachineSlot>();
        int clearCalls;
        long ticks;
        long lastJobEta = -1L;
        int lastJobMachines;
        List<ProcessingOrderJob.MachineUseView> lastJobMachineViews = Collections.emptyList();
        int accelerators;

        @Override
        public int accelerators() {
            return accelerators;
        }

        @Override
        public long worldTicks() {
            return ticks;
        }

        @Override
        public int anchorX() {
            return 10;
        }

        @Override
        public int anchorY() {
            return 64;
        }

        @Override
        public int anchorZ() {
            return 0;
        }

        @Override
        public ItemStore storage() {
            return storage;
        }

        @Override
        public FluidStore fluids() {
            return fluids;
        }

        @Override
        public List<MachineSlot> machines() {
            return new ArrayList<MachineSlot>(slots);
        }

        @Override
        public void progress(int x, int y, int z, boolean working, String status, String message, long delivered,
            long target, long runsDone, long runsPlanned) {}

        @Override
        public void progressJob(int x, int y, int z, long etaTicks, int stepMachines,
            List<ProcessingOrderJob.MachineUseView> machines) {
            lastJobEta = etaTicks;
            lastJobMachines = stepMachines;
            lastJobMachineViews = machines == null ? Collections.<ProcessingOrderJob.MachineUseView>emptyList()
                : machines;
        }

        @Override
        public void clearProgress(int x, int y, int z) {
            clearCalls++;
        }
    }

    static TaughtRecipe recipe(String id, String machineType, Item out, Item in) {
        return new TaughtRecipe(
            id,
            machineType,
            key(out),
            1,
            Collections.singletonList(RecipeIngredient.of(stack(in, 1), 1)));
    }

    static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, TaughtRecipe recipe) {
        MachineRecipeSource source = new MachineRecipeSource(RecipeSource.empty(), Collections.singletonList(recipe));
        CraftPlan plan = CraftPlanner.plan(target, amount, stock, source, FluidStore.empty(), FluidOption.AUTO);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        return plan;
    }

    static long totalItems(MultiHost host, ProcessingOrderJob job, List<FaithfulMachine> machines) {
        long total = 0L;
        for (Long value : host.storage.list()
            .values()) {
            total += value == null ? 0L : value.longValue();
        }
        for (Long value : job.stock()
            .list()
            .values()) {
            total += value == null ? 0L : value.longValue();
        }
        for (Map.Entry<ItemKey, Long> entry : job.pendingItems()
            .entrySet()) {
            total += entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
        }
        for (FaithfulMachine machine : machines) {
            total += machine.totalItems();
        }
        return total;
    }

    static void tickRound(MultiHost host, List<FaithfulMachine> machines, ProcessingOrderJob... jobs) {
        host.ticks++;
        for (ProcessingOrderJob job : jobs) {
            if (!job.isFinished()) {
                job.tick(host);
            }
        }
        for (FaithfulMachine machine : machines) {
            machine.tick();
        }
    }

    @Test
    void sixtyFourRunsOnEightEqualMachinesTakeEightRoundsNotSixtyFour() {
        Item ingot = item("many_ingot");
        Item rod = item("many_rod");
        TaughtRecipe recipe = recipe("rod", "test:lathe", rod, ingot);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 64L);
        MultiHost host = new MultiHost();
        host.storage.put(ingot, 64);
        List<FaithfulMachine> machines = new ArrayList<FaithfulMachine>();
        for (int i = 0; i < 8; i++) {
            FaithfulMachine machine = new FaithfulMachine("lathe" + i, "test:lathe");
            machine.cookTicks = 1;
            machine.attach(recipe);
            machines.add(machine);
            host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, i, machine));
        }
        ProcessingOrderJob job = ProcessingOrderJob
            .create(900L, 10, 64, 0, "player", plan(stack(rod, 1), 64, stock, recipe));
        assertNotNull(job);
        assertTrue(job.begin(host));
        long before = totalItems(host, job, machines);
        int rounds = 0;
        while (!job.isFinished() && rounds < 300) {
            tickRound(host, machines, job);
            rounds++;
            assertEquals(before, totalItems(host, job, machines), "items conserved in round " + rounds);
        }
        assertTrue(job.isFinished(), "order did not finish: " + job.state() + " " + job.message());
        assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
        assertEquals(64L, host.storage.count(key(rod)));
        for (FaithfulMachine machine : machines) {
            assertEquals(8, machine.runsFinished, "each of the 8 equal machines does 8 runs");
            assertTrue(machine.maxRunsInside <= 1, "one run inside each machine at a time");
        }
        assertTrue(rounds <= 10, "64 runs on 8 machines must take 8 rounds, took " + rounds);
    }

    @Test
    void etaAndJobWindowShowMachineCountNameAndPlace() {
        OrderShare.clear();
        Item ingot = item("eta_ingot");
        Item rod = item("eta_rod");
        TaughtRecipe recipe = recipe("eta_rod", "test:lathe", rod, ingot);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 8L);
        CraftPlan plan = plan(stack(rod, 1), 8, stock, recipe);
        MultiHost singleHost = new MultiHost();
        singleHost.storage.put(ingot, 8);
        FaithfulMachine singleMachine = new FaithfulMachine("eta_single", "test:lathe");
        singleMachine.cookTicks = 10;
        singleMachine.attach(recipe);
        singleHost.slots.add(new ProcessingOrderHost.MachineSlot(2, 3, 4, singleMachine));
        ProcessingOrderJob singleJob = ProcessingOrderJob.create(905L, 10, 64, 0, "player", plan);
        assertTrue(singleJob.begin(singleHost));
        tickRound(singleHost, Collections.singletonList(singleMachine), singleJob);
        long etaOne = singleJob.estimatedTicksRemaining();
        assertTrue(etaOne > 0L, "one machine ETA is known");

        OrderShare.clear();
        MultiHost manyHost = new MultiHost();
        manyHost.storage.put(ingot, 8);
        List<FaithfulMachine> machines = new ArrayList<FaithfulMachine>();
        for (int i = 0; i < 4; i++) {
            FaithfulMachine machine = new FaithfulMachine("eta_m" + i, "test:lathe");
            machine.cookTicks = 10;
            machine.attach(recipe);
            machines.add(machine);
            manyHost.slots.add(new ProcessingOrderHost.MachineSlot(2, 3, 10 + i, machine));
        }
        ProcessingOrderJob manyJob = ProcessingOrderJob.create(906L, 10, 64, 0, "player", plan);
        assertTrue(manyJob.begin(manyHost));
        tickRound(manyHost, machines, manyJob);
        long etaFour = manyJob.estimatedTicksRemaining();
        assertTrue(etaFour > 0L && etaFour < etaOne, "4 machines give a smaller ETA than 1: " + etaFour + "/" + etaOne);
        assertEquals(manyJob.estimatedTicksRemaining(), manyHost.lastJobEta);
        assertEquals(4, manyHost.lastJobMachines, "job window knows 4 machines work on the step");
        assertEquals(4, manyHost.lastJobMachineViews.size());
        assertEquals(
            4,
            manyJob.stepMachineUses(0)
                .size());
        Set<String> places = new HashSet<String>();
        for (ProcessingOrderJob.MachineUseView view : manyHost.lastJobMachineViews) {
            assertEquals("test:lathe", view.machineName);
            assertEquals("test:lathe", view.machineType);
            assertFalse(view.place.isEmpty());
            assertTrue(view.place.contains("2 / 3 / 1"), view.place);
            places.add(view.place);
        }
        assertEquals(4, places.size(), "every machine has its own place");
        assertEquals("0s", ProcessingTime.formatTicks(0L), "zero still shows a remaining time");
        assertEquals("1s", ProcessingTime.formatTicks(20L));
        assertEquals("2m 5s", ProcessingTime.formatTicks(2500L));
    }

    @Test
    void slowAndFastMachinesShareRunsAndFastDoesMore() {
        Item ingot = item("mix_ingot");
        Item rod = item("mix_rod");
        TaughtRecipe recipe = recipe("mix_rod", "test:lathe", rod, ingot);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 24L);
        MultiHost host = new MultiHost();
        host.storage.put(ingot, 24);
        FaithfulMachine fast = new FaithfulMachine("fast", "test:lathe");
        fast.cookTicks = 1;
        fast.attach(recipe);
        FaithfulMachine slow = new FaithfulMachine("slow", "test:lathe");
        slow.cookTicks = 10;
        slow.attach(recipe);
        List<FaithfulMachine> machines = new ArrayList<FaithfulMachine>();
        machines.add(fast);
        machines.add(slow);
        host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 1, fast));
        host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 2, slow));
        ProcessingOrderJob job = ProcessingOrderJob
            .create(901L, 10, 64, 0, "player", plan(stack(rod, 1), 24, stock, recipe));
        assertNotNull(job);
        assertTrue(job.begin(host));
        long before = totalItems(host, job, machines);
        int rounds = 0;
        while (!job.isFinished() && rounds++ < 500) {
            tickRound(host, machines, job);
            assertEquals(before, totalItems(host, job, machines));
        }
        assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
        assertEquals(24L, host.storage.count(key(rod)));
        assertTrue(fast.runsFinished > slow.runsFinished, "fast " + fast.runsFinished + " slow " + slow.runsFinished);
        assertEquals(24, fast.runsFinished + slow.runsFinished);
        assertTrue(slow.runsFinished >= 1, "the slow machine still gets work");
        assertTrue(fast.maxRunsInside <= 1 && slow.maxRunsInside <= 1);
    }

    @Test
    void twoRunsLeftPreferWaitingForTheFastMachineInsteadOfWakingASlowOne() {
        Item ingot = item("wait_ingot");
        Item rod = item("wait_rod");
        TaughtRecipe recipe = recipe("wait_rod", "test:lathe", rod, ingot);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 2L);
        MultiHost host = new MultiHost();
        host.storage.put(ingot, 2);
        FaithfulMachine fast = new FaithfulMachine("fast_wait", "test:lathe");
        fast.cookTicks = 1;
        fast.attach(recipe);
        FaithfulMachine slow = new FaithfulMachine("slow_wait", "test:lathe");
        slow.cookTicks = 20;
        slow.attach(recipe);
        List<FaithfulMachine> machines = new ArrayList<FaithfulMachine>();
        machines.add(fast);
        machines.add(slow);
        host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 1, fast));
        host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 2, slow));
        ProcessingOrderJob job = ProcessingOrderJob
            .create(902L, 10, 64, 0, "player", plan(stack(rod, 1), 2, stock, recipe));
        assertTrue(job.begin(host));
        int rounds = 0;
        while (!job.isFinished() && rounds++ < 100) {
            tickRound(host, machines, job);
        }
        assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
        assertEquals(2, fast.runsFinished, "the fast machine does both runs");
        assertEquals(0, slow.runsFinished, "the slow machine is not woken for the last run");
    }

    @Test
    void tableStepsRunOnPartialOutputWhileMachinesStillProduceTheRest() {
        Item ingot = item("graph_ingot");
        Item rod = item("graph_rod");
        Item stick = item("graph_stick");
        TaughtRecipe lathe = recipe("graph_rod", "test:lathe", rod, ingot);
        RecipeSource table = new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey output) {
                if (key(stick).equals(output)) {
                    return Collections.singletonList(CraftRecipe.of(stack(stick, 1), Ingredient.of(stack(rod, 1))));
                }
                return Collections.emptyList();
            }
        };
        MachineRecipeSource source = new MachineRecipeSource(table, Collections.singletonList(lathe));
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 16L);
        CraftPlan plan = CraftPlanner.plan(stack(stick, 1), 16, stock, source, FluidStore.empty(), FluidOption.AUTO);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        MultiHost host = new MultiHost();
        host.storage.put(ingot, 16);
        FaithfulMachine first = new FaithfulMachine("lathe_a", "test:lathe");
        first.cookTicks = 4;
        first.attach(lathe);
        FaithfulMachine second = new FaithfulMachine("lathe_b", "test:lathe");
        second.cookTicks = 4;
        second.attach(lathe);
        List<FaithfulMachine> machines = new ArrayList<FaithfulMachine>();
        machines.add(first);
        machines.add(second);
        host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 1, first));
        host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 2, second));
        ProcessingOrderJob job = ProcessingOrderJob.create(903L, 10, 64, 0, "player", plan);
        assertTrue(job.begin(host));
        boolean sawPartialTable = false;
        long before = totalItems(host, job, machines);
        int rounds = 0;
        while (!job.isFinished() && rounds++ < 200) {
            tickRound(host, machines, job);
            assertEquals(before, totalItems(host, job, machines));
            if (job.state() == ProcessingOrderJob.State.RUNNING && host.storage.count(key(stick)) > 0
                && (first.runsFinished < 16 || second.runsFinished < 16)
                && (first.running || second.running || first.inputs.size() > 0 || second.inputs.size() > 0)) {
                sawPartialTable = true;
            }
        }
        assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
        assertTrue(sawPartialTable, "table step made sticks before the last rods were finished");
        assertEquals(16L, host.storage.count(key(stick)));
    }

    @Test
    void downstreamMachineStartsOnTheFirstRodsWhileTheLatheMakesTheRest() {
        Item ingot = item("chain_ingot");
        Item rod = item("chain_rod");
        Item gear = item("chain_gear");
        TaughtRecipe rods = recipe("chain_rod", "test:lathe", rod, ingot);
        TaughtRecipe gears = recipe("chain_gear", "test:press", gear, rod);
        MachineRecipeSource source = new MachineRecipeSource(
            RecipeSource.empty(),
            java.util.Arrays.asList(rods, gears));
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 8L);
        CraftPlan plan = CraftPlanner.plan(stack(gear, 1), 8, stock, source, FluidStore.empty(), FluidOption.AUTO);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertEquals(
            2,
            plan.getSteps()
                .size());
        MultiHost host = new MultiHost();
        host.storage.put(ingot, 8);
        FaithfulMachine lathe = new FaithfulMachine("chain_lathe", "test:lathe");
        lathe.cookTicks = 6;
        lathe.attach(rods);
        FaithfulMachine press = new FaithfulMachine("chain_press", "test:press");
        press.cookTicks = 1;
        press.attach(gears);
        List<FaithfulMachine> machines = new ArrayList<FaithfulMachine>();
        machines.add(lathe);
        machines.add(press);
        host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 1, lathe));
        host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 2, press));
        ProcessingOrderJob job = ProcessingOrderJob.create(904L, 10, 64, 0, "player", plan);
        assertTrue(job.begin(host));
        boolean sawPressBeforeLatheDone = false;
        long before = totalItems(host, job, machines);
        int rounds = 0;
        while (!job.isFinished() && rounds++ < 300) {
            tickRound(host, machines, job);
            assertEquals(before, totalItems(host, job, machines));
            if (press.runsFinished > 0 && lathe.runsFinished < 8 && job.state() == ProcessingOrderJob.State.RUNNING) {
                sawPressBeforeLatheDone = true;
            }
        }
        assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
        assertTrue(sawPressBeforeLatheDone, "the press started on the first rods while the lathe still made more");
        assertEquals(8L, host.storage.count(key(gear)));
    }

    @Test
    void fluidInputIsSharedWithoutDoubleSpendingAcrossMachines() {
        Item ingot = item("fluid_many_ingot");
        Item rod = item("fluid_many_rod");
        Fluid water = new Fluid("many_water");
        FluidNames.nameOf(water);
        FluidKey waterKey = FluidKey.of(water, null);
        TaughtRecipe recipe = new TaughtRecipe(
            "fluid_many",
            "test:fluid_lathe",
            key(rod),
            1,
            Collections.singletonList(RecipeIngredient.of(stack(ingot, 1), 1)),
            Collections.singletonList(new RecipeFluid(waterKey, 100)),
            null,
            Collections.<RecipeFluid>emptyList(),
            false);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 12L);
        MachineRecipeSource source = new MachineRecipeSource(RecipeSource.empty(), Collections.singletonList(recipe));
        CraftPlan plan = CraftPlanner
            .plan(stack(rod, 1), 12, stock, source, new TestFluidStore().put(waterKey, 1200L), FluidOption.AUTO);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        MultiHost host = new MultiHost();
        host.storage.put(ingot, 12);
        host.fluids.put(waterKey, 1200L);
        List<FaithfulMachine> machines = new ArrayList<FaithfulMachine>();
        for (int i = 0; i < 3; i++) {
            FaithfulMachine machine = new FaithfulMachine("fluid_lathe" + i, "test:fluid_lathe");
            machine.cookTicks = 2;
            machine.attach(recipe);
            machines.add(machine);
            host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, i, machine));
        }
        ProcessingOrderJob job = ProcessingOrderJob.create(905L, 10, 64, 0, "player", plan);
        assertTrue(job.begin(host));
        long expectedItems = 12L;
        int rounds = 0;
        while (!job.isFinished() && rounds++ < 200) {
            tickRound(host, machines, job);
            long items = host.storage.list()
                .values()
                .stream()
                .mapToLong(Long::longValue)
                .sum();
            for (Long value : job.stock()
                .list()
                .values()) {
                items += value == null ? 0L : value.longValue();
            }
            for (FaithfulMachine machine : machines) {
                items += machine.totalItems();
            }
            for (Long value : job.pendingItems()
                .values()) {
                items += value == null ? 0L : value.longValue();
            }
            assertEquals(expectedItems, items, "items conserved at round " + rounds);
            long mB = host.fluids.total();
            int finished = 0;
            for (FaithfulMachine machine : machines) {
                mB += machine.totalFluids();
                finished += machine.runsFinished;
            }
            assertEquals(1200L - 100L * finished, mB, "fluid conserved while preparing and running");
        }
        assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
        assertEquals(12L, host.storage.count(key(rod)));
        assertEquals(0L, host.fluids.getAmount(waterKey));
        assertEquals(0L, host.storage.count(key(ingot)));
    }

    @Test
    void unavailableMachineIsPickedUpLaterAndScarceInputIsNotDoubleSpent() {
        Item ingot = item("scarce_ingot");
        Item rod = item("scarce_rod");
        TaughtRecipe recipe = recipe("scarce_rod", "test:lathe", rod, ingot);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 20L);
        MultiHost host = new MultiHost();
        host.storage.put(ingot, 20);
        FaithfulMachine first = new FaithfulMachine("scarce_a", "test:lathe");
        first.cookTicks = 5;
        first.attach(recipe);
        FaithfulMachine second = new FaithfulMachine("scarce_b", "test:lathe");
        second.cookTicks = 5;
        second.attach(recipe);
        second.available = false;
        List<FaithfulMachine> machines = new ArrayList<FaithfulMachine>();
        machines.add(first);
        machines.add(second);
        host.slots.add(new ProcessingOrderHost.MachineSlot(2, 3, 1, first));
        host.slots.add(new ProcessingOrderHost.MachineSlot(2, 3, 2, second));
        ProcessingOrderJob job = ProcessingOrderJob
            .create(907L, 10, 64, 0, "player", plan(stack(rod, 1), 20, stock, recipe));
        assertTrue(job.begin(host));
        long before = totalItems(host, job, machines);
        for (int i = 0; i < 5; i++) {
            tickRound(host, machines, job);
            assertEquals(before, totalItems(host, job, machines), "scarce stock conserved at round " + i);
        }
        assertEquals(0, second.runsStarted, "unavailable machine is skipped");
        second.available = true;
        int rounds = 0;
        while (!job.isFinished() && rounds++ < 120) {
            tickRound(host, machines, job);
            assertEquals(before, totalItems(host, job, machines), "scarce stock conserved at late round " + rounds);
        }
        assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
        assertEquals(20L, host.storage.count(key(rod)));
        assertEquals(20, first.runsFinished + second.runsFinished);
        assertTrue(second.runsStarted >= 1, "the returned machine joins the same order");
        assertTrue(first.totalItems() == 0 && second.totalItems() == 0);
    }

    @Test
    void machineBreakingAtEveryMomentNeverLosesOrDoublesItems() {
        Item ingot = item("break_ingot");
        Item rod = item("break_rod");
        TaughtRecipe recipe = recipe("break_rod", "test:lathe", rod, ingot);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 6L);
        CraftPlan plan = plan(stack(rod, 1), 6, stock, recipe);
        int baseRounds = 0;
        {
            MultiHost host = new MultiHost();
            host.storage.put(ingot, 10);
            FaithfulMachine one = new FaithfulMachine("base_a", "test:lathe");
            one.cookTicks = 3;
            one.attach(recipe);
            FaithfulMachine two = new FaithfulMachine("base_b", "test:lathe");
            two.cookTicks = 3;
            two.attach(recipe);
            List<FaithfulMachine> ms = java.util.Arrays.asList(one, two);
            host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 1, one));
            host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 2, two));
            ProcessingOrderJob job = ProcessingOrderJob.create(910L, 10, 64, 0, "player", plan);
            assertTrue(job.begin(host));
            while (!job.isFinished() && baseRounds++ < 100) {
                tickRound(host, ms, job);
            }
            assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
        }
        int doneCases = 0;
        int failedCases = 0;
        for (int phase = 0; phase < 3; phase++) {
            for (int breakAt = 0; breakAt <= baseRounds; breakAt++) {
                MultiHost host = new MultiHost();
                host.storage.put(ingot, 10);
                FaithfulMachine victim = new FaithfulMachine("victim", "test:lathe");
                victim.cookTicks = 3;
                victim.attach(recipe);
                FaithfulMachine survivor = new FaithfulMachine("survivor", "test:lathe");
                survivor.cookTicks = 3;
                survivor.attach(recipe);
                List<FaithfulMachine> ms = java.util.Arrays.asList(victim, survivor);
                host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 1, victim));
                host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 2, survivor));
                ProcessingOrderJob job = ProcessingOrderJob
                    .create(1000L + phase * 100L + breakAt, 10, 64, 0, "player", plan);
                assertTrue(job.begin(host));
                long before = totalItems(host, job, ms);
                boolean broke = false;
                int rounds = 0;
                while (!job.isFinished() && rounds++ < 100) {
                    host.ticks++;
                    if (!broke && rounds - 1 == breakAt && phase == 0) {
                        victim.available = false;
                        broke = true;
                    }
                    job.tick(host);
                    if (!broke && rounds - 1 == breakAt && phase == 1) {
                        victim.available = false;
                        broke = true;
                    }
                    victim.tick();
                    survivor.tick();
                    if (!broke && rounds - 1 == breakAt && phase == 2) {
                        victim.available = false;
                        broke = true;
                    }
                    assertEquals(before, totalItems(host, job, ms), "items conserved phase " + phase + " at " + rounds);
                    assertTrue(victim.maxRunsInside <= 1 && survivor.maxRunsInside <= 1);
                }
                assertTrue(job.isFinished(), "break phase " + phase + " round " + breakAt + " did not end");
                assertTrue(
                    job.stock()
                        .isEmpty(),
                    "job stock returned");
                assertEquals(0L, job.pendingReturnCount());
                assertTrue(survivor.totalItems() == 0, "survivor emptied after finish/failure");
                if (job.state() == ProcessingOrderJob.State.DONE) {
                    doneCases++;
                    assertEquals(6L, host.storage.count(key(rod)));
                } else {
                    assertEquals(ProcessingOrderJob.State.FAILED, job.state(), job.message());
                    failedCases++;
                }
                long total = host.storage.list()
                    .values()
                    .stream()
                    .mapToLong(Long::longValue)
                    .sum();
                for (FaithfulMachine machine : ms) {
                    total += machine.totalItems();
                }
                assertEquals(before, total, "items conserved after break at phase " + phase + " round " + breakAt);
                assertTrue(victim.inputs.isEmpty(), "owned input returned from broken machine");
                assertTrue(victim.outputs.isEmpty() && victim.fluids.isEmpty() && victim.tools.isEmpty());
            }
        }
        assertTrue(doneCases > 0, "early/machine-not-used breaks must finish on the survivor");
        assertTrue(failedCases > 0, "a break in the middle of a run fails cleanly");
    }

    @Test
    void orderSurvivesSaveAndLoadWithSeveralMachinesInTheMiddleOfWork() {
        Item ingot = item("save_multi_ingot");
        Item rod = item("save_multi_rod");
        TaughtRecipe recipe = recipe("save_multi_rod", "test:lathe", rod, ingot);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 24L);
        CraftPlan plan = plan(stack(rod, 1), 24, stock, recipe);
        MultiHost host = new MultiHost();
        host.storage.put(ingot, 24);
        List<FaithfulMachine> machines = new ArrayList<FaithfulMachine>();
        for (int i = 0; i < 4; i++) {
            FaithfulMachine machine = new FaithfulMachine("save_lathe" + i, "test:lathe");
            machine.cookTicks = 3;
            machine.attach(recipe);
            machines.add(machine);
            host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, i, machine));
        }
        ProcessingOrderJob job = ProcessingOrderJob.create(920L, 10, 64, 0, "player", plan);
        assertTrue(job.begin(host));
        long before = totalItems(host, job, machines);
        for (int i = 0; i < 5; i++) {
            tickRound(host, machines, job);
        }
        assertTrue(!job.isFinished(), "job is in the middle");
        assertEquals(ProcessingOrderJob.State.RUNNING, job.state());
        int saves = 0;
        int rounds = 0;
        while (!job.isFinished() && rounds++ < 300) {
            if (rounds % 3 == 0) {
                NBTTagCompound saved = job.writeToNBT();
                ProcessingOrderJob loaded = ProcessingOrderJob.readFromNBT(saved);
                assertNotNull(loaded);
                job = loaded;
                saves++;
                assertEquals(before, totalItems(host, job, machines), "conserved after load");
            }
            tickRound(host, machines, job);
            assertEquals(before, totalItems(host, job, machines), "conserved in round " + rounds);
        }
        assertTrue(saves >= 2);
        assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
        assertEquals(24L, host.storage.count(key(rod)));
    }

    @Test
    void oldSingleEngineSavedOrderLoadsAndFinishes() {
        Item ingot = item("legacy_ingot");
        Item rod = item("legacy_rod");
        TaughtRecipe recipe = recipe("legacy_rod", "test:lathe", rod, ingot);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 2L);
        CraftPlan plan = plan(stack(rod, 1), 2, stock, recipe);
        MultiHost host = new MultiHost();
        host.storage.put(ingot, 3);
        FaithfulMachine machine = new FaithfulMachine("legacy_lathe", "test:lathe");
        machine.cookTicks = 5;
        machine.attach(recipe);
        List<FaithfulMachine> machines = Collections.singletonList(machine);
        host.slots.add(new ProcessingOrderHost.MachineSlot(3, 4, 5, machine));
        ProcessingOrderJob job = ProcessingOrderJob.create(930L, 10, 64, 0, "player", plan);
        assertTrue(job.begin(host));
        for (int i = 0; i < 3; i++) {
            tickRound(host, machines, job);
        }
        NBTTagCompound modern = job.writeToNBT();
        NBTTagCompound old = new NBTTagCompound();
        for (Object keyObject : modern.func_150296_c()) {
            String key = String.valueOf(keyObject);
            if (key.equals("uses") || key.equals("stepDone")
                || key.equals("ledger")
                || key.equals("touched")
                || key.equals("aborting")
                || key.equals("abortState")
                || key.equals("abortMessage")
                || key.equals("abortStatus")) {
                continue;
            }
            old.setTag(key, modern.getTag(key));
        }
        NBTTagList uses = modern.getTagList("uses", 10);
        assertTrue(uses.tagCount() >= 1);
        NBTTagCompound first = uses.getCompoundTagAt(0);
        old.setTag("engine", first.getCompoundTag("engine"));
        old.setInteger("stepIndex", 0);
        old.setInteger("activeX", first.getInteger("calcX"));
        old.setInteger("activeY", first.getInteger("calcY"));
        old.setInteger("activeZ", first.getInteger("calcZ"));
        ProcessingOrderJob loaded = ProcessingOrderJob.readFromNBT(old);
        assertNotNull(loaded);
        assertEquals(ProcessingOrderJob.State.RUNNING, loaded.state());
        int rounds = 0;
        while (!loaded.isFinished() && rounds++ < 100) {
            tickRound(host, machines, loaded);
        }
        assertEquals(ProcessingOrderJob.State.DONE, loaded.state(), loaded.message());
        assertEquals(2L, host.storage.count(key(rod)));
        assertEquals(1L, host.storage.count(key(ingot)));
        assertTrue(machine.inputs.isEmpty() && machine.outputs.isEmpty());
    }

    @Test
    void twoOrdersSplitEightMachinesFourEach() {
        Item ingot = item("fair_ingot");
        Item rod = item("fair_rod");
        TaughtRecipe recipe = recipe("fair_rod", "test:lathe", rod, ingot);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 8L);
        MultiHost host = new MultiHost();
        host.storage.put(ingot, 16);
        List<FaithfulMachine> machines = new ArrayList<FaithfulMachine>();
        for (int i = 0; i < 8; i++) {
            FaithfulMachine machine = new FaithfulMachine("fair" + i, "test:lathe");
            machine.cookTicks = 4;
            machine.attach(recipe);
            machines.add(machine);
            host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, i, machine));
        }
        CraftPlan plan = plan(stack(rod, 1), 8, stock, recipe);
        ProcessingOrderJob first = ProcessingOrderJob.create(940L, 10, 64, 0, "alice", plan);
        ProcessingOrderJob second = ProcessingOrderJob.create(941L, 10, 64, 0, "bob", plan);
        assertTrue(first.begin(host));
        assertTrue(second.begin(host));
        long before = totalItems(host, first, machines) + second.stock()
            .list()
            .values()
            .stream()
            .mapToLong(Long::longValue)
            .sum();
        int peakFirst = 0;
        int peakSecond = 0;
        int rounds = 0;
        while ((!first.isFinished() || !second.isFinished()) && rounds++ < 300) {
            host.ticks++;
            first.tick(host);
            second.tick(host);
            peakFirst = Math.max(
                peakFirst,
                first.machineUses()
                    .size());
            peakSecond = Math.max(
                peakSecond,
                second.machineUses()
                    .size());
            assertTrue(
                first.machineUses()
                    .size() <= 4,
                "first order never holds more than its half");
            assertTrue(
                second.machineUses()
                    .size() <= 4,
                "second order never holds more than its half");
            for (FaithfulMachine machine : machines) {
                machine.tick();
            }
            long after = host.storage.list()
                .values()
                .stream()
                .mapToLong(Long::longValue)
                .sum();
            for (FaithfulMachine machine : machines) {
                after += machine.totalItems();
            }
            for (Long value : first.stock()
                .list()
                .values()) {
                after += value == null ? 0L : value.longValue();
            }
            for (Long value : second.stock()
                .list()
                .values()) {
                after += value == null ? 0L : value.longValue();
            }
            for (Long value : first.pendingItems()
                .values()) {
                after += value == null ? 0L : value.longValue();
            }
            for (Long value : second.pendingItems()
                .values()) {
                after += value == null ? 0L : value.longValue();
            }
            assertEquals(before, after, "items conserved at round " + rounds);
        }
        assertTrue(first.isFinished() && second.isFinished());
        assertEquals(ProcessingOrderJob.State.DONE, first.state(), first.message());
        assertEquals(ProcessingOrderJob.State.DONE, second.state(), second.message());
        assertTrue(peakFirst <= 4 && peakSecond <= 4, "peak " + peakFirst + "/" + peakSecond);
        assertTrue(peakFirst >= 2 && peakSecond >= 2, "both orders used machines at the same time");
        assertEquals(16L, host.storage.count(key(rod)));
    }

    @Test
    void onePlayerCannotTakeAllMachinesWhileAnotherPlayerWaits() {
        Item ingot = item("players_ingot");
        Item rod = item("players_rod");
        TaughtRecipe recipe = recipe("players_rod", "test:lathe", rod, ingot);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 4L);
        MultiHost host = new MultiHost();
        host.storage.put(ingot, 16);
        List<FaithfulMachine> machines = new ArrayList<FaithfulMachine>();
        for (int i = 0; i < 4; i++) {
            FaithfulMachine machine = new FaithfulMachine("players" + i, "test:lathe");
            machine.cookTicks = 4;
            machine.attach(recipe);
            machines.add(machine);
            host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, i, machine));
        }
        CraftPlan plan = plan(stack(rod, 1), 4, stock, recipe);
        ProcessingOrderJob aliceOne = ProcessingOrderJob.create(950L, 10, 64, 0, "alice", plan);
        ProcessingOrderJob aliceTwo = ProcessingOrderJob.create(951L, 10, 64, 0, "alice", plan);
        ProcessingOrderJob aliceThree = ProcessingOrderJob.create(952L, 10, 64, 0, "alice", plan);
        ProcessingOrderJob bob = ProcessingOrderJob.create(953L, 10, 64, 0, "bob", plan);
        assertTrue(aliceOne.begin(host));
        assertTrue(aliceTwo.begin(host));
        assertTrue(aliceThree.begin(host));
        assertTrue(bob.begin(host));
        boolean bobRanAlongsideAlice = false;
        int rounds = 0;
        while ((!aliceOne.isFinished() || !aliceTwo.isFinished() || !aliceThree.isFinished() || !bob.isFinished())
            && rounds++ < 300) {
            host.ticks++;
            aliceOne.tick(host);
            aliceTwo.tick(host);
            aliceThree.tick(host);
            bob.tick(host);
            int aliceMachines = aliceOne.machineUses()
                .size()
                + aliceTwo.machineUses()
                    .size()
                + aliceThree.machineUses()
                    .size();
            int bobMachines = bob.machineUses()
                .size();
            if (bobMachines > 0 && aliceMachines > 0) {
                bobRanAlongsideAlice = true;
                assertTrue(aliceMachines <= 2, "Alice's orders share two machines, not all four: " + aliceMachines);
                assertTrue(bobMachines >= 1);
            }
            if (!bob.isFinished()) {
                assertTrue(aliceMachines <= 2, "Alice never takes all four machines while Bob waits: " + aliceMachines);
            }
            for (FaithfulMachine machine : machines) {
                machine.tick();
            }
        }
        assertTrue(bobRanAlongsideAlice, "Bob ran while Alice's orders were still working");
        assertEquals(ProcessingOrderJob.State.DONE, bob.state(), bob.message());
        assertEquals(ProcessingOrderJob.State.DONE, aliceOne.state(), aliceOne.message());
        assertEquals(ProcessingOrderJob.State.DONE, aliceTwo.state(), aliceTwo.message());
        assertEquals(ProcessingOrderJob.State.DONE, aliceThree.state(), aliceThree.message());
        assertEquals(16L, host.storage.count(key(rod)));
    }

    @Test
    void oldBigOrderRotatesTheExtraMachineToTheWaitingSmallOrder() {
        Item ingot = item("rotate_ingot");
        Item rod = item("rotate_rod");
        TaughtRecipe recipe = recipe("rotate_rod", "test:lathe", rod, ingot);
        Map<ItemKey, Long> bigStock = new LinkedHashMap<ItemKey, Long>();
        bigStock.put(key(ingot), 400L);
        Map<ItemKey, Long> smallStock = new LinkedHashMap<ItemKey, Long>();
        smallStock.put(key(ingot), 1L);
        MultiHost host = new MultiHost();
        host.storage.put(ingot, 401);
        FaithfulMachine machine = new FaithfulMachine("rotate_machine", "test:lathe");
        machine.cookTicks = 1;
        machine.attach(recipe);
        List<FaithfulMachine> machines = Collections.singletonList(machine);
        host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 0, machine));
        ProcessingOrderJob big = ProcessingOrderJob
            .create(960L, 10, 64, 0, "player", plan(stack(rod, 1), 400, bigStock, recipe));
        ProcessingOrderJob small = ProcessingOrderJob
            .create(961L, 10, 64, 0, "player", plan(stack(rod, 1), 1, smallStock, recipe));
        assertTrue(big.begin(host));
        assertTrue(small.begin(host));
        int smallDoneRound = -1;
        int bigDoneRound = -1;
        int rounds = 0;
        while ((!big.isFinished() || !small.isFinished()) && rounds++ < 600) {
            host.ticks++;
            big.tick(host);
            small.tick(host);
            machine.tick();
            if (smallDoneRound < 0 && small.isFinished()) {
                smallDoneRound = rounds;
            }
            if (bigDoneRound < 0 && big.isFinished()) {
                bigDoneRound = rounds;
            }
        }
        assertEquals(ProcessingOrderJob.State.DONE, small.state(), small.message());
        assertEquals(ProcessingOrderJob.State.DONE, big.state(), big.message());
        assertTrue(smallDoneRound > 0, "small order finished");
        assertTrue(bigDoneRound < 0 || smallDoneRound < bigDoneRound, "small order did not wait for the whole big one");
        assertTrue(
            smallDoneRound < 300,
            "extra machine rotated within the original 400-tick window: " + smallDoneRound);
        assertEquals(401L, host.storage.count(key(rod)));
        OrderShare.clear();
    }

    @Test
    void toolIsAdoptedAcrossFinishedMachineChunksAndReturnedOnDone() {
        Item ingot = item("chunk_tool_ingot");
        Item rod = item("chunk_tool_rod");
        Item screw = item("chunk_tool_screwdriver", 1);
        TaughtRecipe recipe = new TaughtRecipe(
            "chunk_tool_recipe",
            "test:chunk_tool_machine",
            key(rod),
            1,
            java.util.Arrays.asList(RecipeIngredient.of(stack(ingot, 1), 1), RecipeIngredient.tool(key(screw))),
            null,
            null,
            Collections.<RecipeFluid>emptyList(),
            false,
            null,
            null,
            -1,
            -1);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 2L);
        stock.put(key(screw), 1L);
        MultiHost host = new MultiHost();
        host.storage.put(ingot, 2);
        host.storage.put(screw, 1);
        FaithfulMachine machine = new FaithfulMachine("chunk_tool_machine", "test:chunk_tool_machine");
        machine.cookTicks = 1;
        machine.attach(recipe);
        List<FaithfulMachine> machines = Collections.singletonList(machine);
        host.slots.add(new ProcessingOrderHost.MachineSlot(2, 3, 4, machine));
        ProcessingOrderJob job = ProcessingOrderJob
            .create(955L, 10, 64, 0, "player", plan(stack(rod, 1), 2, stock, recipe));
        assertTrue(job.begin(host));
        int rounds = 0;
        while (!job.isFinished() && rounds++ < 80) {
            tickRound(host, machines, job);
        }
        assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
        assertEquals(2L, host.storage.count(key(rod)));
        assertEquals(1L, host.storage.count(key(screw)), "the tool returns when the whole order is done");
        assertTrue(machine.tools.isEmpty(), "no tool is left behind in the machine");
        assertEquals(0, job.pendingReturnCount());
    }

    @Test
    void toolsAndSpecialItemsAreTrackedInTheLedgerAndReturnOnCancelAfterSave() {
        Item ingot = item("tool_ingot");
        Item rod = item("tool_rod");
        Item screw = item("tool_screwdriver", 1);
        Item lens = item("tool_lens");
        TaughtRecipe recipe = new TaughtRecipe(
            "tool_recipe",
            "test:tool_machine",
            key(rod),
            1,
            java.util.Arrays.asList(RecipeIngredient.of(stack(ingot, 1), 1), RecipeIngredient.tool(key(screw))),
            null,
            null,
            Collections.<RecipeFluid>emptyList(),
            false,
            null,
            key(lens),
            -1,
            -1);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 4L);
        stock.put(key(screw), 2L);
        stock.put(key(lens), 2L);
        MultiHost host = new MultiHost();
        host.storage.put(ingot, 4);
        host.storage.put(screw, 2);
        host.storage.put(lens, 2);
        List<FaithfulMachine> machines = new ArrayList<FaithfulMachine>();
        for (int i = 0; i < 2; i++) {
            FaithfulMachine machine = new FaithfulMachine("tool_machine" + i, "test:tool_machine");
            machine.cookTicks = 3;
            machine.attach(recipe);
            machines.add(machine);
            host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, i, machine));
        }
        ProcessingOrderJob job = ProcessingOrderJob
            .create(980L, 10, 64, 0, "player", plan(stack(rod, 1), 4, stock, recipe));
        assertTrue(job.begin(host));
        long before = totalItems(host, job, machines);
        for (int i = 0; i < 4; i++) {
            tickRound(host, machines, job);
        }
        assertTrue(
            !machines.get(0).tools.isEmpty() && !machines.get(1).tools.isEmpty(),
            "both machines hold the job's tools");
        assertEquals(0L, host.storage.count(key(screw)), "tools are in the machines, not storage");
        ProcessingOrderJob loaded = ProcessingOrderJob.readFromNBT(job.writeToNBT());
        assertNotNull(loaded);
        job = loaded;
        assertTrue(job.cancel(host));
        int rounds = 0;
        while (!job.isFinished() && rounds++ < 60) {
            tickRound(host, machines, job);
        }
        assertEquals(ProcessingOrderJob.State.CANCELLED, job.state(), job.message());
        assertEquals(2L, host.storage.count(key(screw)), "both tools came back on cancel after load");
        assertEquals(2L, host.storage.count(key(lens)), "both special items came back on cancel after load");
        for (FaithfulMachine machine : machines) {
            assertTrue(machine.tools.isEmpty(), "no tool left in a machine");
            assertEquals(null, machine.special);
        }
        assertEquals(0L, job.pendingReturnCount());
        long total = host.storage.list()
            .values()
            .stream()
            .mapToLong(Long::longValue)
            .sum();
        for (FaithfulMachine machine : machines) {
            total += machine.totalItems();
        }
        for (Long value : job.stock()
            .list()
            .values()) {
            total += value == null ? 0L : value.longValue();
        }
        assertEquals(before, total);
    }

    @Test
    void cancelWhileMachineChunkIsUnloadedWaitsAndReturnsEverythingWhenLoaded() {
        Item ingot = item("unload_ingot");
        Item rod = item("unload_rod");
        TaughtRecipe recipe = recipe("unload_rod", "test:lathe", rod, ingot);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 4L);
        MultiHost host = new MultiHost();
        host.storage.put(ingot, 4);
        FaithfulMachine first = new FaithfulMachine("unload_a", "test:lathe");
        first.cookTicks = 10;
        first.attach(recipe);
        FaithfulMachine second = new FaithfulMachine("unload_b", "test:lathe");
        second.cookTicks = 10;
        second.attach(recipe);
        List<FaithfulMachine> machines = java.util.Arrays.asList(first, second);
        ProcessingOrderHost.MachineSlot slotA = new ProcessingOrderHost.MachineSlot(1, 2, 1, first);
        ProcessingOrderHost.MachineSlot slotB = new ProcessingOrderHost.MachineSlot(1, 2, 2, second);
        host.slots.add(slotA);
        host.slots.add(slotB);
        ProcessingOrderJob job = ProcessingOrderJob
            .create(981L, 10, 64, 0, "player", plan(stack(rod, 1), 4, stock, recipe));
        assertTrue(job.begin(host));
        long before = totalItems(host, job, machines);
        for (int i = 0; i < 3; i++) {
            tickRound(host, machines, job);
        }
        assertTrue(first.runsStarted >= 1 && second.runsStarted >= 1, "both machines loaded a run");
        host.slots.clear();
        assertTrue(job.cancel(host));
        for (int i = 0; i < 5; i++) {
            host.ticks++;
            job.tick(host);
            assertEquals(ProcessingOrderJob.State.RUNNING, job.state(), "cancel waits while the chunk is unloaded");
            assertEquals(before, totalItems(host, job, machines));
        }
        host.slots.add(slotA);
        host.slots.add(slotB);
        int rounds = 0;
        while (!job.isFinished() && rounds++ < 80) {
            tickRound(host, machines, job);
            assertEquals(before, totalItems(host, job, machines));
        }
        assertTrue(job.isFinished(), "cancel finishes after the chunk loads");
        assertEquals(ProcessingOrderJob.State.CANCELLED, job.state(), job.message());
        assertTrue(first.inputs.isEmpty() && second.inputs.isEmpty());
        assertTrue(first.outputs.isEmpty() && second.outputs.isEmpty());
        assertTrue(
            job.stock()
                .isEmpty());
        long total = host.storage.list()
            .values()
            .stream()
            .mapToLong(Long::longValue)
            .sum();
        for (FaithfulMachine machine : machines) {
            total += machine.totalItems();
        }
        assertEquals(before, total);
    }

    @Test
    void fasterCalculatorTierIsPreferredForTheSameMachineType() {
        Item ingot = item("tier_ingot");
        Item rod = item("tier_rod");
        TaughtRecipe recipe = recipe("tier_rod", "test:lathe", rod, ingot);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 1L);
        MultiHost host = new MultiHost();
        host.storage.put(ingot, 1);
        FaithfulMachine basicMachine = new FaithfulMachine("tier_basic", "test:lathe");
        basicMachine.cookTicks = 2;
        basicMachine.attach(recipe);
        FaithfulMachine singleMachine = new FaithfulMachine("tier_singularity", "test:lathe");
        singleMachine.cookTicks = 2;
        singleMachine.attach(recipe);
        List<FaithfulMachine> machines = java.util.Arrays.asList(basicMachine, singleMachine);
        host.slots.add(
            new ProcessingOrderHost.MachineSlot(
                1,
                2,
                1,
                basicMachine,
                new ProcessingSettings(),
                false,
                io.github.miguelsilvaporto.sccport.tier.SccTier.BASIC));
        host.slots.add(
            new ProcessingOrderHost.MachineSlot(
                1,
                2,
                2,
                singleMachine,
                new ProcessingSettings(),
                false,
                io.github.miguelsilvaporto.sccport.tier.SccTier.SINGULARITY));
        ProcessingOrderJob job = ProcessingOrderJob
            .create(970L, 10, 64, 0, "player", plan(stack(rod, 1), 1, stock, recipe));
        assertTrue(job.begin(host));
        int rounds = 0;
        while (!job.isFinished() && rounds++ < 50) {
            tickRound(host, machines, job);
        }
        assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
        assertEquals(1, singleMachine.runsFinished, "the higher tier calculator's machine is preferred");
        assertEquals(0, basicMachine.runsFinished);
    }
}
