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

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.FakeMachine;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.TestFluidStore;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.TestStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class ProcessingEngineTest {

    private static TaughtRecipe recipe(String id, String machine, ItemStack output, RecipeIngredient... inputs) {
        return new TaughtRecipe(id, machine, ItemKey.of(output), output.stackSize, Arrays.asList(inputs));
    }

    private static void advance(ProcessingEngine engine, FakeMachine... machines) {
        engine.tick(Arrays.asList(machines));
    }

    @Test
    void idlePullAndDrainReadTheSettingsAndNeverTouchABusyRunningOrOwnedMachine() {
        Item out = item("idle_out");
        Fluid fluid = new Fluid("scc_idle_fluid");
        FluidKey fluidKey = FluidKey.of(fluid, null);
        TestStore store = new TestStore();
        TestFluidStore fluids = new TestFluidStore();
        FakeMachine machine = new FakeMachine("idle", "test:press");
        ProcessingSettings settings = new ProcessingSettings();
        ProcessingEngine engine = new ProcessingEngine(store);
        engine.setFluidStore(fluids);
        engine.applySettings(settings);

        machine.putOutput(stack(out, 5));
        machine.outputFluids.put(fluidKey, 1000);
        machine.fluids.put(fluidKey, 500);
        engine.tick(Collections.singletonList(machine));
        assertEquals(5L, store.count(key(out)), "default auto pull pulls finished output items");
        assertTrue(
            machine.outputContents()
                .isEmpty());
        assertEquals(
            1000,
            machine.outputFluids.get(fluidKey)
                .intValue(),
            "auto drain is off by default");
        assertEquals(
            500,
            machine.fluids.get(fluidKey)
                .intValue());

        settings.setAutoPull(false);
        settings.setAutoDrain(true);
        machine.putOutput(stack(out, 2));
        engine.tick(Collections.singletonList(machine));
        assertEquals(5L, store.count(key(out)), "auto pull off leaves finished output in the machine");
        assertEquals(
            2,
            machine.outputContents()
                .get(key(out))
                .intValue());
        assertEquals(1500L, fluids.getAmount(fluidKey), "auto drain takes output and unused input fluids");
        assertTrue(machine.outputFluids.isEmpty());
        assertTrue(
            machine.inputFluids()
                .isEmpty());

        machine.busy = true;
        machine.takeOutput(key(out), 100);
        machine.putOutput(stack(out, 3));
        machine.outputFluids.put(fluidKey, 200);
        machine.fluids.put(fluidKey, 100);
        engine.tick(Collections.singletonList(machine));
        assertEquals(
            3,
            machine.outputContents()
                .get(key(out))
                .intValue(),
            "busy machine is not touched");
        assertEquals(
            200,
            machine.outputFluids.get(fluidKey)
                .intValue());
        assertEquals(
            100,
            machine.fluids.get(fluidKey)
                .intValue());
        machine.busy = false;
        machine.running = true;
        engine.tick(Collections.singletonList(machine));
        assertEquals(
            3,
            machine.outputContents()
                .get(key(out))
                .intValue(),
            "running machine is not touched");
        assertEquals(
            200,
            machine.outputFluids.get(fluidKey)
                .intValue());
        assertEquals(
            100,
            machine.fluids.get(fluidKey)
                .intValue());
        machine.running = false;

        CappedFluidStore capped = new CappedFluidStore(300L);
        ProcessingEngine cappedEngine = new ProcessingEngine(new TestStore());
        cappedEngine.setFluidStore(capped);
        cappedEngine.applySettings(settings);
        FakeMachine cappedMachine = new FakeMachine("capped", "test:press");
        cappedMachine.outputFluids.put(fluidKey, 1000);
        cappedMachine.fluids.put(fluidKey, 500);
        cappedEngine.tick(Collections.singletonList(cappedMachine));
        assertEquals(300L, capped.getAmount(fluidKey), "only the room in the network is drained");
        assertEquals(
            700,
            cappedMachine.outputFluids.get(fluidKey)
                .intValue());
        assertEquals(
            500,
            cappedMachine.fluids.get(fluidKey)
                .intValue());
    }

    private static final class CappedFluidStore implements FluidStore {

        private final long capacity;
        private final Map<FluidKey, Long> amounts = new LinkedHashMap<FluidKey, Long>();

        CappedFluidStore(long capacity) {
            this.capacity = capacity;
        }

        @Override
        public long getAmount(FluidKey fluid) {
            Long value = amounts.get(fluid);
            return value == null ? 0L : value.longValue();
        }

        @Override
        public long drain(FluidKey fluid, long amount, boolean simulate) {
            long have = getAmount(fluid);
            long taken = Math.min(have, Math.max(0L, amount));
            if (taken > 0L && !simulate) {
                amounts.put(fluid, Long.valueOf(have - taken));
            }
            return taken;
        }

        @Override
        public long fill(FluidKey fluid, long amount, boolean simulate) {
            long room = Math.max(0L, capacity - total());
            long accepted = Math.min(Math.max(0L, amount), room);
            if (accepted > 0L && !simulate) {
                amounts.put(fluid, Long.valueOf(getAmount(fluid) + accepted));
            }
            return accepted;
        }

        private long total() {
            long total = 0L;
            for (Long value : amounts.values()) {
                total += value == null ? 0L : value.longValue();
            }
            return total;
        }
    }

    @Test
    void higherPriorityOffersWinAndAreOnlySkippedWhenUnavailable() {
        Item input = item("priority_in");
        Item output = item("priority_out");
        TaughtRecipe recipe = recipe(
            "priority",
            "test:press",
            stack(output, 1),
            RecipeIngredient.of(stack(input, 1), 1));
        ProcessingSettings lowSettings = new ProcessingSettings();
        lowSettings.setPriority(-11);
        ProcessingSettings highSettings = new ProcessingSettings();
        highSettings.setPriority(64);

        FakeMachine low = new FakeMachine("low", "test:press").attach(recipe, 1);
        FakeMachine high = new FakeMachine("high", "test:press").attach(recipe, 1);
        ProcessingEngine engine = new ProcessingEngine(new TestStore().put(input, 4));
        assertTrue(engine.start(recipe, 1));
        // Low-priority calculator first in network scan order must not beat the high one.
        engine.tickOffers(
            Arrays.asList(
                new ProcessingEngine.Offer(low, lowSettings, false),
                new ProcessingEngine.Offer(high, highSettings, false)));
        assertEquals("high", engine.machineId());
        assertEquals(1, high.countIngredient(key(input)));
        assertEquals(0, low.countIngredient(key(input)));

        // A busy high-priority machine lets the lower one help.
        high.busy = true;
        ProcessingEngine fallback = new ProcessingEngine(new TestStore().put(input, 4));
        assertTrue(fallback.start(recipe, 1));
        fallback.tickOffers(
            Arrays.asList(
                new ProcessingEngine.Offer(high, highSettings, false),
                new ProcessingEngine.Offer(low, lowSettings, false)));
        assertEquals("low", fallback.machineId());
        assertEquals(1, low.countIngredient(key(input)));

        // Equal priorities keep the network scan order (stable sort).
        FakeMachine first = new FakeMachine("first", "test:press").attach(recipe, 1);
        FakeMachine second = new FakeMachine("second", "test:press").attach(recipe, 1);
        ProcessingEngine equal = new ProcessingEngine(new TestStore().put(input, 4));
        assertTrue(equal.start(recipe, 1));
        equal.tickOffers(
            Arrays.asList(
                new ProcessingEngine.Offer(first, new ProcessingSettings(), false),
                new ProcessingEngine.Offer(second, new ProcessingSettings(), false)));
        assertEquals("first", equal.machineId());
        assertEquals(0, second.countIngredient(key(input)));
    }

    private static void runToEnd(ProcessingEngine engine, FakeMachine machine) {
        for (int guard = 0; guard < 100 && !engine.isFinished(); guard++) {
            advance(engine, machine);
            if (engine.status() == ProcessingEngine.Status.WAITING_OUTPUT) {
                machine.tick();
            }
        }
    }

    /** From play: the furnace results stayed with the calculator until the whole order was through. */
    @Test
    void eachResultReachesTheStorageWhileTheOrderStillRuns() {
        Item iron = item("iron");
        Item gear = item("gear");
        TestStore store = new TestStore().put(iron, 3);
        TaughtRecipe recipe = recipe("gear", "test:press", stack(gear, 1), RecipeIngredient.of(stack(iron, 1), 1));
        FakeMachine machine = new FakeMachine("m", "test:press").attach(recipe, 5);
        ProcessingEngine engine = new ProcessingEngine(store);

        assertTrue(engine.start(recipe, 3));
        for (int i = 0; i < 8; i++) {
            advance(engine, machine);
            machine.tick();
        }
        advance(engine, machine);
        assertFalse(engine.isFinished());
        assertTrue(store.count(key(gear)) >= 1L, "the first result is in the storage already");
    }

    /** From play: a furnace with many items to go was given up on while it was still cooking. */
    @Test
    void aMachineThatGoesOnIsSeenToMove() {
        Item iron = item("iron");
        Item gear = item("gear");
        TestStore store = new TestStore().put(iron, 1);
        TaughtRecipe recipe = recipe("gear", "test:press", stack(gear, 1), RecipeIngredient.of(stack(iron, 1), 1));
        FakeMachine machine = new FakeMachine("m", "test:press").attach(recipe, 50);
        ProcessingEngine engine = new ProcessingEngine(store);

        assertTrue(engine.start(recipe, 1));
        advance(engine, machine);
        long before = engine.machineMoves();
        for (int i = 0; i < 10; i++) {
            machine.tick();
            machine.progress = i;
            advance(engine, machine);
        }
        assertTrue(engine.machineMoves() > before);
    }

    @Test
    void slowMachineCountsOnlyAfterResultCameOutAndNothingStaysBehind() {
        Item iron = item("iron");
        Item gear = item("gear");
        TestStore store = new TestStore().put(iron, 2);
        TaughtRecipe recipe = recipe("gear", "test:press", stack(gear, 1), RecipeIngredient.of(stack(iron, 1), 1));
        FakeMachine machine = new FakeMachine("m", "test:press").attach(recipe, 5);
        ProcessingEngine engine = new ProcessingEngine(store);

        assertTrue(engine.start(recipe, 1));
        advance(engine, machine);
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status());
        assertEquals(1L, store.count(key(iron)));
        assertEquals(1, machine.countIngredient(key(iron)));
        assertEquals(0L, store.count(key(gear)));
        assertEquals(0L, engine.delivered());
        assertEquals(0L, engine.runsDone());

        for (int i = 0; i < 4; i++) {
            machine.tick();
            advance(engine, machine);
            assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status());
            assertEquals(0L, store.count(key(gear)));
            assertEquals(0L, engine.delivered());
            assertFalse(engine.isFinished());
        }
        machine.tick();
        assertTrue(machine.outputs.containsKey(key(gear)), "the machine put the result in its output slot");
        assertEquals(0, machine.countIngredient(key(iron)), "the machine consumed the iron");
        advance(engine, machine);
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertTrue(engine.isFinished());
        assertEquals(1L, store.count(key(gear)));
        assertEquals(1L, store.count(key(iron)));
        assertEquals(1L, engine.delivered());
        assertEquals(1L, engine.runsDone());
        assertTrue(machine.inputs.isEmpty(), "nothing may stay behind in the machine");
        assertTrue(machine.outputs.isEmpty(), "the output slot is empty after the step");
        assertNull(machine.owner(), "the machine is released on completion");

        advance(engine, machine);
        advance(engine, machine);
        assertEquals(1L, store.count(key(gear)), "extra ticks never craft twice");
        assertEquals(1L, store.count(key(iron)));
    }

    @Test
    void resultTakenWhileConsumedInputLingersCleansItBackAndDoesNotDoubleCount() {
        Item iron = item("iron");
        Item gear = item("gear");
        TestStore store = new TestStore().put(iron, 1);
        TaughtRecipe recipe = recipe("gear", "test:press", stack(gear, 1), RecipeIngredient.of(stack(iron, 1), 1));
        FakeMachine machine = new FakeMachine("m", "test:press").attach(recipe, 1);
        ProcessingEngine engine = new ProcessingEngine(store);
        assertTrue(engine.start(recipe, 1));
        advance(engine, machine);
        assertEquals(1, machine.countIngredient(key(iron)));
        // Report 182: the machine produced the result but left the consumed iron block behind.
        machine.putOutput(stack(gear, 1));
        advance(engine, machine);
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(1L, store.count(key(gear)));
        assertEquals(1L, store.count(key(iron)), "the leftover iron block comes back to storage");
        assertTrue(machine.inputs.isEmpty(), "nothing may stay behind in the machine");
        assertTrue(machine.outputs.isEmpty());
        assertEquals(1L, engine.runsDone());
    }

    @Test
    void toolIsNeverConsumedNeverSentTwiceAndInscriberPressIsNeverTheResult() {
        Item press = tool("inscriber_press");
        Item ironBlock = item("iron_block");
        ItemKey pressKey = key(press);
        ItemKey resultKey = pressKey;
        TaughtRecipe pressRecipe = recipe(
            "press",
            "ae2:inscriber",
            stack(press, 1),
            RecipeIngredient.of(stack(ironBlock, 1), 1),
            RecipeIngredient.tool(pressKey));
        TestStore store = new TestStore().put(press, 2)
            .put(ironBlock, 2);
        FakeMachine machine = new FakeMachine("inscriber", "ae2:inscriber").attach(pressRecipe, 2);
        ProcessingEngine engine = new ProcessingEngine(store);

        assertTrue(engine.start(pressRecipe, 1));
        advance(engine, machine);
        assertEquals(1, machine.countTool(pressKey), "exactly one press goes in");
        assertEquals(1L, store.count(pressKey), "the spare press stays in storage, never a second one");
        assertEquals(1, machine.countIngredient(key(ironBlock)));

        // The press sits in its tool slot. It is not the result, even before the inscription runs.
        advance(engine, machine);
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status());
        assertEquals(
            1L,
            store.count(resultKey),
            "the spare press is untouched, the tool slot is never pulled as output");
        assertEquals(1, machine.countTool(pressKey));

        machine.tick();
        machine.tick();
        assertEquals(1, machine.outputs.get(resultKey), "the result is in the output slot only");
        assertEquals(1, machine.countTool(pressKey), "the tool is still in the tool slot");
        advance(engine, machine);
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(2L, store.count(resultKey), "the spare press plus the crafted one came out of the output slot");
        assertEquals(1, machine.countTool(pressKey), "the press tool stays in the machine, not consumed");
        assertEquals(0, machine.countIngredient(key(ironBlock)), "the iron block was consumed, nothing stays behind");

        // A second order on the same machine must not send the press that is already inside.
        int toolInserts = 0;
        for (String event : machine.events) {
            if (event.startsWith("insertTool:")) {
                toolInserts++;
            }
        }
        assertEquals(1, toolInserts);
        assertTrue(engine.start(pressRecipe, 1));
        advance(engine, machine);
        assertEquals(1, toolInserts);
        assertEquals(1, machine.countTool(pressKey), "still one press, never two");
        machine.tick();
        machine.tick();
        advance(engine, machine);
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(3L, store.count(resultKey));
        assertEquals(1, machine.countTool(pressKey));
        assertEquals(0L, store.count(key(ironBlock)));
    }

    @Test
    void extraPressAlreadyInTheMachineIsReportedAndLeftAlone() {
        Item press = tool("press");
        Item iron = item("iron");
        Item plate = item("plate");
        ItemKey pressKey = key(press);
        TaughtRecipe recipe = recipe(
            "plate",
            "test:presser",
            stack(plate, 1),
            RecipeIngredient.of(stack(iron, 1), 1),
            RecipeIngredient.tool(pressKey));
        TestStore store = new TestStore().put(iron, 1);
        FakeMachine machine = new FakeMachine("m", "test:presser").attach(recipe, 1);
        machine.putTool(stack(press, 2));
        ProcessingEngine engine = new ProcessingEngine(store);
        assertTrue(engine.start(recipe, 1));
        advance(engine, machine);
        assertEquals(ProcessingEngine.Status.WAITING_FOREIGN, engine.status());
        assertTrue(
            engine.message()
                .contains("Foreign"),
            engine.message());
        assertEquals(2, machine.countTool(pressKey), "hand-put presses are never taken");
        assertEquals(0L, store.count(pressKey), "nothing of the foreign press goes to storage");
        assertEquals(1L, store.count(key(iron)), "no ingredient is taken while foreign items block");
        assertTrue(machine.inputs.isEmpty());
        assertEquals(0L, engine.delivered());

        // Removing the extra press lets the order use one borrowed press without taking it.
        assertEquals(1, machine.takeTool(pressKey, 1));
        advance(engine, machine);
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status());
        machine.tick();
        advance(engine, machine);
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(1, machine.countTool(pressKey), "the borrowed press stays in the machine");
        assertEquals(0L, store.count(pressKey), "the borrowed press is not taken as ours");
        assertEquals(1L, store.count(key(plate)));
    }

    @Test
    void reverseInsertAndTheRecipeReversedFlagReverseIngredientInsertionOrder() {
        Item a = item("reverse_a");
        Item b = item("reverse_b");
        Item out = item("reverse_out");
        TaughtRecipe recipe = new TaughtRecipe(
            "reverse",
            "test:press",
            key(out),
            1,
            Arrays.asList(new RecipeIngredient(key(a), 1, false), new RecipeIngredient(key(b), 1, false)));

        ProcessingSettings settings = new ProcessingSettings();
        settings.setReverseInsert(true);
        FakeMachine machine = new FakeMachine("reverse", "test:press").attach(recipe, 1);
        ProcessingEngine engine = new ProcessingEngine(
            new TestStore().put(a, 1)
                .put(b, 1));
        engine.applySettings(settings);
        assertTrue(engine.start(recipe, 1));
        advance(engine, machine);
        int insertA = indexOfPrefix(machine.events, "insertIngredient:" + key(a));
        int insertB = indexOfPrefix(machine.events, "insertIngredient:" + key(b));
        assertTrue(insertB >= 0 && insertA > insertB, "Reverse inserts B before A: " + machine.events);

        TaughtRecipe reversedRecipe = new TaughtRecipe(
            "reverse_flag",
            "test:press",
            key(out),
            1,
            Arrays.asList(new RecipeIngredient(key(a), 1, false), new RecipeIngredient(key(b), 1, false)),
            Collections.<RecipeFluid>emptyList(),
            Collections.<RecipeByproduct>emptyList(),
            true);
        FakeMachine flagMachine = new FakeMachine("reverse_flag", "test:press").attach(reversedRecipe, 1);
        ProcessingEngine flagEngine = new ProcessingEngine(
            new TestStore().put(a, 1)
                .put(b, 1));
        assertTrue(flagEngine.start(reversedRecipe, 1));
        advance(flagEngine, flagMachine);
        int flagA = indexOfPrefix(flagMachine.events, "insertIngredient:" + key(a));
        int flagB = indexOfPrefix(flagMachine.events, "insertIngredient:" + key(b));
        assertTrue(flagB >= 0 && flagA > flagB, "recipe reversed flag inserts B before A: " + flagMachine.events);

        FakeMachine normalMachine = new FakeMachine("normal", "test:press").attach(recipe, 1);
        ProcessingEngine normalEngine = new ProcessingEngine(
            new TestStore().put(a, 1)
                .put(b, 1));
        assertTrue(normalEngine.start(recipe, 1));
        advance(normalEngine, normalMachine);
        int normalA = indexOfPrefix(normalMachine.events, "insertIngredient:" + key(a));
        int normalB = indexOfPrefix(normalMachine.events, "insertIngredient:" + key(b));
        assertTrue(normalA >= 0 && normalB > normalA, "default order inserts A before B: " + normalMachine.events);
    }

    @Test
    void resetReturnsLingeringToolsSoASeparateOrderEngineDoesNotSeeThemAsForeign() {
        Item toolA = tool("separate_tool_a");
        Item iron = item("separate_iron");
        Item outA = item("separate_out_a");
        Item outB = item("separate_out_b");
        ItemKey keyA = key(toolA);
        TaughtRecipe needingTool = recipe(
            "a",
            "test:machine",
            stack(outA, 1),
            RecipeIngredient.of(stack(iron, 1), 1),
            RecipeIngredient.tool(keyA));
        TaughtRecipe noTool = recipe("b", "test:machine", stack(outB, 1), RecipeIngredient.of(stack(iron, 1), 1));
        TestStore store = new TestStore().put(toolA, 1)
            .put(iron, 2);
        FakeMachine machine = new FakeMachine("only", "test:machine");

        ProcessingEngine first = new ProcessingEngine(store);
        machine.attach(needingTool, 1);
        assertTrue(first.start(needingTool, 1));
        runToEnd(first, machine);
        assertEquals(ProcessingEngine.Status.DONE, first.status());
        assertEquals(1, machine.countTool(keyA), "the tool stays in the machine during the task");
        assertEquals(0L, store.count(keyA));

        // A new order job gets a new engine and calls reset after success; the old tool must be
        // returned to storage instead of staying in the machine as a foreign tool.
        first.reset();
        assertEquals(0, machine.countTool(keyA), "reset takes the lingering tool back out");
        assertEquals(1L, store.count(keyA), "and puts it back into storage");

        ProcessingEngine second = new ProcessingEngine(store);
        machine.attach(noTool, 1);
        assertTrue(second.start(noTool, 1));
        runToEnd(second, machine);
        assertEquals(ProcessingEngine.Status.DONE, second.status(), "the next order is not blocked by a foreign tool");
        assertEquals(1L, store.count(key(outB)));

        // A full storage leaves the tool in the machine and keeps ownership for a later reset.
        ToggleStore toggle = new ToggleStore();
        toggle.put(toolA, 1);
        toggle.put(iron, 1);
        FakeMachine fullMachine = new FakeMachine("full", "test:machine");
        fullMachine.attach(needingTool, 1);
        ProcessingEngine fullEngine = new ProcessingEngine(toggle);
        assertTrue(fullEngine.start(needingTool, 1));
        runToEnd(fullEngine, fullMachine);
        assertEquals(ProcessingEngine.Status.DONE, fullEngine.status());
        assertEquals(1, fullMachine.countTool(keyA));
        toggle.refuseInserts = true;
        fullEngine.reset();
        assertEquals(1, fullMachine.countTool(keyA), "a refusing network leaves the tool in the machine");
    }

    private static final class ToggleStore implements io.github.miguelsilvaporto.sccport.storage.ItemStore {

        private final Map<ItemKey, Long> items = new LinkedHashMap<ItemKey, Long>();
        boolean refuseInserts;

        void put(Item item, int amount) {
            ItemKey key = key(item);
            Long current = items.get(key);
            items.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + amount));
        }

        @Override
        public Map<ItemKey, Long> list() {
            return new LinkedHashMap<ItemKey, Long>(items);
        }

        @Override
        public long count(ItemKey key) {
            Long value = items.get(key);
            return value == null ? 0L : value.longValue();
        }

        @Override
        public ItemStack insert(ItemStack input, boolean simulate) {
            if (input == null || input.stackSize <= 0 || input.getItem() == null) {
                return input;
            }
            if (refuseInserts) {
                return input.copy();
            }
            if (!simulate) {
                ItemKey key = ItemKey.of(input);
                Long current = items.get(key);
                items.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + input.stackSize));
            }
            return null;
        }

        @Override
        public ItemStack extract(ItemKey key, int amount, boolean simulate) {
            if (key == null || amount <= 0) {
                return null;
            }
            long have = count(key);
            int taken = (int) Math.min(have, (long) amount);
            if (taken <= 0) {
                return null;
            }
            if (!simulate) {
                long left = have - taken;
                if (left > 0L) {
                    items.put(key, Long.valueOf(left));
                } else {
                    items.remove(key);
                }
            }
            return key.toStack(taken);
        }
    }

    @Test
    void nextRecipeTakesTheOldToolBackFirstOnASingleMachine() {
        Item toolA = tool("tool_a");
        Item toolB = tool("tool_b");
        Item iron = item("iron");
        Item outA = item("out_a");
        Item outB = item("out_b");
        Item outC = item("out_c");
        ItemKey keyA = key(toolA);
        ItemKey keyB = key(toolB);
        TaughtRecipe recipeA = recipe(
            "a",
            "test:machine",
            stack(outA, 1),
            RecipeIngredient.of(stack(iron, 1), 1),
            RecipeIngredient.tool(keyA));
        TaughtRecipe recipeB = recipe(
            "b",
            "test:machine",
            stack(outB, 1),
            RecipeIngredient.of(stack(iron, 1), 1),
            RecipeIngredient.tool(keyB));
        TaughtRecipe recipeC = recipe("c", "test:machine", stack(outC, 1), RecipeIngredient.of(stack(iron, 1), 1));
        TestStore store = new TestStore().put(toolA, 1)
            .put(toolB, 1)
            .put(iron, 3);
        FakeMachine machine = new FakeMachine("only", "test:machine");
        ProcessingEngine engine = new ProcessingEngine(store);

        machine.attach(recipeA, 1);
        assertTrue(engine.start(recipeA, 1));
        runToEnd(engine, machine);
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(1, machine.countTool(keyA));
        assertEquals(0L, store.count(keyA), "toolA is in the machine, not in storage");

        machine.events.clear();
        machine.attach(recipeB, 1);
        assertTrue(engine.start(recipeB, 1));
        advance(engine, machine);
        assertEquals(1, machine.countTool(keyB));
        assertEquals(0, machine.countTool(keyA));
        assertEquals(1L, store.count(keyA), "old tool came back to storage");
        int takeA = indexOfPrefix(machine.events, "takeTool:" + keyA);
        int insertB = indexOfPrefix(machine.events, "insertTool:" + keyB);
        assertTrue(takeA >= 0, "old tool was taken out");
        assertTrue(insertB > takeA, "old tool was taken back before the new one went in: " + machine.events);
        machine.tick();
        advance(engine, machine);
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(1, machine.countTool(keyB), "toolB is still in the machine");
        assertEquals(0L, store.count(keyB));

        machine.events.clear();
        machine.attach(recipeC, 1);
        assertTrue(engine.start(recipeC, 1));
        advance(engine, machine);
        assertTrue(
            machine.heldTools()
                .isEmpty(),
            "a recipe with no tool takes the old tool back first");
        assertEquals(1L, store.count(keyB));
        int takeB = indexOfPrefix(machine.events, "takeTool:" + keyB);
        int insertIron = indexOfPrefix(machine.events, "insertIngredient:");
        assertTrue(takeB >= 0 && insertIron > takeB, "old tool taken back before inserting: " + machine.events);
        machine.tick();
        advance(engine, machine);
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(1L, store.count(key(outC)));
    }

    private static int indexOfPrefix(List<String> events, String prefix) {
        for (int i = 0; i < events.size(); i++) {
            if (events.get(i)
                .startsWith(prefix)) {
                return i;
            }
        }
        return -1;
    }

    @Test
    void busyMachineReceivesNothingUntilItsPressIsDone() {
        Item iron = item("iron");
        Item gear = item("gear");
        TaughtRecipe recipe = recipe("gear", "ae2:inscriber", stack(gear, 1), RecipeIngredient.of(stack(iron, 1), 1));
        TestStore store = new TestStore().put(iron, 1);
        FakeMachine machine = new FakeMachine("inscriber", "ae2:inscriber").attach(recipe, 1);
        machine.busy = true;
        ProcessingEngine engine = new ProcessingEngine(store);

        assertTrue(engine.start(recipe, 1));
        advance(engine, machine);
        assertEquals(ProcessingEngine.Status.WAITING_BUSY, engine.status());
        assertEquals(1L, store.count(key(iron)), "nothing was taken from storage while pressing");
        assertTrue(machine.inputs.isEmpty(), "nothing was inserted while pressing");
        for (String event : machine.events) {
            assertFalse(event.startsWith("insert"), "no insert call while busy: " + event);
        }

        machine.busy = false;
        advance(engine, machine);
        assertEquals(1, machine.countIngredient(key(iron)));
        machine.tick();
        advance(engine, machine);
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(1L, store.count(key(gear)));
    }

    @Test
    void toolAlreadyInTheMachineCountsAsAvailableAndNeedsNoToolInStorage() {
        Item press = tool("press");
        Item iron = item("iron");
        Item plate = item("plate");
        ItemKey pressKey = key(press);
        TaughtRecipe recipe = recipe(
            "plate",
            "test:presser",
            stack(plate, 1),
            RecipeIngredient.of(stack(iron, 1), 1),
            RecipeIngredient.tool(pressKey));
        TestStore store = new TestStore().put(iron, 1);
        FakeMachine machine = new FakeMachine("m", "test:presser").attach(recipe, 1);
        machine.putTool(stack(press, 1));
        ProcessingEngine engine = new ProcessingEngine(store);

        assertTrue(engine.start(recipe, 1));
        advance(engine, machine);
        assertTrue(
            engine.status() != ProcessingEngine.Status.FAILED_NO_TOOL,
            "a tool held by the machine is available without one in storage: " + engine.message());
        assertEquals(1, machine.countTool(pressKey));
        machine.tick();
        advance(engine, machine);
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(1L, store.count(key(plate)));
        assertEquals(1, machine.countTool(pressKey));
    }

    @Test
    void missingToolFailsNamingTheToolAndReturnsWhatWasTaken() {
        Item press = tool("press");
        Item iron = item("iron");
        Item plate = item("plate");
        TaughtRecipe recipe = recipe(
            "plate",
            "test:presser",
            stack(plate, 1),
            RecipeIngredient.of(stack(iron, 1), 1),
            RecipeIngredient.tool(key(press)));
        TestStore store = new TestStore().put(iron, 1);
        FakeMachine machine = new FakeMachine("m", "test:presser").attach(recipe, 1);
        ProcessingEngine engine = new ProcessingEngine(store);
        assertTrue(engine.start(recipe, 1));
        advance(engine, machine);
        assertTrue(engine.isFinished());
        assertEquals(ProcessingEngine.Status.FAILED_NO_TOOL, engine.status());
        assertTrue(
            engine.message()
                .contains("scc_test_press"),
            "the message names the missing tool: " + engine.message());
        assertEquals(key(press), engine.problemItem());
        assertEquals(1L, store.count(key(iron)), "ingredients are untouched");
        assertTrue(machine.inputs.isEmpty());
        assertTrue(
            machine.heldTools()
                .isEmpty());
    }

    @Test
    void severalMachinesSkipsBusyOrRefusingOnesAndRollsBackRefusals() {
        Item iron = item("iron");
        Item gear = item("gear");
        TaughtRecipe recipe = recipe("gear", "test:press", stack(gear, 1), RecipeIngredient.of(stack(iron, 1), 1));
        TestStore store = new TestStore().put(iron, 2);

        FakeMachine busy = new FakeMachine("busy", "test:press").attach(recipe, 1);
        busy.busy = true;
        FakeMachine healthy = new FakeMachine("healthy", "test:press").attach(recipe, 1);
        ProcessingEngine engine = new ProcessingEngine(store);
        assertTrue(engine.start(recipe, 1));
        advance(engine, busy, healthy);
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status());
        assertTrue(busy.inputs.isEmpty());
        assertEquals(1, healthy.countIngredient(key(iron)));
        healthy.tick();
        advance(engine, busy, healthy);
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(1L, store.count(key(gear)));
        assertEquals(1L, store.count(key(iron)));

        // Both machines now refuse the ingredient: storage must be exactly unchanged.
        FakeMachine refuseA = new FakeMachine("a", "test:press").attach(recipe, 1);
        FakeMachine refuseB = new FakeMachine("b", "test:press").attach(recipe, 1);
        refuseA.refuseAll = true;
        refuseB.refuseAll = true;
        TestStore store2 = new TestStore().put(iron, 1);
        ProcessingEngine engine2 = new ProcessingEngine(store2);
        assertTrue(engine2.start(recipe, 1));
        advance(engine2, refuseA, refuseB);
        assertEquals(ProcessingEngine.Status.MACHINE_FULL, engine2.status());
        assertEquals(1L, store2.count(key(iron)), "refused inserts leave stock unchanged");
        assertTrue(refuseA.inputs.isEmpty());
        assertTrue(refuseB.inputs.isEmpty());
        assertTrue(engine2.pendingReturns() == false);

        // Limited machine accepts only half a run: rollback and use the other machine.
        FakeMachine small = new FakeMachine("small", "test:press").attach(recipe, 1);
        small.inputCapacity = 0;
        FakeMachine big = new FakeMachine("big", "test:press").attach(recipe, 1);
        TestStore store3 = new TestStore().put(iron, 1);
        ProcessingEngine engine3 = new ProcessingEngine(store3);
        assertTrue(engine3.start(recipe, 1));
        advance(engine3, small, big);
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine3.status());
        assertEquals(1, big.countIngredient(key(iron)));
        assertTrue(small.inputs.isEmpty());
        assertEquals(0L, store3.count(key(iron)));
    }

    @Test
    void noMatchingMachineWaitsWithoutTouchingStorage() {
        Item iron = item("iron");
        Item gear = item("gear");
        TaughtRecipe recipe = recipe("gear", "test:press", stack(gear, 1), RecipeIngredient.of(stack(iron, 1), 1));
        TestStore store = new TestStore().put(iron, 1);
        FakeMachine other = new FakeMachine("other", "test:other").attach(recipe, 1);
        ProcessingEngine engine = new ProcessingEngine(store);
        assertTrue(engine.start(recipe, 1));
        advance(engine, other);
        assertEquals(ProcessingEngine.Status.WAITING_MACHINE, engine.status());
        assertEquals(1L, store.count(key(iron)));
        assertTrue(other.inputs.isEmpty());
    }

    @Test
    void cancelBeforeStartingReturnsEverythingAndReleasesTheMachine() {
        Item press = tool("press");
        Item iron = item("iron");
        Item plate = item("plate");
        TaughtRecipe recipe = recipe(
            "plate",
            "test:presser",
            stack(plate, 1),
            RecipeIngredient.of(stack(iron, 1), 1),
            RecipeIngredient.tool(key(press)));
        TestStore store = new TestStore().put(iron, 1)
            .put(press, 1);
        FakeMachine machine = new FakeMachine("m", "test:presser").attach(recipe, 2);
        ProcessingEngine engine = new ProcessingEngine(store);
        assertTrue(engine.start(recipe, 1));
        advance(engine, machine);
        assertEquals(1, machine.countIngredient(key(iron)));
        assertEquals(1, machine.countTool(key(press)));
        assertNotNull(machine.owner());

        assertTrue(engine.cancel());
        advance(engine, machine);
        assertTrue(engine.isFinished());
        assertEquals(ProcessingEngine.Status.CANCELLED, engine.status());
        assertEquals(1L, store.count(key(iron)), "the iron came back");
        assertEquals(1L, store.count(key(press)), "the press came back");
        assertTrue(machine.tools.isEmpty(), "no tool stays behind");
        assertTrue(machine.inputs.isEmpty(), "no input stays behind");
        assertNull(machine.owner());
        assertEquals(0L, store.count(key(plate)));
    }

    @Test
    void cancelDuringProcessingWaitsForTheMachineThenReturnsInputsOutputsAndTools() {
        Item press = tool("press");
        Item iron = item("iron");
        Item plate = item("plate");
        TaughtRecipe recipe = recipe(
            "plate",
            "test:presser",
            stack(plate, 1),
            RecipeIngredient.of(stack(iron, 1), 1),
            RecipeIngredient.tool(key(press)));
        TestStore store = new TestStore().put(iron, 1)
            .put(press, 1);
        FakeMachine machine = new FakeMachine("m", "test:presser").attach(recipe, 3);
        machine.autoStart = true;
        ProcessingEngine engine = new ProcessingEngine(store);
        assertTrue(engine.start(recipe, 1));
        advance(engine, machine);
        machine.tick();
        assertTrue(machine.running());
        assertTrue(engine.cancel());
        advance(engine, machine);
        assertEquals(ProcessingEngine.Status.CANCELLING, engine.status(), "waits while the machine is working");
        assertEquals(0L, store.count(key(plate)));
        machine.tick();
        machine.tick();
        assertEquals(1, machine.outputs.get(key(plate)), "the run finished");
        advance(engine, machine);
        assertTrue(engine.isFinished());
        assertEquals(ProcessingEngine.Status.CANCELLED, engine.status());
        assertEquals(1L, store.count(key(plate)), "the finished output came back to storage");
        assertEquals(1L, store.count(key(press)), "the press came back");
        assertEquals(0L, store.count(key(iron)), "the consumed iron is part of the finished run");
        assertTrue(machine.inputs.isEmpty());
        assertTrue(machine.tools.isEmpty());
        assertTrue(machine.outputs.isEmpty());
        assertNull(machine.owner());
    }

    @Test
    void machineDisappearingMidRunReturnsAccessibleItemsAndFails() {
        Item press = tool("press");
        Item iron = item("iron");
        Item plate = item("plate");
        TaughtRecipe recipe = recipe(
            "plate",
            "test:presser",
            stack(plate, 1),
            RecipeIngredient.of(stack(iron, 1), 1),
            RecipeIngredient.tool(key(press)));
        TestStore store = new TestStore().put(iron, 1)
            .put(press, 1);
        FakeMachine machine = new FakeMachine("m", "test:presser").attach(recipe, 2);
        ProcessingEngine engine = new ProcessingEngine(store);
        assertTrue(engine.start(recipe, 1));
        advance(engine, machine);
        assertEquals(1, machine.countIngredient(key(iron)));
        machine.available = false;
        advance(engine, machine);
        assertTrue(engine.isFinished());
        assertEquals(ProcessingEngine.Status.FAILED_MACHINE_GONE, engine.status());
        assertEquals(1L, store.count(key(iron)), "input recovered from the disappearing machine");
        assertEquals(1L, store.count(key(press)), "tool recovered");
        assertTrue(machine.inputs.isEmpty());
        assertTrue(machine.tools.isEmpty());
        assertNull(machine.owner());
    }

    @Test
    void machineDisappearingWithFinishedOutputStillStoresItWithoutCountingAsDone() {
        Item iron = item("iron");
        Item gear = item("gear");
        TaughtRecipe recipe = recipe("gear", "test:press", stack(gear, 1), RecipeIngredient.of(stack(iron, 1), 1));
        TestStore store = new TestStore().put(iron, 1);
        FakeMachine machine = new FakeMachine("m", "test:press").attach(recipe, 1);
        ProcessingEngine engine = new ProcessingEngine(store);
        assertTrue(engine.start(recipe, 1));
        advance(engine, machine);
        machine.tick();
        assertEquals(1, machine.outputs.get(key(gear)));
        machine.available = false;
        advance(engine, machine);
        assertEquals(ProcessingEngine.Status.FAILED_MACHINE_GONE, engine.status());
        assertEquals(1L, store.count(key(gear)), "nothing produced is lost");
        assertTrue(machine.outputs.isEmpty());
        assertEquals(0L, engine.delivered(), "the step is not marked done");
    }

    @Test
    void foreignItemInOutputIsNeverTakenOrCreditedAndIsReported() {
        Item iron = item("iron");
        Item gear = item("gear");
        Item dirt = item("dirt");
        TaughtRecipe recipe = recipe("gear", "test:press", stack(gear, 1), RecipeIngredient.of(stack(iron, 1), 1));
        TestStore store = new TestStore().put(iron, 1);
        FakeMachine machine = new FakeMachine("m", "test:press").attach(recipe, 1);
        machine.extraOutputKey = key(dirt);
        machine.extraOutputCount = 1;
        machine.putOutput(stack(dirt, 1));
        ProcessingEngine engine = new ProcessingEngine(store);
        assertTrue(engine.start(recipe, 1));
        advance(engine, machine);
        assertEquals(ProcessingEngine.Status.WAITING_FOREIGN, engine.status());
        assertTrue(
            engine.message()
                .contains("dirt")
                || engine.message()
                    .contains("scc_test_dirt"),
            engine.message());
        assertEquals(0L, engine.delivered());
        assertEquals(0L, store.count(key(gear)));
        assertEquals(0L, store.count(key(dirt)), "a hand-put item is never stored as ours");
        assertEquals(1, machine.outputs.get(key(dirt)), "the foreign output stays untouched");
        assertEquals(1L, store.count(key(iron)), "nothing is inserted while foreign items block");

        // Taking the foreign item out by hand lets the real run happen.
        assertEquals(1, machine.takeOutput(key(dirt), 1));
        advance(engine, machine);
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status());
        machine.tick();
        advance(engine, machine);
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(1L, store.count(key(gear)));
        assertEquals(1L, engine.delivered());
        assertEquals(0L, store.count(key(dirt)));
    }

    @Test
    void refusingStorageFullLeavesItemsPendingWithoutLoss() {
        Item iron = item("iron");
        Item gear = item("gear");
        TaughtRecipe recipe = recipe("gear", "test:press", stack(gear, 1), RecipeIngredient.of(stack(iron, 1), 1));
        final TestStore store = new TestStore().put(iron, 1);
        final boolean[] refuse = { true };
        io.github.miguelsilvaporto.sccport.storage.ItemStore flaky = new io.github.miguelsilvaporto.sccport.storage.ItemStore() {

            @Override
            public java.util.Map<ItemKey, Long> list() {
                return store.list();
            }

            @Override
            public long count(ItemKey key) {
                return store.count(key);
            }

            @Override
            public ItemStack insert(ItemStack input, boolean simulate) {
                if (refuse[0]) {
                    return input == null ? null : input.copy();
                }
                return store.insert(input, simulate);
            }

            @Override
            public ItemStack extract(ItemKey key, int amount, boolean simulate) {
                return store.extract(key, amount, simulate);
            }
        };
        FakeMachine machine = new FakeMachine("m", "test:press").attach(recipe, 1);
        ProcessingEngine engine = new ProcessingEngine(flaky);
        assertTrue(engine.start(recipe, 1));
        advance(engine, machine);
        machine.tick();
        advance(engine, machine);
        assertEquals(ProcessingEngine.Status.STORAGE_FULL, engine.status());
        assertEquals(0L, engine.delivered(), "not delivered until storage accepted the result");
        assertEquals(1, engine.pendingReturnCount());
        refuse[0] = false;
        advance(engine, machine);
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(1L, store.count(key(gear)));
    }

    @Test
    void cancellingWithFullStorageKeepsItemsPendingUntilTheyFit() {
        Item iron = item("iron");
        Item gear = item("gear");
        TaughtRecipe recipe = recipe("gear", "test:press", stack(gear, 1), RecipeIngredient.of(stack(iron, 1), 1));
        final TestStore store = new TestStore().put(iron, 1);
        final boolean[] refuse = { false };
        io.github.miguelsilvaporto.sccport.storage.ItemStore flaky = new io.github.miguelsilvaporto.sccport.storage.ItemStore() {

            @Override
            public java.util.Map<ItemKey, Long> list() {
                return store.list();
            }

            @Override
            public long count(ItemKey key) {
                return store.count(key);
            }

            @Override
            public ItemStack insert(ItemStack input, boolean simulate) {
                if (refuse[0]) {
                    return input == null ? null : input.copy();
                }
                return store.insert(input, simulate);
            }

            @Override
            public ItemStack extract(ItemKey key, int amount, boolean simulate) {
                return store.extract(key, amount, simulate);
            }
        };
        FakeMachine machine = new FakeMachine("m", "test:press").attach(recipe, 1);
        ProcessingEngine engine = new ProcessingEngine(flaky);
        assertTrue(engine.start(recipe, 1));
        advance(engine, machine);
        refuse[0] = true;
        machine.tick();
        advance(engine, machine);
        // machine finished; engine still holds output pending because storage is full
        assertTrue(engine.pendingReturns());
        assertTrue(engine.cancel());
        advance(engine, machine);
        refuse[0] = false;
        advance(engine, machine);
        assertTrue(engine.isFinished());
        assertEquals(ProcessingEngine.Status.CANCELLED, engine.status());
        assertEquals(1L, store.count(key(gear)), "output came back once storage had room");
        assertEquals(0L, store.count(key(iron)));
        assertTrue(machine.inputs.isEmpty() && machine.outputs.isEmpty());
    }

    private static FakeMachine reloaded(FakeMachine old) {
        FakeMachine fresh = new FakeMachine(old.id, old.type).attach(old.activeRecipe, old.cookTicks);
        fresh.tools.putAll(old.tools);
        fresh.inputs.putAll(old.inputs);
        fresh.outputs.putAll(old.outputs);
        return fresh;
    }

    @Test
    void aToolIsNeverTakenOutOfAMachineThatIsNoLongerInTheWorld() {
        Item press = tool("stale_press");
        Item iron = item("stale_iron");
        Item plate = item("stale_plate");
        TaughtRecipe recipe = recipe(
            "stale",
            "test:machine",
            stack(plate, 1),
            RecipeIngredient.of(stack(iron, 1), 1),
            RecipeIngredient.tool(key(press)));

        // Broken: the block has dropped the press already, the object still shows it.
        TestStore store = new TestStore().put(press, 1)
            .put(iron, 1);
        FakeMachine broken = new FakeMachine("m", "test:machine").attach(recipe, 1);
        ProcessingEngine engine = new ProcessingEngine(store);
        assertTrue(engine.start(recipe, 1));
        runToEnd(engine, broken);
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        broken.available = false;
        engine.reset();
        assertEquals(0L, store.count(key(press)), "the press lies on the ground, not in the network as well");

        // Reloaded: another object stands at the same place and holds the press now.
        store = new TestStore().put(press, 1)
            .put(iron, 1);
        FakeMachine before = new FakeMachine("m", "test:machine").attach(recipe, 1);
        engine = new ProcessingEngine(store);
        assertTrue(engine.start(recipe, 1));
        runToEnd(engine, before);
        FakeMachine after = reloaded(before);
        engine.tick(Collections.singletonList(after));
        engine.reset();
        assertEquals(1L, store.count(key(press)));
        assertEquals(0, after.countTool(key(press)), "taken out of the machine that exists");
    }

    @Test
    void aRunningOrderGoesOnInTheReloadedMachineAndNotInTheOldObject() {
        Item press = tool("reload_press");
        Item iron = item("reload_iron");
        Item plate = item("reload_plate");
        TaughtRecipe recipe = recipe(
            "reload",
            "test:machine",
            stack(plate, 1),
            RecipeIngredient.of(stack(iron, 1), 1),
            RecipeIngredient.tool(key(press)));
        TestStore store = new TestStore().put(press, 1)
            .put(iron, 3);
        FakeMachine before = new FakeMachine("m", "test:machine").attach(recipe, 2);
        ProcessingEngine engine = new ProcessingEngine(store);
        assertTrue(engine.start(recipe, 3));
        engine.tick(Collections.singletonList(before));
        assertEquals(1, before.countIngredient(key(iron)));
        FakeMachine after = reloaded(before);
        for (int i = 0; i < 60 && engine.isActive(); i++) {
            after.tick();
            engine.tick(Collections.singletonList(after));
        }
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        engine.reset();
        assertEquals(3L, store.count(key(plate)));
        assertEquals(1L, store.count(key(press)));
        assertEquals(4L, store.total());
        assertTrue(after.tools.isEmpty() && after.inputs.isEmpty() && after.outputs.isEmpty());
    }

    /** A network may say there is room and then have none, for example when its last chest was just broken. */
    @Test
    void whatPullTookButCouldNotStoreIsKeptThroughResetSaveAndTheNextTask() {
        Item out = item("kept_out");
        Item iron = item("kept_iron");
        Item plate = item("kept_plate");
        final boolean[] broken = { true };
        TestStore store = new TestStore() {

            @Override
            public ItemStack insert(ItemStack input, boolean simulate) {
                return broken[0] && !simulate ? input : super.insert(input, simulate);
            }
        };
        store.put(iron, 1);
        FakeMachine machine = new FakeMachine("m", "test:machine");
        machine.putOutput(stack(out, 5));
        ProcessingEngine engine = new ProcessingEngine(store);
        engine.tick(Collections.singletonList(machine));
        assertEquals(
            Long.valueOf(5L),
            engine.pendingItems()
                .get(key(out)));
        engine.reset();
        ProcessingEngine loaded = new ProcessingEngine(store);
        loaded.readFromNBT(engine.writeToNBT());
        TaughtRecipe recipe = recipe("kept", "test:machine", stack(plate, 1), RecipeIngredient.of(stack(iron, 1), 1));
        machine.attach(recipe, 1);
        assertTrue(loaded.start(recipe, 1));
        broken[0] = false;
        runToEnd(loaded, machine);
        assertEquals(5L, store.count(key(out)));
        assertEquals(1L, store.count(key(plate)));
        assertEquals(6L, store.total());
    }
}
