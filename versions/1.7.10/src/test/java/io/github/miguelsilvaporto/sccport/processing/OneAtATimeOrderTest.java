package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.processing.OneAtATimeTest.FaithfulMachine;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.TestStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Asynchronous orders on one machine: serialised, batched by calculator settings, reload-safe. */
class OneAtATimeOrderTest {

    private static final class OrderHost implements ProcessingOrderHost {

        final TestStore storage = new TestStore();
        final List<MachineSlot> slots = new ArrayList<MachineSlot>();
        int clearCalls;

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
        public List<MachineSlot> machines() {
            return new ArrayList<MachineSlot>(slots);
        }

        @Override
        public void progress(int x, int y, int z, boolean working, String status, String message, long delivered,
            long target, long runsDone, long runsPlanned) {}

        @Override
        public void clearProgress(int x, int y, int z) {
            clearCalls++;
        }
    }

    private static TaughtRecipe recipe(String id, Item out, Item in) {
        return new TaughtRecipe(
            id,
            "test:faithful",
            key(out),
            1,
            Collections.singletonList(RecipeIngredient.of(stack(in, 1), 1)));
    }

    private static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, TaughtRecipe recipe) {
        MachineRecipeSource source = new MachineRecipeSource(RecipeSource.empty(), Collections.singletonList(recipe));
        CraftPlan plan = CraftPlanner.plan(target, amount, stock, source, FluidStore.empty(), FluidOption.AUTO);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        return plan;
    }

    private static void advance(OrderHost host, FaithfulMachine machine, int steps, ProcessingOrderJob... jobs) {
        for (int i = 0; i < steps; i++) {
            boolean any = false;
            for (ProcessingOrderJob job : jobs) {
                if (!job.isFinished()) {
                    any = true;
                    job.tick(host);
                }
            }
            if (!any) {
                break;
            }
            machine.tick();
        }
    }

    private static long total(OrderHost host, FaithfulMachine machine, ProcessingOrderJob... jobs) {
        long total = host.storage.list()
            .values()
            .stream()
            .filter(v -> v != null)
            .mapToLong(Long::longValue)
            .sum();
        total += machine.totalItems();
        for (ProcessingOrderJob job : jobs) {
            for (Long value : job.stock()
                .list()
                .values()) {
                total += value == null ? 0L : value.longValue();
            }
            for (Long value : job.engine()
                .pendingItems()
                .values()) {
                total += value == null ? 0L : value.longValue();
            }
        }
        return total;
    }

    /** The GregTech lathe leaves small piles of dust beside the rods; the order must take them and go on. */
    @Test
    void orderTakesTheByproductsOutOfTheMachineAndFinishes() {
        Item ingot = item("lathe_ingot");
        Item rod = item("lathe_rod");
        Item dust = item("lathe_dust");
        TaughtRecipe lathe = new TaughtRecipe(
            "lathe",
            "test:faithful",
            key(rod),
            1,
            Collections.singletonList(RecipeIngredient.of(stack(ingot, 1), 1)),
            null,
            // The last one is the same item as the result, made by chance on top of it.
            java.util.Arrays.asList(new RecipeByproduct(key(dust), 2, 10000), new RecipeByproduct(key(rod), 1, 5000)),
            null,
            false);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 4L);
        CraftPlan plan = plan(stack(rod, 1), 4, stock, lathe);

        OrderHost host = new OrderHost();
        host.storage.put(ingot, 4);
        FaithfulMachine machine = new FaithfulMachine("m", "test:faithful").attach(lathe);
        host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 3, machine));
        ProcessingOrderJob job = ProcessingOrderJob.create(103L, 10, 64, 0, "player", plan);
        assertNotNull(job);
        assertTrue(job.begin(host));
        advance(host, machine, 200, job);

        assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
        assertTrue(machine.outputs.isEmpty(), "nothing stays in the machine: " + machine.outputs);
        assertEquals(0L, host.storage.count(key(ingot)));
        assertEquals(8L, host.storage.count(key(dust)), "the dust of all four runs arrives");
        assertEquals(8L, host.storage.count(key(rod)), "four rods ordered and four made by chance");
    }

    @Test
    void twoOrdersOnOneMachineRunInTurnsAndBothFinish() {
        Item a = item("order_a");
        Item b = item("order_b");
        Item c = item("order_c");
        Item d = item("order_d");
        TaughtRecipe first = recipe("first_order", b, a);
        TaughtRecipe second = recipe("second_order", d, c);
        Map<ItemKey, Long> stockA = new LinkedHashMap<ItemKey, Long>();
        stockA.put(key(a), 2L);
        Map<ItemKey, Long> stockC = new LinkedHashMap<ItemKey, Long>();
        stockC.put(key(c), 3L);
        CraftPlan planA = plan(stack(b, 1), 2, stockA, first);
        CraftPlan planC = plan(stack(d, 1), 3, stockC, second);

        OrderHost host = new OrderHost();
        host.storage.put(a, 10);
        host.storage.put(c, 10);
        FaithfulMachine machine = new FaithfulMachine("m", "test:faithful").attach(first)
            .attach(second);
        machine.cookTicks = 3;
        host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 3, machine));

        ProcessingOrderJob jobA = ProcessingOrderJob.create(101L, 10, 64, 0, "player", planA);
        ProcessingOrderJob jobC = ProcessingOrderJob.create(102L, 10, 64, 0, "player", planC);
        assertNotNull(jobA);
        assertNotNull(jobC);
        assertTrue(jobA.begin(host));
        assertTrue(jobC.begin(host));
        long before = total(host, machine, jobA, jobC);
        assertEquals(20L, before, "the two jobs together hold the same 20 items as before");

        for (int i = 0; i < 160 && (!jobA.isFinished() || !jobC.isFinished()); i++) {
            jobA.tick(host);
            jobC.tick(host);
            machine.tick();
            assertEquals(before, total(host, machine, jobA, jobC), "items conserved at step " + i);
            assertTrue(machine.maxRunsInside <= 1, "two orders never put two runs in one machine");
        }
        assertEquals(ProcessingOrderJob.State.DONE, jobA.state(), jobA.message());
        assertEquals(ProcessingOrderJob.State.DONE, jobC.state(), jobC.message());
        assertEquals(8L, host.storage.count(key(a)));
        assertEquals(7L, host.storage.count(key(c)));
        assertEquals(2L, host.storage.count(key(b)));
        assertEquals(3L, host.storage.count(key(d)));
        assertTrue(machine.inputs.isEmpty() && machine.outputs.isEmpty());
    }

    @Test
    void orderUsesTheCalculatorsBatchSetting() {
        Item a = item("order_batch_a");
        Item b = item("order_batch_b");
        TaughtRecipe recipe = recipe("order_batch", b, a);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(a), 5L);
        CraftPlan plan = plan(stack(b, 1), 5, stock, recipe);
        OrderHost host = new OrderHost();
        host.storage.put(a, 5);
        FaithfulMachine machine = new FaithfulMachine("m", "test:faithful").attach(recipe);
        machine.cookTicks = 2;
        ProcessingSettings settings = new ProcessingSettings();
        settings.setBatchMultiplier(2);
        host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 3, machine, settings, false));
        ProcessingOrderJob job = ProcessingOrderJob.create(103L, 10, 64, 0, "player", plan);
        assertNotNull(job);
        assertTrue(job.begin(host));
        advance(host, machine, 180, job);
        assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
        assertEquals(5L, host.storage.count(key(b)));
        assertEquals(0L, host.storage.count(key(a)));
        assertTrue(machine.maxRunsInside <= 2, "the order respects batch 2: " + machine.maxRunsInside);
        assertEquals(2, machine.maxRunsInside, "the order really loaded two runs at once");
    }

    @Test
    void withoutALockTheOrderFillsTheMachineAtOnce() {
        assertEquals(32, runsLoadedAtOnce("open", ProcessingSettings.LockMode.OFF), "all 32 go in together");
        assertEquals(1, runsLoadedAtOnce("shut", ProcessingSettings.LockMode.RESULT), "the lock keeps batch 1");
    }

    /** Two orders of the same thing and one furnace: without a lock both lie in it at once, each gets its own. */
    @Test
    void withoutALockTheSecondOrderWaitsInsideTheMachine() {
        for (ProcessingSettings.LockMode lock : new ProcessingSettings.LockMode[] { ProcessingSettings.LockMode.OFF,
            ProcessingSettings.LockMode.RESULT }) {
            for (boolean cancelSecond : new boolean[] { false, true }) {
                String name = "behind_" + lock + cancelSecond;
                Item a = item("a_" + name);
                Item b = item("b_" + name);
                TaughtRecipe recipe = recipe(name, b, a);
                Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
                stock.put(key(a), 8L);
                OrderHost host = new OrderHost();
                host.storage.put(a, 16);
                FaithfulMachine machine = new FaithfulMachine("m", "test:faithful").attach(recipe);
                machine.cookTicks = 10;
                ProcessingSettings settings = new ProcessingSettings();
                settings.setLockMode(lock);
                host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 3, machine, settings, false));
                ProcessingOrderJob first = ProcessingOrderJob
                    .create(201L, 10, 64, 0, "player", plan(stack(b, 1), 8, stock, recipe));
                ProcessingOrderJob second = ProcessingOrderJob
                    .create(202L, 10, 64, 0, "player", plan(stack(b, 1), 8, stock, recipe));
                assertTrue(first.begin(host));
                assertTrue(second.begin(host));
                int most = 0;
                long firstDone = -1L;
                for (int i = 0; i < 900 && !(first.isFinished() && second.isFinished()); i++) {
                    first.tick(host);
                    second.tick(host);
                    if (i == 0 && !first.engine()
                        .isActive()) {
                        ProcessingOrderJob waits = first; // the turn of the other one came first
                        first = second;
                        second = waits;
                    }
                    most = Math.max(most, machine.countIngredient(key(a)));
                    if (cancelSecond && i == 15) {
                        second.cancel(host);
                    }
                    machine.tick();
                    assertEquals(16L, total(host, machine, first, second), name + " step " + i);
                    if (firstDone < 0L && first.isFinished()) {
                        firstDone = host.storage.count(key(b));
                    }
                }
                assertEquals(ProcessingOrderJob.State.DONE, first.state(), name + first.message());
                assertEquals(
                    cancelSecond ? ProcessingOrderJob.State.CANCELLED : ProcessingOrderJob.State.DONE,
                    second.state(),
                    name + second.message());
                assertEquals(8L, firstDone, name + ": the first order gets exactly its own");
                assertEquals(cancelSecond ? 8L : 16L, host.storage.count(key(b)), name);
                assertEquals(cancelSecond ? 8L : 0L, host.storage.count(key(a)), name);
                if (lock == ProcessingSettings.LockMode.OFF) {
                    assertTrue(most > 8, name + ": both orders lie in the machine, most " + most);
                } else {
                    assertTrue(most <= 1, name + ": the lock keeps one run, most " + most);
                }
            }
        }
    }

    private int runsLoadedAtOnce(String name, ProcessingSettings.LockMode lock) {
        Item a = item("order_fill_a_" + name);
        Item b = item("order_fill_b_" + name);
        TaughtRecipe recipe = recipe("order_fill_" + name, b, a);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(a), 32L);
        CraftPlan plan = plan(stack(b, 1), 32, stock, recipe);
        OrderHost host = new OrderHost();
        host.storage.put(a, 32);
        FaithfulMachine machine = new FaithfulMachine("m", "test:faithful").attach(recipe);
        machine.cookTicks = 2;
        machine.inputCapacity = 64;
        ProcessingSettings settings = new ProcessingSettings();
        settings.setLockMode(lock);
        host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 3, machine, settings, false));
        ProcessingOrderJob job = ProcessingOrderJob.create(107L, 10, 64, 0, "player", plan);
        assertNotNull(job);
        assertTrue(job.begin(host));
        advance(host, machine, 900, job);
        assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
        assertEquals(32L, host.storage.count(key(b)));
        assertEquals(0L, host.storage.count(key(a)));
        return machine.maxRunsInside;
    }

    /** The calculators of the highest tier allow many jobs; that is not the number of furnaces. */
    @Test
    void anOrderIsDividedByTheFurnacesAndNotByTheTier() {
        for (SccTier tier : SccTier.values()) {
            Item a = item("order_divide_a_" + tier.id());
            Item b = item("order_divide_b_" + tier.id());
            TaughtRecipe recipe = recipe("order_divide_" + tier.id(), b, a);
            Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
            stock.put(key(a), 8L);
            CraftPlan plan = plan(stack(b, 1), 8, stock, recipe);
            OrderHost host = new OrderHost();
            host.storage.put(a, 8);
            FaithfulMachine[] machines = new FaithfulMachine[2];
            for (int i = 0; i < 2; i++) {
                machines[i] = new FaithfulMachine("divide" + i, "test:faithful").attach(recipe);
                machines[i].cookTicks = 10;
                machines[i].inputCapacity = 64;
                ProcessingSettings settings = new ProcessingSettings();
                settings.setLockMode(ProcessingSettings.LockMode.OFF);
                host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 3 + i, machines[i], settings, false, tier));
            }
            ProcessingOrderJob job = ProcessingOrderJob.create(108L, 10, 64, 0, "player", plan);
            assertNotNull(job);
            assertTrue(job.begin(host));
            for (int i = 0; i < 900 && !job.isFinished(); i++) {
                job.tick(host);
                machines[0].tick();
                machines[1].tick();
            }
            assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
            assertEquals(8L, host.storage.count(key(b)));
            assertEquals(4, machines[0].maxRunsInside, tier.id());
            assertEquals(4, machines[1].maxRunsInside, tier.id());
        }
    }

    /** Three furnaces, eight charcoal and eight more while they still work: the second order is divided as well. */
    @Test
    void aSecondOrderIsDividedByTheFurnacesThatStillWork() {
        for (SccTier tier : new SccTier[] { SccTier.BASIC, SccTier.SINGULARITY }) {
            for (int later : new int[] { 1, 10, 45, 50, 62, 70 }) {
                for (boolean cancel : new boolean[] { false, true }) {
                    String name = "second_" + tier.id() + later + cancel;
                    Item a = item("a_" + name);
                    Item b = item("b_" + name);
                    TaughtRecipe recipe = recipe(name, b, a);
                    Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
                    stock.put(key(a), 8L);
                    OrderHost host = new OrderHost();
                    host.storage.put(a, 16);
                    FaithfulMachine[] machines = new FaithfulMachine[3];
                    for (int i = 0; i < 3; i++) {
                        machines[i] = new FaithfulMachine(name + i, "test:faithful").attach(recipe);
                        machines[i].cookTicks = 20;
                        machines[i].inputCapacity = 64;
                        ProcessingSettings settings = new ProcessingSettings();
                        settings.setLockMode(ProcessingSettings.LockMode.OFF);
                        host.slots
                            .add(new ProcessingOrderHost.MachineSlot(1, 2, 3 + i, machines[i], settings, false, tier));
                    }
                    ProcessingOrderJob first = ProcessingOrderJob
                        .create(301L, 10, 64, 0, "player", plan(stack(b, 1), 8, stock, recipe));
                    ProcessingOrderJob second = ProcessingOrderJob
                        .create(302L, 10, 64, 0, "player", plan(stack(b, 1), 8, stock, recipe));
                    assertTrue(first.begin(host));
                    int ticks = 0;
                    for (; ticks < 900 && !(first.isFinished() && second.isFinished()); ticks++) {
                        if (ticks == later) {
                            assertTrue(second.begin(host));
                        }
                        first.tick(host);
                        if (ticks >= later) {
                            second.tick(host);
                        }
                        if (cancel && ticks == later + 5) {
                            second.cancel(host);
                        }
                        for (FaithfulMachine machine : machines) {
                            machine.tick();
                        }
                    }
                    assertEquals(ProcessingOrderJob.State.DONE, first.state(), name + first.message());
                    assertTrue(second.isFinished(), name + second.message());
                    assertEquals(16L, host.storage.count(key(a)) + host.storage.count(key(b)), name + ": nothing lost");
                    if (cancel) {
                        assertTrue(host.storage.count(key(b)) >= 8L, name);
                        continue;
                    }
                    assertEquals(16L, host.storage.count(key(b)), name);
                    String shares = machines[0].runsFinished + " "
                        + machines[1].runsFinished
                        + " "
                        + machines[2].runsFinished;
                    for (FaithfulMachine machine : machines) {
                        assertTrue(machine.runsFinished >= 4 && machine.runsFinished <= 6, name + ": " + shares);
                    }
                    assertTrue(ticks <= later + 140, name + ": took " + ticks + " with " + shares);
                }
            }
        }
    }

    @Test
    void unloadedMachineChunkDoesNotCancelOrLoseAnOrder() {
        Item a = item("order_unload_a");
        Item b = item("order_unload_b");
        TaughtRecipe recipe = recipe("order_unload", b, a);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(a), 1L);
        CraftPlan plan = plan(stack(b, 1), 1, stock, recipe);
        OrderHost host = new OrderHost();
        host.storage.put(a, 1);
        FaithfulMachine machine = new FaithfulMachine("m", "test:faithful").attach(recipe);
        machine.cookTicks = 8;
        ProcessingOrderHost.MachineSlot slot = new ProcessingOrderHost.MachineSlot(1, 2, 3, machine);
        host.slots.add(slot);
        ProcessingOrderJob job = ProcessingOrderJob.create(104L, 10, 64, 0, "player", plan);
        assertNotNull(job);
        assertTrue(job.begin(host));
        job.tick(host);
        machine.tick();
        assertEquals(1, machine.runsStarted);
        assertEquals(0L, host.storage.count(key(a)));
        assertEquals(1, machine.runsInside());

        // Chunk unloaded: no calculators/machine in the host list for a while.
        host.slots.clear();
        for (int i = 0; i < 5; i++) {
            job.tick(host);
            assertEquals(ProcessingOrderJob.State.RUNNING, job.state());
            assertEquals(
                0L,
                job.engine()
                    .pendingReturnCount());
        }
        long pendingBefore = total(host, machine, job);

        // Loaded again: same job resumes and finishes without loss or duplication.
        host.slots.add(slot);
        for (int i = 0; i < 60 && !job.isFinished(); i++) {
            job.tick(host);
            machine.tick();
            assertEquals(pendingBefore, total(host, machine, job));
        }
        assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
        assertEquals(1L, host.storage.count(key(b)));
        assertEquals(0L, host.storage.count(key(a)));
        assertTrue(machine.inputs.isEmpty() && machine.outputs.isEmpty());
    }
}
