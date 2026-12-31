package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.wearTool;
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
import net.minecraftforge.oredict.OreDictionary;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.load.WorkLoad;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.FakeMachine;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.TestStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;

/** Asynchronous processing orders: waiting, progress, cancel, machine gone, save/load. */
class ProcessingOrderJobTest {

    @BeforeEach
    void clearShareState() {
        OrderShare.clear();
    }

    @AfterEach
    void clearShareStateAfter() {
        OrderShare.clear();
    }

    private static final class FakeHost implements ProcessingOrderHost {

        final TestStore storage = new TestStore();
        final List<MachineSlot> slots = new ArrayList<MachineSlot>();
        final List<String> progressLog = new ArrayList<String>();
        boolean working;
        String status = "";
        String message = "";
        long delivered;
        long target;
        long runsDone;
        long runsPlanned;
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
            long target, long runsDone, long runsPlanned) {
            this.working = working;
            this.status = status == null ? "" : status;
            this.message = message == null ? "" : message;
            this.delivered = delivered;
            this.target = target;
            this.runsDone = runsDone;
            this.runsPlanned = runsPlanned;
            progressLog.add(x + "," + y + "," + z + ":" + status + ":" + delivered + "/" + target);
        }

        @Override
        public void clearProgress(int x, int y, int z) {
            clearCalls++;
            working = false;
        }
    }

    private static final class ReusableScrewdriver extends Item {

        ReusableScrewdriver() {
            setMaxStackSize(1);
        }

        @Override
        public boolean hasContainerItem(ItemStack stack) {
            return true;
        }

        @Override
        public ItemStack getContainerItem(ItemStack stack) {
            return stack.copy();
        }
    }

    private static TaughtRecipe pressRecipe(Item ingot, Item plate) {
        return new TaughtRecipe(
            "press",
            "test:press",
            key(plate),
            1,
            Collections.singletonList(new RecipeIngredient(key(ingot), 1, false)));
    }

    private static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, TaughtRecipe recipe) {
        MachineRecipeSource source = new MachineRecipeSource(RecipeSource.empty(), Collections.singletonList(recipe));
        CraftPlan plan = CraftPlanner.plan(target, amount, stock, source, FluidStore.empty(), FluidOption.AUTO);
        assertTrue(plan.isPossible(), "plan must be possible, missing=" + plan.getMissingItems());
        return plan;
    }

    private static void advance(FakeHost host, FakeMachine machine, ProcessingOrderJob job, int steps) {
        for (int i = 0; i < steps && !job.isFinished(); i++) {
            job.tick(host);
            if (machine != null) {
                machine.tick();
            }
        }
    }

    @Test
    void orderWaitsForMachineWithoutBlockingThenCompletesWithVisibleProgress() {
        Item ingot = item("ingot");
        Item plate = item("plate");
        TaughtRecipe recipe = pressRecipe(ingot, plate);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 2L);
        CraftPlan plan = plan(stack(plate, 1), 1, stock, recipe);

        FakeHost host = new FakeHost();
        host.storage.put(ingot, 2);
        ProcessingOrderJob job = ProcessingOrderJob.create(1L, 10, 64, 0, "player", plan);
        assertNotNull(job);
        assertTrue(job.begin(host));
        assertEquals(1L, host.storage.count(key(ingot)));
        assertEquals(
            1L,
            job.stock()
                .count(key(ingot)));

        // No machine yet: the order waits, nothing is lost or consumed.
        job.tick(host);
        job.tick(host);
        assertEquals(ProcessingOrderJob.State.RUNNING, job.state());
        assertTrue(job.isWaitingForMachine());
        assertTrue(
            job.stock()
                .hasAll(Collections.singletonMap(key(ingot), 1L)));
        assertEquals(1L, host.storage.count(key(ingot)));

        FakeMachine machine = new FakeMachine("m1", "test:press").attach(recipe, 2);
        host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 3, machine));
        advance(host, machine, job, 20);
        assertEquals(ProcessingOrderJob.State.DONE, job.state());
        assertTrue(
            job.stock()
                .isEmpty());
        assertEquals(1L, host.storage.count(key(plate)));
        assertEquals(1L, host.storage.count(key(ingot)), "unused stock stays in storage");
        assertFalse(host.progressLog.isEmpty(), "progress is visible in the calculator window");
        assertTrue(
            host.progressLog.get(0)
                .contains("1,2,3"));
        assertTrue(host.clearCalls > 0);
    }

    /** The storage takes nothing back, and has less of the second item than it says. */
    private static final class BrokenHost implements ProcessingOrderHost {

        final Map<ItemKey, Long> items = new LinkedHashMap<ItemKey, Long>();
        ItemKey missing;
        boolean full = true;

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
            return new ItemStore() {

                @Override
                public Map<ItemKey, Long> list() {
                    return items;
                }

                @Override
                public long count(ItemKey key) {
                    Long count = items.get(key);
                    return count == null ? 0L : count.longValue();
                }

                @Override
                public ItemStack insert(ItemStack input, boolean simulate) {
                    if (full) {
                        return input.copy();
                    }
                    ItemKey key = ItemKey.of(input);
                    items.put(key, Long.valueOf(count(key) + input.stackSize));
                    return null;
                }

                @Override
                public ItemStack extract(ItemKey key, int amount, boolean simulate) {
                    if (key.equals(missing)) {
                        return null;
                    }
                    int taken = (int) Math.min(amount, count(key));
                    items.put(key, Long.valueOf(count(key) - taken));
                    return taken <= 0 ? null : key.toStack(taken);
                }
            };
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
    }

    @Test
    void itemsOfAnOrderThatCannotStartAreKeptUntilThereIsRoom() {
        Item ingot = item("ingot");
        Item plate = item("plate");
        CraftPlan plan = plan(stack(plate, 1), 1, Collections.singletonMap(key(ingot), 2L), pressRecipe(ingot, plate));
        ProcessingOrderJob job = ProcessingOrderJob.create(1L, 0, 0, 0, "player", plan);
        BrokenHost host = new BrokenHost();
        Item other = item("other");
        host.items.put(key(ingot), 5L);
        host.items.put(key(other), 5L);
        host.missing = key(other);
        Map<ItemKey, Long> take = new LinkedHashMap<ItemKey, Long>();
        take.put(key(ingot), 3L);
        take.put(key(other), 1L);
        assertTrue(job.begin(host, take), "the order stays alive because it holds items");
        assertEquals(
            3L,
            job.stock()
                .count(key(ingot)));
        job.tick(host);
        assertFalse(job.isFinished());
        host.full = false;
        job.tick(host);
        assertEquals(ProcessingOrderJob.State.FAILED, job.state());
        assertEquals(5L, host.items.get(key(ingot)));
    }

    @Test
    void waitingOrdersAreLookedAtInTurnsAndNoneIsForgotten() {
        Item ingot = item("ingot");
        Item plate = item("plate");
        CraftPlan plan = plan(stack(plate, 1), 1, Collections.singletonMap(key(ingot), 2L), pressRecipe(ingot, plate));
        FakeHost host = new FakeHost();
        host.storage.put(ingot, 100);
        List<ProcessingOrderJob> jobs = new ArrayList<ProcessingOrderJob>();
        Map<Long, Integer> looks = new LinkedHashMap<Long, Integer>();
        for (long id = 1; id <= 40; id++) {
            ProcessingOrderJob job = ProcessingOrderJob.create(id, 10, 64, 0, "player", plan);
            assertTrue(job.begin(host));
            jobs.add(job);
            looks.put(id, 0);
        }
        OrderTurns turns = new OrderTurns();
        // Each look is said to cost a millisecond; the time of a tick is over after a few of them.
        int most = 0;
        for (long tick = 0; tick < 400; tick++) {
            int now = 0;
            for (ProcessingOrderJob job : turns.due(jobs, tick)) {
                job.tick(host);
                now++;
                looks.put(job.id(), looks.get(job.id()) + 1);
                turns.done(job, tick, 1L, 1_000_000L);
            }
            most = Math.max(most, now);
            WorkLoad.tick();
        }
        assertTrue(most <= 2, most + " orders in one tick");
        for (Map.Entry<Long, Integer> look : looks.entrySet()) {
            assertTrue(look.getValue() >= 15 && look.getValue() <= 50, "order " + look);
        }
        // Cheap looks: a waiting order rests between two of them.
        turns = new OrderTurns();
        int all = 0;
        for (long tick = 0; tick < 80; tick++) {
            for (ProcessingOrderJob job : turns.due(jobs.subList(0, 1), tick)) {
                all++;
                turns.done(job, tick, 1L, 1L);
            }
        }
        assertEquals(80 / OrderTurns.WAITING_TICKS, all);
    }

    @Test
    void runningOrderSurvivesSaveAndLoadInTheMiddleOfAMachineRun() {
        Item ingot = item("ingot");
        Item plate = item("plate");
        TaughtRecipe recipe = pressRecipe(ingot, plate);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 2L);
        CraftPlan plan = plan(stack(plate, 1), 1, stock, recipe);

        FakeHost host = new FakeHost();
        host.storage.put(ingot, 2);
        FakeMachine machine = new FakeMachine("m1", "test:press").attach(recipe, 5);
        host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 3, machine));
        ProcessingOrderJob job = ProcessingOrderJob.create(2L, 10, 64, 0, "player", plan);
        assertTrue(job.begin(host));
        for (int i = 0; i < 3; i++) {
            job.tick(host);
            machine.tick();
        }
        assertEquals(1, machine.countIngredient(key(ingot)), "ingredient is sitting in the machine");
        assertEquals(ProcessingOrderJob.State.RUNNING, job.state());

        ProcessingOrderStore store = new ProcessingOrderStore();
        store.add(job);
        net.minecraft.nbt.NBTTagCompound saved = store.writeToNBT();
        ProcessingOrderStore loadedStore = new ProcessingOrderStore();
        loadedStore.readFromNBT(saved);
        assertEquals(
            1,
            loadedStore.jobs()
                .size());
        ProcessingOrderJob loaded = loadedStore.jobs()
            .get(0);
        assertEquals(ProcessingOrderJob.State.RUNNING, loaded.state());
        assertEquals(
            key(ingot),
            loaded.steps()
                .get(0).recipe.ingredients()
                    .get(0)
                    .item());

        for (int i = 0; i < 30 && !loaded.isFinished(); i++) {
            loaded.tick(host);
            machine.tick();
        }
        assertEquals(ProcessingOrderJob.State.DONE, loaded.state(), "loaded job continues: " + loaded.message());
        assertEquals(1L, host.storage.count(key(plate)));
        assertEquals(1L, host.storage.count(key(ingot)));
        assertTrue(machine.inputs.isEmpty());
    }

    @Test
    void cancelReturnsEverythingToStorageAndClearsTheMachine() {
        Item ingot = item("ingot");
        Item plate = item("plate");
        TaughtRecipe recipe = pressRecipe(ingot, plate);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 2L);
        CraftPlan plan = plan(stack(plate, 1), 1, stock, recipe);
        FakeHost host = new FakeHost();
        host.storage.put(ingot, 2);
        FakeMachine machine = new FakeMachine("m1", "test:press").attach(recipe, 100);
        host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 3, machine));
        ProcessingOrderJob job = ProcessingOrderJob.create(3L, 10, 64, 0, "player", plan);
        assertTrue(job.begin(host));
        for (int i = 0; i < 5; i++) {
            job.tick(host);
            machine.tick();
        }
        assertEquals(1, machine.countIngredient(key(ingot)));
        assertTrue(job.cancel(host));
        machine.running = false;
        for (int i = 0; i < 20 && !job.isFinished(); i++) {
            job.tick(host);
        }
        assertEquals(ProcessingOrderJob.State.CANCELLED, job.state(), "message=" + job.message());
        assertEquals(2L, host.storage.count(key(ingot)), "all items are back");
        assertEquals(0L, host.storage.count(key(plate)));
        assertTrue(machine.inputs.isEmpty());
        assertTrue(
            job.stock()
                .isEmpty());
    }

    @Test
    void machineDisappearingReturnsEverythingInsteadOfLosingIt() {
        Item ingot = item("ingot");
        Item plate = item("plate");
        TaughtRecipe recipe = pressRecipe(ingot, plate);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 2L);
        CraftPlan plan = plan(stack(plate, 1), 1, stock, recipe);
        FakeHost host = new FakeHost();
        host.storage.put(ingot, 2);
        FakeMachine machine = new FakeMachine("m1", "test:press").attach(recipe, 100);
        host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 3, machine));
        ProcessingOrderJob job = ProcessingOrderJob.create(4L, 10, 64, 0, "player", plan);
        assertTrue(job.begin(host));
        for (int i = 0; i < 5; i++) {
            job.tick(host);
            machine.tick();
        }
        assertEquals(1, machine.countIngredient(key(ingot)));
        machine.available = false;
        for (int i = 0; i < 20 && !job.isFinished(); i++) {
            job.tick(host);
        }
        assertEquals(ProcessingOrderJob.State.FAILED, job.state());
        assertEquals(2L, host.storage.count(key(ingot)), "input and tool come back when the machine disappears");
        assertEquals(0L, host.storage.count(key(plate)));
        assertTrue(machine.inputs.isEmpty());
        assertTrue(
            job.stock()
                .isEmpty());
    }

    @Test
    void selfConsumingOrderPullsTheSeedFromLiveStockAndDeliversNetGain() {
        Item potato = item("potato");
        Item poison = item("poison");
        TaughtRecipe self = new TaughtRecipe(
            "self",
            "test:potato",
            key(potato),
            4,
            Arrays.asList(new RecipeIngredient(key(potato), 1, false), new RecipeIngredient(key(poison), 1, false)));
        MachineRecipeSource source = new MachineRecipeSource(RecipeSource.empty(), Collections.singletonList(self));
        Map<ItemKey, Long> planning = new LinkedHashMap<ItemKey, Long>();
        planning.put(key(poison), 1L);
        Map<ItemKey, Long> seeds = new LinkedHashMap<ItemKey, Long>();
        seeds.put(key(potato), 1L);
        CraftPlan plan = CraftPlanner.plan(
            stack(potato, 1),
            3,
            planning,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            seeds,
            Collections.<ItemKey>emptySet());
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        Map<ItemKey, Long> initialTake = new LinkedHashMap<ItemKey, Long>();
        initialTake.put(key(poison), 1L);

        FakeHost host = new FakeHost();
        host.storage.put(poison, 1);
        host.storage.put(potato, 1);
        FakeMachine machine = new FakeMachine("m1", "test:potato").attach(self, 2);
        host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 3, machine));
        ProcessingOrderJob job = ProcessingOrderJob.create(5L, 10, 64, 0, "player", plan);
        assertTrue(job.begin(host, initialTake));
        advance(host, machine, job, 30);
        assertEquals(ProcessingOrderJob.State.DONE, job.state(), "message=" + job.message());
        assertEquals(4L, host.storage.count(key(potato)), "one seed became four: net gain 3");
        assertEquals(0L, host.storage.count(key(poison)));
        assertTrue(
            job.stock()
                .isEmpty());
    }

    @Test
    void mixedTableAndMachineOrderRunsTableStepThenMachineStep() {
        Item log = item("log");
        Item plank = item("plank");
        Item ingot = item("ingot");
        Item machineOut = item("machine_out");
        RecipeSource table = new RecipeSource() {

            @Override
            public java.util.List<io.github.miguelsilvaporto.sccport.craft.CraftRecipe> recipesFor(ItemKey output) {
                if (key(plank).equals(output)) {
                    return Collections.singletonList(
                        io.github.miguelsilvaporto.sccport.craft.CraftRecipe.of(
                            stack(plank, 2),
                            io.github.miguelsilvaporto.sccport.craft.Ingredient.of(stack(log, 1))));
                }
                return Collections.emptyList();
            }
        };
        TaughtRecipe machineRecipe = new TaughtRecipe(
            "combine",
            "test:assembler",
            key(machineOut),
            1,
            Arrays.asList(new RecipeIngredient(key(ingot), 1, false), new RecipeIngredient(key(plank), 2, false)));
        MachineRecipeSource source = new MachineRecipeSource(table, Collections.singletonList(machineRecipe));
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(log), 1L);
        stock.put(key(ingot), 1L);
        CraftPlan plan = CraftPlanner
            .plan(stack(machineOut, 1), 1, stock, source, FluidStore.empty(), FluidOption.AUTO);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertEquals(
            2,
            plan.getSteps()
                .size());

        FakeHost host = new FakeHost();
        host.storage.put(log, 1);
        host.storage.put(ingot, 1);
        FakeMachine machine = new FakeMachine("m1", "test:assembler").attach(machineRecipe, 2);
        host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 3, machine));
        ProcessingOrderJob job = ProcessingOrderJob.create(6L, 10, 64, 0, "player", plan);
        assertNotNull(job);
        assertTrue(job.begin(host));
        advance(host, machine, job, 40);
        assertEquals(ProcessingOrderJob.State.DONE, job.state(), "message=" + job.message());
        assertEquals(1L, host.storage.count(key(machineOut)));
        assertEquals(0L, host.storage.count(key(log)));
        assertEquals(0L, host.storage.count(key(ingot)));
        assertEquals(0L, host.storage.count(key(plank)));
    }

    @Test
    void tableStepWearsItsToolAndBrokenToolsDoNotComeBack() {
        Item ingot = item("wear_ingot");
        Item part = item("wear_part");
        Item product = item("wear_product");
        Item file = wearTool("wear_file", 3);
        final CraftRecipe tableRecipe = CraftRecipe
            .of(stack(part, 1), Arrays.asList(Ingredient.of(stack(ingot, 1)), Ingredient.of(stack(file, 1))));
        final ItemKey partKey = key(part);
        RecipeSource tables = output -> partKey.equals(output) ? Collections.singletonList(tableRecipe)
            : Collections.<CraftRecipe>emptyList();
        TaughtRecipe machineRecipe = new TaughtRecipe(
            "wear_combine",
            "test:assembler",
            key(product),
            1,
            Collections.singletonList(new RecipeIngredient(partKey, 4, false)));
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 4L);
        stock.put(key(file), 2L);
        CraftPlan plan = CraftPlanner.plan(
            stack(product, 1),
            1,
            stock,
            new MachineRecipeSource(tables, Collections.singletonList(machineRecipe)),
            FluidStore.empty(),
            FluidOption.AUTO);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertEquals(
            2,
            plan.getSteps()
                .size());
        assertEquals(
            Long.valueOf(1L),
            plan.getItemsLeft()
                .get(key(file, 1)),
            "four uses wear one file by one");
        assertFalse(
            plan.getItemsLeft()
                .containsKey(key(file)),
            "one file is used up by three uses");

        FakeHost host = new FakeHost();
        host.storage.put(ingot, 4);
        host.storage.put(stack(file, 1));
        host.storage.put(stack(file, 1));
        FakeMachine machine = new FakeMachine("m1", "test:assembler").attach(machineRecipe, 2);
        host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 3, machine));
        ProcessingOrderJob job = ProcessingOrderJob.create(8L, 10, 64, 0, "player", plan);
        assertNotNull(job);
        assertTrue(job.begin(host));
        job = ProcessingOrderJob.readFromNBT(job.writeToNBT());
        advance(host, machine, job, 80);

        assertEquals(ProcessingOrderJob.State.DONE, job.state(), "message=" + job.message());
        assertEquals(1L, host.storage.count(key(product)));
        assertEquals(0L, host.storage.count(key(ingot)));
        assertEquals(1L, host.storage.count(key(file, 1)), "the surviving tool comes back worn by one use");
        assertEquals(0L, host.storage.count(key(file)), "the broken tool and fresh tools do not come back");
        assertTrue(machine.tools.isEmpty());
        assertTrue(
            job.stock()
                .isEmpty());
    }

    @Test
    void realCircuitConvertedFromAnyProgrammedCircuitIsKeptAndComesBack() {
        Item ingot = item("circuit_order_ingot");
        Item plate = item("circuit_order_plate");
        Item circuit = item("programmed_circuit");
        Item screwdriver = new ReusableScrewdriver();
        TaughtRecipe machineRecipe = new TaughtRecipe(
            "real-circuit-order",
            "test:circuit_machine",
            key(plate),
            1,
            Collections.singletonList(new RecipeIngredient(key(ingot), 1, false)),
            null,
            null,
            null,
            false,
            key(circuit, 4),
            null,
            -1,
            -1);
        final CraftRecipe conversion = CraftRecipe.of(
            stack(circuit, 1, 4),
            Arrays.asList(
                Ingredient.of(stack(circuit, 1, OreDictionary.WILDCARD_VALUE)),
                Ingredient.of(stack(screwdriver, 1))));
        RecipeSource table = new RecipeSource() {

            @Override
            public java.util.List<CraftRecipe> recipesFor(ItemKey output) {
                if (key(circuit, 4).equals(output)) {
                    return Collections.singletonList(conversion);
                }
                return Collections.emptyList();
            }
        };
        MachineRecipeSource source = new MachineRecipeSource(table, Collections.singletonList(machineRecipe));
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 1L);
        stock.put(key(circuit, 1), 1L);
        stock.put(ItemKey.of(stack(screwdriver, 1)), 1L);
        CraftPlan plan = CraftPlanner.plan(stack(plate, 1), 1, stock, source, FluidStore.empty(), FluidOption.AUTO);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertEquals(
            2,
            plan.getSteps()
                .size());

        FakeHost host = new FakeHost();
        host.storage.put(ingot, 1);
        host.storage.put(stack(circuit, 1, 1));
        host.storage.put(stack(screwdriver, 1));
        FakeMachine machine = new FakeMachine("m1", "test:circuit_machine").attach(machineRecipe, 2);
        host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 3, machine));
        ProcessingOrderJob job = ProcessingOrderJob.create(7L, 10, 64, 0, "player", plan);
        assertNotNull(job);
        assertTrue(job.begin(host));
        advance(host, machine, job, 60);
        assertEquals(ProcessingOrderJob.State.DONE, job.state(), "message=" + job.message());
        assertEquals(1L, host.storage.count(key(plate)));
        assertEquals(1L, host.storage.count(key(circuit, 4)), "the wanted circuit comes back to storage");
        assertEquals(0L, host.storage.count(key(circuit, 1)), "the old circuit became the wanted one");
        assertEquals(1L, host.storage.count(ItemKey.of(stack(screwdriver, 1))), "the table tool is kept");
        assertEquals(0L, host.storage.count(key(ingot)));
        assertTrue(machine.tools.isEmpty(), "the real circuit was taken out of the machine");
        assertTrue(
            job.stock()
                .isEmpty());
    }

    @Test
    void tableStepWaitsForItsToolBeforeUsingMaterials() {
        Item ingot = item("tool_wait_ingot");
        Item part = item("tool_wait_part");
        Item product = item("tool_wait_product");
        Item file = wearTool("tool_wait_file", 4);
        final ItemKey partKey = key(part);
        final ItemKey fileKey = key(file);
        CraftRecipe use = CraftRecipe
            .of(stack(part, 1), Arrays.asList(Ingredient.of(stack(ingot, 1)), Ingredient.of(stack(file, 1))));
        CraftRecipe makeFile = CraftRecipe
            .of(stack(file, 1), Collections.singletonList(Ingredient.of(stack(ingot, 2))));
        RecipeSource tables = new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey output) {
                if (partKey.equals(output)) {
                    return Collections.singletonList(use);
                }
                if (fileKey.equals(output)) {
                    return Collections.singletonList(makeFile);
                }
                return Collections.emptyList();
            }
        };
        TaughtRecipe machineRecipe = new TaughtRecipe(
            "tool_wait_combine",
            "test:assembler",
            key(product),
            1,
            Collections.singletonList(new RecipeIngredient(partKey, 3, false)));
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 4L);
        CraftPlan plan = CraftPlanner.plan(
            stack(product, 1),
            1,
            stock,
            new MachineRecipeSource(tables, Collections.singletonList(machineRecipe)),
            FluidStore.empty(),
            FluidOption.AUTO);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertEquals(
            3,
            plan.getSteps()
                .size());
        assertEquals(
            Long.valueOf(1L),
            plan.getItemsLeft()
                .get(key(file, 3)),
            "the crafted file survives the three uses");

        FakeHost host = new FakeHost();
        host.storage.put(ingot, 4);
        FakeMachine machine = new FakeMachine("m1", "test:assembler").attach(machineRecipe, 2);
        host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 3, machine));
        ProcessingOrderJob job = ProcessingOrderJob.create(12L, 10, 64, 0, "player", plan);
        assertNotNull(job);
        assertTrue(job.begin(host));
        advance(host, machine, job, 80);

        assertEquals(ProcessingOrderJob.State.DONE, job.state(), "message=" + job.message());
        assertEquals(1L, host.storage.count(key(product)));
        assertEquals(1L, host.storage.count(key(file, 3)), "the crafted tool returns worn by three uses");
        assertEquals(0L, host.storage.count(key(ingot)));
    }

    @Test
    void tableToolProducedByMachineIsAwaitedBeforeWearing() {
        Item iron = item("machine_tool_iron");
        Item part = item("machine_tool_part");
        Item product = item("machine_tool_product");
        Item file = wearTool("machine_tool_file", 4);
        final CraftRecipe use = CraftRecipe
            .of(stack(part, 1), Arrays.asList(Ingredient.of(stack(iron, 1)), Ingredient.of(stack(file, 1))));
        final ItemKey partKey = key(part);
        RecipeSource tables = output -> partKey.equals(output) ? Collections.singletonList(use)
            : Collections.<CraftRecipe>emptyList();
        TaughtRecipe makeFile = new TaughtRecipe(
            "machine_tool_make_file",
            "test:assembler",
            key(file),
            1,
            Collections.singletonList(new RecipeIngredient(key(iron), 1, false)));
        TaughtRecipe combine = new TaughtRecipe(
            "machine_tool_combine",
            "test:press",
            key(product),
            1,
            Collections.singletonList(new RecipeIngredient(partKey, 1, false)));
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(iron), 2L);
        CraftPlan plan = CraftPlanner.plan(
            stack(product, 1),
            1,
            stock,
            new MachineRecipeSource(tables, Arrays.asList(makeFile, combine)),
            FluidStore.empty(),
            FluidOption.AUTO);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertEquals(
            3,
            plan.getSteps()
                .size());
        assertEquals(
            Long.valueOf(1L),
            plan.getItemsLeft()
                .get(key(file, 1)),
            "the machine-made file is worn once");

        FakeHost host = new FakeHost();
        host.storage.put(iron, 2);
        FakeMachine make = new FakeMachine("make_file", "test:assembler").attach(makeFile, 2);
        FakeMachine press = new FakeMachine("press", "test:press").attach(combine, 2);
        host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 3, make));
        host.slots.add(new ProcessingOrderHost.MachineSlot(2, 2, 3, press));
        ProcessingOrderJob job = ProcessingOrderJob.create(13L, 10, 64, 0, "player", plan);
        assertNotNull(job);
        assertTrue(job.begin(host));
        for (int i = 0; i < 120 && !job.isFinished(); i++) {
            job.tick(host);
            make.tick();
            press.tick();
        }

        assertEquals(ProcessingOrderJob.State.DONE, job.state(), "message=" + job.message());
        assertEquals(1L, host.storage.count(key(product)));
        assertEquals(0L, host.storage.count(key(iron)));
        assertEquals(1L, host.storage.count(key(file, 1)), "the machine-made file comes back worn once");
        assertEquals(0L, host.storage.count(key(file)), "the fresh machine-made file is not given back unused");
    }

    @Test
    void planDeltasAndChanceBoundsAccountForEverythingAfterAnOrder() {
        Item ingot = item("count_ingot");
        Item plate = item("count_plate");
        Item dust = item("count_dust");
        TaughtRecipe recipe = new TaughtRecipe(
            "count_press",
            "test:press",
            key(plate),
            1,
            Collections.singletonList(new RecipeIngredient(key(ingot), 1, false)),
            null,
            Collections.singletonList(new RecipeByproduct(key(dust), 1, 5000)),
            null,
            false,
            null,
            null,
            -1,
            -1);
        Map<ItemKey, Long> initial = new LinkedHashMap<ItemKey, Long>();
        initial.put(key(ingot), 2L);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>(initial);
        CraftPlan plan = plan(stack(plate, 1), 2, stock, recipe);
        assertFalse(
            plan.getItemsLeft()
                .containsKey(key(dust)),
            "a 50% output is not guaranteed in the plan");

        FakeHost host = new FakeHost();
        host.storage.put(ingot, 2);
        FakeMachine machine = new FakeMachine("m1", "test:press").attach(recipe, 2);
        machine.extraOutputKey = key(dust);
        machine.extraOutputCount = 1;
        host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 3, machine));
        ProcessingOrderJob job = ProcessingOrderJob.create(14L, 10, 64, 0, "player", plan);
        assertNotNull(job);
        assertTrue(job.begin(host));
        advance(host, machine, job, 60);
        assertEquals(ProcessingOrderJob.State.DONE, job.state(), "message=" + job.message());

        Map<ItemKey, Long> expected = new LinkedHashMap<ItemKey, Long>(initial);
        for (Map.Entry<ItemKey, Long> entry : plan.getItemsTaken()
            .entrySet()) {
            long left = expected.get(entry.getKey()) == null ? 0L
                : expected.get(entry.getKey())
                    .longValue();
            expected.put(
                entry.getKey(),
                Long.valueOf(
                    Math.max(
                        0L,
                        left - entry.getValue()
                            .longValue())));
        }
        for (Map.Entry<ItemKey, Long> entry : plan.getItemsLeft()
            .entrySet()) {
            long have = expected.get(entry.getKey()) == null ? 0L
                : expected.get(entry.getKey())
                    .longValue();
            expected.put(
                entry.getKey(),
                Long.valueOf(
                    have + entry.getValue()
                        .longValue()));
        }
        Map<ItemKey, Long> chanceMax = new LinkedHashMap<ItemKey, Long>();
        for (CraftStep step : plan.getSteps()) {
            for (CraftRecipe.ItemOutput output : step.getRecipe()
                .getChanceOutputs()) {
                if (output.getChance() < 10000) {
                    long have = chanceMax.get(output.getItem()) == null ? 0L
                        : chanceMax.get(output.getItem())
                            .longValue();
                    chanceMax.put(output.getItem(), Long.valueOf(have + output.getCount() * step.getTimes()));
                }
            }
        }
        Map<ItemKey, Long> actual = new LinkedHashMap<ItemKey, Long>(host.storage.list());
        for (Map.Entry<ItemKey, Long> entry : actual.entrySet()) {
            if (entry.getValue() == null || entry.getValue()
                .longValue() <= 0L) {
                continue;
            }
            long want = expected.get(entry.getKey()) == null ? 0L
                : expected.get(entry.getKey())
                    .longValue();
            long allowed = chanceMax.get(entry.getKey()) == null ? 0L
                : chanceMax.get(entry.getKey())
                    .longValue();
            assertTrue(
                entry.getValue()
                    .longValue() >= want
                    && entry.getValue()
                        .longValue() <= want + allowed,
                "actual " + entry
                    .getKey() + "=" + entry.getValue() + " must stay in [" + want + ", " + (want + allowed) + "]");
        }
        for (Map.Entry<ItemKey, Long> entry : expected.entrySet()) {
            long want = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            if (want > 0L) {
                assertEquals(
                    Long.valueOf(want),
                    actual.get(entry.getKey()),
                    "guaranteed item must match exactly: " + entry.getKey());
            }
        }
        assertEquals(Long.valueOf(2L), actual.get(key(plate)));
        assertEquals(Long.valueOf(2L), actual.get(key(dust)), "both runs produced the allowed chance byproduct");
    }

    @Test
    void anyKindOfItemBecomesTheRealItemOfThePlan() {
        Item sand = item("sand");
        Item glass = item("glass");
        TaughtRecipe any = new TaughtRecipe(
            "furnace",
            "test:furnace",
            key(glass),
            1,
            Collections.singletonList(new RecipeIngredient(ItemKey.of(stack(sand, 1, 32767)), 1, false)));
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(ItemKey.of(stack(sand, 1, 0)), 3L);
        stock.put(ItemKey.of(stack(sand, 1, 1)), 2L);
        ProcessingOrderJob job = ProcessingOrderJob
            .create(1L, 10, 64, 0, "player", plan(stack(glass, 1), 5, stock, any));
        assertNotNull(job);
        long[] runs = new long[2];
        for (ProcessingOrderJob.Step step : job.steps()) {
            assertEquals(
                1,
                step.recipe.ingredients()
                    .size());
            runs[step.recipe.ingredients()
                .get(0)
                .item()
                .getDamage()] += step.times;
        }
        assertEquals(3L, runs[0]);
        assertEquals(2L, runs[1]);
    }

    /** Report 180: "1 A and 8 B give 4 A" gains three; the A that goes in must not be given back twice. */
    @Test
    void tableStepThatUsesItsOwnResultCreditsOnlyTheGainInAnOrderWithMachineSteps() {
        Item ingot = item("ingot");
        Item plate = item("plate");
        Item product = item("product");
        TaughtRecipe press = pressRecipe(ingot, plate);
        List<Ingredient> ingredients = new ArrayList<Ingredient>();
        ingredients.add(Ingredient.of(stack(product, 1)));
        for (int i = 0; i < 8; i++) {
            ingredients.add(Ingredient.of(stack(plate, 1)));
        }
        final CraftRecipe table = CraftRecipe.of(stack(product, 4), ingredients);
        final ItemKey made = key(product);
        RecipeSource tables = output -> made.equals(output) ? Collections.singletonList(table)
            : Collections.<CraftRecipe>emptyList();
        CraftPlan plan = CraftPlanner.plan(
            stack(product, 1),
            6,
            Collections.singletonMap(key(ingot), 16L),
            new MachineRecipeSource(tables, Collections.singletonList(press)),
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            Collections.singletonMap(made, 1L),
            Collections.<ItemKey>emptySet());
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());

        FakeHost host = new FakeHost();
        host.storage.put(ingot, 16);
        host.storage.put(product, 1);
        FakeMachine machine = new FakeMachine("m1", "test:press").attach(press, 1);
        host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, 3, machine));
        ProcessingOrderJob job = ProcessingOrderJob.create(9L, 10, 64, 0, "player", plan);
        assertTrue(job.begin(host));
        for (int i = 0; i < 400 && !job.isFinished(); i++) {
            job.tick(host);
            machine.tick();
            if (i == 20) {
                job = ProcessingOrderJob.readFromNBT(job.writeToNBT());
            }
        }
        assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
        assertEquals(7L, host.storage.count(made), "one before, two runs that gain three each");
        assertEquals(0L, host.storage.count(key(ingot)));
        assertEquals(0L, host.storage.count(key(plate)));
        assertEquals(7L, host.storage.total(), "nothing else appears");
    }
}
