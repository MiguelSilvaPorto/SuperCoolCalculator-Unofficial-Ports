package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.tool;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.TestFluidStore;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.TestStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;

/** One recipe at a time, never mixed: batch, lock modes, foreign items, stalls, reloads. */
class OneAtATimeTest {

    private static Fluid newFluid(String name) {
        Fluid fluid = new Fluid(name);
        FluidNames.nameOf(fluid);
        return fluid;
    }

    private static TaughtRecipe recipe(String id, Item out, Item in) {
        return new TaughtRecipe(
            id,
            "test:faithful",
            key(out),
            1,
            Collections.singletonList(RecipeIngredient.of(stack(in, 1), 1)));
    }

    private static TaughtRecipe recipeWithFluid(String id, Item out, Item in, Fluid water, Fluid steam, int amount) {
        return new TaughtRecipe(
            id,
            "test:faithful",
            key(out),
            1,
            Collections.singletonList(RecipeIngredient.of(stack(in, 1), 1)),
            Collections.singletonList(new RecipeFluid(FluidKey.of(water, null), amount)),
            null,
            Collections.singletonList(new RecipeFluid(FluidKey.of(steam, null), amount)),
            false);
    }

    private static TaughtRecipe recipeWithToolAndSpecial(String id, Item out, Item in, Item toolItem, Item special) {
        return new TaughtRecipe(
            id,
            "test:faithful",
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

    /** Faithful machine: consumes inputs when a run starts, keeps progress, outputs at the end. */
    static final class FaithfulMachine implements MachineTarget {

        final String id;
        final String type;
        boolean available = true;
        String refusal;
        String stopReason = "";
        boolean autoStart = true;
        boolean busyWhileRunning;
        int cookTicks = 3;
        int inputCapacity = 256;
        int fluidCapacity = 100000;
        int outputCapacity = 1000;
        int outputFluidCapacity = 100000;
        int toolCapacity = 4;
        final Map<ItemKey, Integer> inputs = new LinkedHashMap<ItemKey, Integer>();
        final Map<ItemKey, Integer> tools = new LinkedHashMap<ItemKey, Integer>();
        final Map<ItemKey, Integer> outputs = new LinkedHashMap<ItemKey, Integer>();
        final Map<FluidKey, Integer> fluids = new LinkedHashMap<FluidKey, Integer>();
        final Map<FluidKey, Integer> outputFluids = new LinkedHashMap<FluidKey, Integer>();
        final Map<ItemKey, Integer> progressItems = new LinkedHashMap<ItemKey, Integer>();
        final Map<FluidKey, Integer> progressFluids = new LinkedHashMap<FluidKey, Integer>();
        ItemKey special;
        TaughtRecipe activeRecipe;
        TaughtRecipe runningRecipe;
        final List<TaughtRecipe> recipes = new ArrayList<TaughtRecipe>();
        int progress;
        int maxProgress;
        boolean running;
        boolean outputBlocked;
        Object claimedBy;

        int maxRunsInside;
        int insertWhileRunning;
        int insertWhileOutputPresent;
        int insertWhenDirty;
        int runsStarted;
        int runsFinished;

        FaithfulMachine(String id, String type) {
            this.id = id;
            this.type = type;
        }

        FaithfulMachine attach(TaughtRecipe recipe) {
            if (recipe != null && !recipes.contains(recipe)) {
                recipes.add(recipe);
            }
            this.activeRecipe = recipe;
            this.maxProgress = Math.max(1, cookTicks);
            return this;
        }

        void putInput(ItemStack stack) {
            add(inputs, ItemKey.of(stack), stack.stackSize);
            observe();
        }

        void putTool(ItemStack stack) {
            add(tools, ItemKey.of(stack), stack.stackSize);
            observe();
        }

        void putOutput(ItemStack stack) {
            add(outputs, ItemKey.of(stack), stack.stackSize);
            observe();
        }

        void putFluid(FluidKey key, int amount) {
            addFluid(fluids, key, amount);
            observe();
        }

        void putSpecial(ItemKey item) {
            special = item;
            observe();
        }

        private static void add(Map<ItemKey, Integer> map, ItemKey key, int amount) {
            if (key == null || amount <= 0) {
                return;
            }
            Integer current = map.get(key);
            map.put(key, Integer.valueOf((current == null ? 0 : current.intValue()) + amount));
        }

        private static void addFluid(Map<FluidKey, Integer> map, FluidKey key, int amount) {
            if (key == null || amount <= 0) {
                return;
            }
            Integer current = map.get(key);
            map.put(key, Integer.valueOf((current == null ? 0 : current.intValue()) + amount));
        }

        private static int remove(Map<ItemKey, Integer> map, ItemKey key, int amount) {
            Integer current = map.get(key);
            int have = current == null ? 0 : current.intValue();
            int taken = Math.min(have, amount);
            if (have - taken > 0) {
                map.put(key, Integer.valueOf(have - taken));
            } else {
                map.remove(key);
            }
            return taken;
        }

        private static int removeFluid(Map<FluidKey, Integer> map, FluidKey key, int amount) {
            Integer current = map.get(key);
            int have = current == null ? 0 : current.intValue();
            int taken = Math.min(have, amount);
            if (have - taken > 0) {
                map.put(key, Integer.valueOf(have - taken));
            } else {
                map.remove(key);
            }
            return taken;
        }

        int total(Map<?, Integer> map) {
            int total = 0;
            for (Integer value : map.values()) {
                total += value == null ? 0 : value.intValue();
            }
            return total;
        }

        boolean hasRunInputs(TaughtRecipe recipe) {
            if (recipe == null) {
                return false;
            }
            for (Map.Entry<ItemKey, Long> entry : recipe.consumedPerRun()
                .entrySet()) {
                Integer have = inputs.get(entry.getKey());
                if (have == null || have.intValue() < entry.getValue()
                    .longValue()) {
                    return false;
                }
            }
            for (RecipeFluid fluid : recipe.fluidIngredients()) {
                Integer have = fluids.get(fluid.fluid());
                if (have == null || have.intValue() < fluid.amount()) {
                    return false;
                }
            }
            for (ItemKey key : recipe.toolKeys()) {
                if (countTool(key) < 1) {
                    return false;
                }
            }
            if (recipe.specialItem() != null && !recipe.specialItem()
                .equals(special)) {
                return false;
            }
            return true;
        }

        private void startRun(TaughtRecipe recipe) {
            runningRecipe = recipe;
            activeRecipe = recipe;
            for (Map.Entry<ItemKey, Long> entry : recipe.consumedPerRun()
                .entrySet()) {
                int taken = remove(
                    inputs,
                    entry.getKey(),
                    entry.getValue()
                        .intValue());
                add(progressItems, entry.getKey(), taken);
            }
            for (RecipeFluid fluid : recipe.fluidIngredients()) {
                int taken = removeFluid(fluids, fluid.fluid(), fluid.amount());
                addFluid(progressFluids, fluid.fluid(), taken);
            }
            running = true;
            progress = 0;
            maxProgress = Math.max(1, cookTicks);
            runsStarted++;
            observe();
        }

        private boolean hasOutputRoom() {
            TaughtRecipe recipe = runningRecipe == null ? activeRecipe : runningRecipe;
            int addItems = recipe.outputCount();
            for (RecipeByproduct byproduct : recipe.byproducts()) {
                addItems += byproduct.count();
            }
            if (total(outputs) + addItems > outputCapacity) {
                return false;
            }
            for (RecipeFluid fluid : recipe.fluidOutputs()) {
                Integer have = outputFluids.get(fluid.fluid());
                int current = have == null ? 0 : have.intValue();
                if (current + fluid.amount() > outputFluidCapacity) {
                    return false;
                }
            }
            return true;
        }

        private boolean finishRun() {
            if (!hasOutputRoom()) {
                return false;
            }
            TaughtRecipe recipe = runningRecipe == null ? activeRecipe : runningRecipe;
            progressItems.clear();
            progressFluids.clear();
            add(outputs, recipe.output(), recipe.outputCount());
            for (RecipeByproduct byproduct : recipe.byproducts()) {
                add(outputs, byproduct.item(), byproduct.count());
            }
            for (RecipeFluid fluid : recipe.fluidOutputs()) {
                addFluid(outputFluids, fluid.fluid(), fluid.amount());
            }
            running = false;
            progress = 0;
            runsFinished++;
            return true;
        }

        void tick() {
            if (!available) {
                return;
            }
            if (outputBlocked) {
                if (hasOutputRoom()) {
                    outputBlocked = false;
                    stopReason = "";
                    if (finishRun()) {
                        observe();
                        return;
                    }
                }
                observe();
                return;
            }
            if (!stopReason.isEmpty()) {
                observe();
                return;
            }
            if (running) {
                progress++;
                if (progress >= maxProgress) {
                    if (!finishRun()) {
                        outputBlocked = true;
                        stopReason = "output full";
                    }
                }
            } else if (autoStart && (findStartableRecipe()) != null) {
                startRun(findStartableRecipe());
                progress++;
                if (progress >= maxProgress) {
                    if (!finishRun()) {
                        outputBlocked = true;
                        stopReason = "output full";
                    }
                }
            }
            observe();
        }

        private TaughtRecipe findStartableRecipe() {
            for (TaughtRecipe recipe : recipes) {
                if (hasRunInputs(recipe)) {
                    return recipe;
                }
            }
            return null;
        }

        int completeSets() {
            int result = 0;
            for (TaughtRecipe recipe : recipes) {
                result = Math.max(result, completeSets(recipe));
            }
            return result;
        }

        int completeSets(TaughtRecipe recipe) {
            if (recipe == null) {
                return 0;
            }
            int sets = Integer.MAX_VALUE;
            for (Map.Entry<ItemKey, Long> entry : recipe.consumedPerRun()
                .entrySet()) {
                Integer have = inputs.get(entry.getKey());
                int count = have == null ? 0 : have.intValue();
                sets = Math.min(
                    sets,
                    (int) (count / entry.getValue()
                        .longValue()));
            }
            for (RecipeFluid fluid : recipe.fluidIngredients()) {
                Integer have = fluids.get(fluid.fluid());
                int count = have == null ? 0 : have.intValue();
                sets = Math.min(sets, count / fluid.amount());
            }
            return sets == Integer.MAX_VALUE ? 0 : Math.max(0, sets);
        }

        int runsInside() {
            return (running ? 1 : 0) + completeSets();
        }

        void observe() {
            int inside = runsInside();
            if (inside > maxRunsInside) {
                maxRunsInside = inside;
            }
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public String machineType() {
            return type;
        }

        @Override
        public boolean available() {
            return available;
        }

        @Override
        public boolean busy() {
            return busyWhileRunning && running || outputBlocked;
        }

        @Override
        public boolean running() {
            return running || outputBlocked;
        }

        @Override
        public int progress() {
            return running ? progress : 0;
        }

        @Override
        public int maxProgress() {
            return maxProgress;
        }

        @Override
        public String refusal(TaughtRecipe recipe) {
            return refusal;
        }

        @Override
        public String stallReason(TaughtRecipe recipe) {
            if (refusal != null) {
                return refusal;
            }
            return stopReason.isEmpty() ? null : stopReason;
        }

        @Override
        public List<ItemKey> heldTools() {
            List<ItemKey> keys = new ArrayList<ItemKey>();
            for (Map.Entry<ItemKey, Integer> entry : tools.entrySet()) {
                if (entry.getValue() != null && entry.getValue()
                    .intValue() > 0) {
                    keys.add(entry.getKey());
                }
            }
            return keys;
        }

        @Override
        public int countTool(ItemKey key) {
            Integer value = tools.get(key);
            return value == null ? 0 : value.intValue();
        }

        @Override
        public int insertTool(ItemKey key, int count) {
            if (!available || key == null || count <= 0) {
                return 0;
            }
            if (countTool(key) > 0 || tools.size() >= toolCapacity) {
                return 0;
            }
            tools.put(key, Integer.valueOf(1));
            observe();
            return 1;
        }

        @Override
        public int takeTool(ItemKey key, int count) {
            int taken = remove(tools, key, count);
            observe();
            return taken;
        }

        @Override
        public int countIngredient(ItemKey key) {
            Integer value = inputs.get(key);
            return value == null ? 0 : value.intValue();
        }

        @Override
        public int insertIngredient(ItemKey key, int count) {
            if (!available || key == null || count <= 0) {
                return 0;
            }
            if (running) {
                insertWhileRunning++;
            }
            if (!outputs.isEmpty() || outputBlocked) {
                insertWhileOutputPresent++;
            }
            if (running || !inputs.isEmpty() || !fluids.isEmpty() || !outputs.isEmpty()) {
                insertWhenDirty++;
            }
            int room = inputCapacity - total(inputs);
            if (room <= 0) {
                return 0;
            }
            int accepted = Math.min(Math.min(count, room), 64);
            if (accepted > 0) {
                add(inputs, key, accepted);
            }
            observe();
            return accepted;
        }

        @Override
        public int takeIngredient(ItemKey key, int count) {
            int taken = remove(inputs, key, count);
            observe();
            return taken;
        }

        @Override
        public boolean hasStoredItemContents() {
            return !inputs.isEmpty() || !tools.isEmpty();
        }

        @Override
        public boolean hasInputFluidContents() {
            return !fluids.isEmpty();
        }

        @Override
        public boolean hasOutputItemContents() {
            return !outputs.isEmpty();
        }

        @Override
        public boolean hasOutputFluidContents() {
            return !outputFluids.isEmpty();
        }

        @Override
        public Map<ItemKey, Integer> inputContents() {
            return new LinkedHashMap<ItemKey, Integer>(inputs);
        }

        @Override
        public Map<ItemKey, Integer> outputContents() {
            return new LinkedHashMap<ItemKey, Integer>(outputs);
        }

        @Override
        public int takeOutput(ItemKey key, int count) {
            int taken = remove(outputs, key, count);
            observe();
            return taken;
        }

        @Override
        public boolean acceptsFluids() {
            return true;
        }

        @Override
        public Map<FluidKey, Integer> inputFluids() {
            return new LinkedHashMap<FluidKey, Integer>(fluids);
        }

        @Override
        public int countFluid(FluidKey key) {
            Integer value = fluids.get(key);
            return value == null ? 0 : value.intValue();
        }

        @Override
        public int insertFluid(FluidKey key, int amount) {
            if (!available || key == null || amount <= 0) {
                return 0;
            }
            if (running) {
                insertWhileRunning++;
            }
            if (!outputs.isEmpty() || outputBlocked) {
                insertWhileOutputPresent++;
            }
            if (running || !inputs.isEmpty() || !fluids.isEmpty() || !outputs.isEmpty()) {
                insertWhenDirty++;
            }
            int room = fluidCapacity - total(fluids);
            if (room <= 0) {
                return 0;
            }
            int accepted = Math.min(amount, room);
            if (accepted > 0) {
                addFluid(fluids, key, accepted);
            }
            observe();
            return accepted;
        }

        @Override
        public int takeFluid(FluidKey key, int amount) {
            int taken = removeFluid(fluids, key, amount);
            observe();
            return taken;
        }

        @Override
        public Map<FluidKey, Integer> outputFluids() {
            return new LinkedHashMap<FluidKey, Integer>(outputFluids);
        }

        @Override
        public int takeOutputFluid(FluidKey key, int amount) {
            int taken = removeFluid(outputFluids, key, amount);
            observe();
            return taken;
        }

        @Override
        public boolean hasSpecialSlot() {
            return true;
        }

        @Override
        public ItemKey specialSlotItem() {
            return special;
        }

        @Override
        public int insertSpecialItem(ItemKey key, int count) {
            if (!available || key == null || count <= 0) {
                return 0;
            }
            if (special != null && !special.equals(key)) {
                return 0;
            }
            int accepted = Math.min(1, count);
            special = key;
            observe();
            return accepted;
        }

        @Override
        public int takeSpecialItem(ItemKey key, int count) {
            if (special == null || !special.equals(key) || count <= 0) {
                return 0;
            }
            special = null;
            observe();
            return 1;
        }

        @Override
        public Object owner() {
            return claimedBy;
        }

        @Override
        public boolean claim(Object owner) {
            if (claimedBy == null || claimedBy.equals(owner)) {
                claimedBy = owner;
                return true;
            }
            return false;
        }

        @Override
        public void release(Object owner) {
            if (claimedBy != null && claimedBy.equals(owner)) {
                claimedBy = null;
            }
        }

        int totalItems() {
            return total(inputs) + total(tools) + total(outputs) + total(progressItems) + (special == null ? 0 : 1);
        }

        int totalFluids() {
            return total(fluids) + total(outputFluids) + total(progressFluids);
        }
    }

    private static void tickUntilDone(ProcessingEngine engine, FaithfulMachine machine, int maxSteps) {
        for (int i = 0; i < maxSteps && !engine.isFinished(); i++) {
            engine.tickOffers(Collections.singletonList(new ProcessingEngine.Offer(machine, engine.settings(), false)));
            machine.tick();
        }
        assertTrue(engine.isFinished(), "order did not finish: " + engine.status() + " " + engine.message());
    }

    private static long totalItems(ItemStore store, FaithfulMachine machine, ProcessingEngine engine) {
        long total = 0L;
        for (Long value : store.list()
            .values()) {
            total += value == null ? 0L : value.longValue();
        }
        total += machine.totalItems();
        for (Long value : engine.pendingItems()
            .values()) {
            total += value == null ? 0L : value.longValue();
        }
        return total;
    }

    private static long totalFluids(io.github.miguelsilvaporto.sccport.craft.FluidStore store, FaithfulMachine machine,
        ProcessingEngine engine) {
        long total = 0L;
        for (FluidKey key : machine.fluids.keySet()) {
            total += machine.total(Collections.singletonMap(key, machine.fluids.get(key)));
        }
        for (FluidKey key : machine.outputFluids.keySet()) {
            total += machine.total(Collections.singletonMap(key, machine.outputFluids.get(key)));
        }
        for (Long value : engine.pendingFluidItems()
            .values()) {
            total += value == null ? 0L : value.longValue();
        }
        for (FluidKey key : new java.util.LinkedHashSet<FluidKey>(machine.fluids.keySet())) {
            total += 0L;
        }
        return total;
    }

    @Test
    void defaultSettingsKeepAtMostOneRunAndWaitForEmptyMachineAndOutputs() {
        Item a = item("one_a");
        Item b = item("one_b");
        TaughtRecipe recipe = recipe("one", b, a);
        TestStore store = new TestStore().put(a, 4);
        FaithfulMachine machine = new FaithfulMachine("m", "test:faithful").attach(recipe);
        machine.cookTicks = 4;
        ProcessingEngine engine = new ProcessingEngine(store);
        assertTrue(
            engine.settings()
                .isDefault());
        assertEquals(
            ProcessingSettings.LockMode.RESULT,
            engine.settings()
                .lockMode());
        assertEquals(
            1,
            engine.settings()
                .batchMultiplier());
        assertTrue(engine.start(recipe, 3));

        long before = totalItems(store, machine, engine);
        for (int i = 0; i < 120 && !engine.isFinished(); i++) {
            engine.tickOffers(Collections.singletonList(new ProcessingEngine.Offer(machine, engine.settings(), false)));
            machine.tick();
            assertEquals(before, totalItems(store, machine, engine), "items conserved at tick " + i);
        }
        assertTrue(engine.isFinished(), engine.status() + " " + engine.message());
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(3L, engine.runsDone());
        assertEquals(3L, store.count(key(b)));
        assertEquals(1L, store.count(key(a)));
        assertEquals(1, machine.maxRunsInside, "default batch 1 keeps at most one run inside");
        assertEquals(0, machine.insertWhileRunning, "the next run never goes in while progress is running");
        assertEquals(0, machine.insertWhileOutputPresent, "outputs are taken before the next run goes in");
        assertEquals(0, machine.insertWhenDirty, "inputs, tanks and slots are empty before the next run");
    }

    @Test
    void batchLoadsSeveralRunsAtOnceAndStopsEarlyWhenMachineIsFull() {
        Item a = item("batch_a");
        Item b = item("batch_b");
        TaughtRecipe recipe = recipe("batch", b, a);
        TestStore store = new TestStore().put(a, 5);
        FaithfulMachine machine = new FaithfulMachine("m", "test:faithful").attach(recipe);
        machine.cookTicks = 2;
        machine.inputCapacity = 3;
        ProcessingEngine engine = new ProcessingEngine(store);
        engine.setBatchMultiplier(3);
        assertTrue(engine.start(recipe, 5));
        long before = totalItems(store, machine, engine);
        for (int i = 0; i < 160 && !engine.isFinished(); i++) {
            engine.tickOffers(Collections.singletonList(new ProcessingEngine.Offer(machine, engine.settings(), false)));
            machine.tick();
            assertEquals(before, totalItems(store, machine, engine), "items conserved at tick " + i);
        }
        assertEquals(ProcessingEngine.Status.DONE, engine.status(), engine.message());
        assertEquals(5L, engine.runsDone());
        assertEquals(5L, store.count(key(b)));
        assertEquals(0L, store.count(key(a)));
        assertTrue(machine.maxRunsInside <= 3, "batch of 3 never holds more than 3 runs: " + machine.maxRunsInside);
        assertEquals(3, machine.maxRunsInside, "a full batch was really loaded at once");
        assertTrue(machine.maxRunsInside <= machine.inputCapacity);
    }

    @Test
    void batchStopsEarlyWithoutLosingAPartialRun() {
        Item a = item("partial_a");
        Item b = item("partial_b");
        Item out = item("partial_out");
        TaughtRecipe recipe = new TaughtRecipe(
            "partial",
            "test:faithful",
            key(out),
            2,
            Arrays.asList(RecipeIngredient.of(stack(a, 1), 1), RecipeIngredient.of(stack(b, 1), 1)));
        TestStore store = new TestStore().put(a, 4)
            .put(b, 4);
        FaithfulMachine machine = new FaithfulMachine("m", "test:faithful").attach(recipe);
        machine.cookTicks = 2;
        machine.inputCapacity = 5;
        ProcessingEngine engine = new ProcessingEngine(store);
        engine.setBatchMultiplier(3);
        assertTrue(engine.start(recipe, 8));
        long before = totalItems(store, machine, engine);
        for (int i = 0; i < 180 && !engine.isFinished(); i++) {
            engine.tickOffers(Collections.singletonList(new ProcessingEngine.Offer(machine, engine.settings(), false)));
            machine.tick();
            assertEquals(before, totalItems(store, machine, engine), "items conserved at tick " + i);
        }
        assertEquals(ProcessingEngine.Status.DONE, engine.status(), engine.message());
        assertEquals(4L, engine.runsDone());
        assertEquals(8L, store.count(key(out)));
        assertEquals(0L, store.count(key(a)));
        assertEquals(0L, store.count(key(b)));
        assertEquals(2, machine.maxRunsInside, "a full machine ends the batch early at two runs");
        assertTrue(machine.maxRunsInside <= 3);
    }

    @Test
    void lockOffPipelinesNextBatchAsSoonAsMachineTakesPrevious() {
        Item a = item("pipe_a");
        Item b = item("pipe_b");
        TaughtRecipe recipe = recipe("pipe", b, a);
        TestStore store = new TestStore().put(a, 2);
        FaithfulMachine machine = new FaithfulMachine("m", "test:faithful").attach(recipe);
        machine.cookTicks = 6;
        machine.inputCapacity = 1;
        ProcessingEngine engine = new ProcessingEngine(store);
        engine.setLockMode(ProcessingSettings.LockMode.OFF);
        assertTrue(engine.start(recipe, 2));
        for (int i = 0; i < 60 && !engine.isFinished(); i++) {
            engine.tickOffers(Collections.singletonList(new ProcessingEngine.Offer(machine, engine.settings(), false)));
            machine.tick();
        }
        assertEquals(ProcessingEngine.Status.DONE, engine.status(), engine.message());
        assertEquals(2L, store.count(key(b)));
        assertEquals(2, machine.maxRunsInside, "OFF puts the next run in while the previous one is cooking");
        assertTrue(machine.insertWhileRunning > 0, "the next run goes in as soon as the machine took the previous");
    }

    @Test
    void lockRedstoneHoldsInsertionUntilSignalIsOff() {
        Item a = item("red_a");
        Item b = item("red_b");
        TaughtRecipe recipe = recipe("red", b, a);
        TestStore store = new TestStore().put(a, 2);
        FaithfulMachine machine = new FaithfulMachine("m", "test:faithful").attach(recipe);
        machine.cookTicks = 3;
        machine.inputCapacity = 1;
        ProcessingEngine engine = new ProcessingEngine(store);
        engine.setLockMode(ProcessingSettings.LockMode.REDSTONE);
        engine.setRedstonePowered(true);
        assertTrue(engine.start(recipe, 2));
        ProcessingEngine.Offer on = new ProcessingEngine.Offer(machine, engine.settings(), true);
        engine.tickOffers(Collections.singletonList(on));
        assertEquals(ProcessingEngine.Status.WAITING_REDSTONE, engine.status());
        assertEquals(2L, store.count(key(a)), "nothing is taken while powered");
        assertTrue(machine.inputs.isEmpty());

        // Unpowered: the first run goes in, then power keeps the second one out.
        ProcessingEngine.Offer off = new ProcessingEngine.Offer(machine, engine.settings(), false);
        engine.tickOffers(Collections.singletonList(off));
        machine.tick();
        ProcessingEngine.Offer backOn = new ProcessingEngine.Offer(machine, engine.settings(), true);
        engine.tickOffers(Collections.singletonList(backOn));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status(), "the running batch still finishes");
        for (int i = 0; i < 30 && engine.status() != ProcessingEngine.Status.WAITING_REDSTONE; i++) {
            engine.tickOffers(Collections.singletonList(backOn));
            machine.tick();
        }
        assertEquals(ProcessingEngine.Status.WAITING_REDSTONE, engine.status());
        assertEquals(1, machine.runsStarted);
        assertTrue(machine.inputs.isEmpty(), "the second run is not inserted while the signal is on");
        assertEquals(1L, store.count(key(b)));

        engine.setRedstonePowered(false);
        for (int i = 0; i < 80 && !engine.isFinished(); i++) {
            engine.tickOffers(Collections.singletonList(off));
            machine.tick();
        }
        assertEquals(ProcessingEngine.Status.DONE, engine.status(), engine.message());
        assertEquals(2L, store.count(key(b)));
    }

    @Test
    void lockEmptyReturnsToolsAndSpecialBetweenBatches() {
        Item a = item("empty_a");
        Item b = item("empty_b");
        Item screw = tool("empty_screw");
        Item lens = item("empty_lens");
        TaughtRecipe recipe = recipeWithToolAndSpecial("empty", b, a, screw, lens);
        TestStore store = new TestStore().put(a, 2)
            .put(screw, 1)
            .put(lens, 1);
        FaithfulMachine machine = new FaithfulMachine("m", "test:faithful").attach(recipe);
        machine.cookTicks = 3;
        ProcessingEngine engine = new ProcessingEngine(store);
        engine.setLockMode(ProcessingSettings.LockMode.EMPTY);
        assertTrue(engine.start(recipe, 2));
        boolean sawEmptyBetweenRuns = false;
        for (int i = 0; i < 120 && !engine.isFinished(); i++) {
            engine.tickOffers(Collections.singletonList(new ProcessingEngine.Offer(machine, engine.settings(), false)));
            if (engine.status() == ProcessingEngine.Status.PREPARING && machine.runsFinished == 1) {
                // The machine must be empty of the finished batch before the second starts.
                if (machine.tools.isEmpty() && machine.special == null && machine.inputs.isEmpty()) {
                    sawEmptyBetweenRuns = true;
                }
            }
            machine.tick();
        }
        assertEquals(ProcessingEngine.Status.DONE, engine.status(), engine.message());
        assertEquals(2L, store.count(key(b)));
        assertEquals(1L, store.count(key(screw)), "EMPTY returns the tool between batches and at the end");
        assertEquals(1L, store.count(key(lens)), "EMPTY returns the special item between batches");
        assertTrue(machine.tools.isEmpty(), "nothing of the batch stays in the tool slots");
        assertNull(machine.special, "special slot is empty after EMPTY");
        assertTrue(sawEmptyBetweenRuns, "machine was empty before the second batch");
        assertTrue(machine.maxRunsInside <= 1);
    }

    @Test
    void foreignItemAndFluidAreNeverTakenMixedOrCreditedAndResume() {
        Item a = item("foreign_a");
        Item b = item("foreign_b");
        Item junk = item("foreign_junk");
        Fluid water = newFluid("scc_foreign_water");
        Fluid steam = newFluid("scc_foreign_steam");
        FluidKey waterKey = FluidKey.of(water, null);
        FluidKey steamKey = FluidKey.of(steam, null);
        Fluid junkFluid = newFluid("scc_foreign_junk_fluid");
        FluidKey junkFluidKey = FluidKey.of(junkFluid, null);
        TaughtRecipe recipe = recipeWithFluid("foreign", b, a, water, steam, 100);
        TestStore store = new TestStore().put(a, 2);
        TestFluidStore fluids = new TestFluidStore().put(waterKey, 200);
        FaithfulMachine machine = new FaithfulMachine("m", "test:faithful").attach(recipe);
        machine.cookTicks = 3;
        machine.putInput(stack(junk, 2));
        machine.putFluid(junkFluidKey, 50);
        ProcessingEngine engine = new ProcessingEngine(store);
        engine.setFluidStore(fluids);
        assertTrue(engine.start(recipe, 2));
        engine.tickOffers(Collections.singletonList(new ProcessingEngine.Offer(machine, engine.settings(), false)));
        assertEquals(ProcessingEngine.Status.WAITING_FOREIGN, engine.status());
        assertTrue(
            engine.message()
                .toLowerCase()
                .contains("foreign"),
            engine.message());
        assertEquals(2L, store.count(key(a)), "recipe stock is untouched while foreign stuff blocks");
        assertEquals(0L, fluids.getAmount(junkFluidKey), "foreign fluid is never taken into fluid storage");
        assertEquals(200L, fluids.getAmount(waterKey));
        assertEquals(2, machine.inputs.get(key(junk)), "foreign item stays in the machine");
        assertEquals(50, machine.fluids.get(junkFluidKey), "foreign fluid stays in the machine");
        assertTrue(
            engine.pendingItems()
                .isEmpty());

        // The player/pipe clears its things; the order resumes by itself.
        assertEquals(2, machine.takeIngredient(key(junk), 2));
        assertEquals(50, machine.takeFluid(junkFluidKey, 50));
        long beforeItems = totalItems(store, machine, engine);
        for (int i = 0; i < 100 && !engine.isFinished(); i++) {
            engine.tickOffers(Collections.singletonList(new ProcessingEngine.Offer(machine, engine.settings(), false)));
            machine.tick();
            assertEquals(beforeItems, totalItems(store, machine, engine));
        }
        assertEquals(ProcessingEngine.Status.DONE, engine.status(), engine.message());
        assertEquals(2L, store.count(key(b)));
        assertEquals(0L, fluids.getAmount(waterKey));
        assertEquals(200L, fluids.getAmount(steamKey));
    }

    @Test
    void midRunStallKeepsOrderWithReasonAndResumesWhenRepaired() {
        Item a = item("stall_a");
        Item b = item("stall_b");
        TaughtRecipe recipe = recipe("stall", b, a);
        String[][] cases = { { "No power", "WAITING_POWER" }, { "Wrong voltage", "WAITING_VOLTAGE" },
            { "Output full", "WAITING_OUTPUT_FULL" }, { "Maintenance incomplete", "WAITING_MAINTENANCE" } };
        for (String[] kase : cases) {
            TestStore store = new TestStore().put(a, 2);
            FaithfulMachine machine = new FaithfulMachine("m", "test:faithful").attach(recipe);
            machine.cookTicks = 5;
            ProcessingEngine engine = new ProcessingEngine(store);
            assertTrue(engine.start(recipe, 1));
            ProcessingEngine.Offer offer = new ProcessingEngine.Offer(machine, engine.settings(), false);
            engine.tickOffers(Collections.singletonList(offer));
            machine.tick();
            assertTrue(machine.running);
            machine.stopReason = kase[0];
            engine.tickOffers(Collections.singletonList(offer));
            assertEquals(ProcessingEngine.Status.valueOf(kase[1]), engine.status(), kase[0] + " -> " + engine.status());
            assertTrue(
                engine.message()
                    .toLowerCase()
                    .contains(
                        kase[0].toLowerCase()
                            .split(" ")[0]),
                engine.message());
            assertFalse(engine.isFinished(), "a stopped machine keeps the order");
            assertEquals(0L, store.count(key(b)), "nothing is delivered while stopped");
            assertEquals(1L, store.count(key(a)), "no new ingredient is taken while stopped");
            assertFalse(engine.pendingReturns(), "nothing is lost while waiting");
            assertEquals(1, machine.progressItems.size() + machine.inputs.size(), "the run stays inside the machine");

            machine.stopReason = "";
            for (int i = 0; i < 40 && !engine.isFinished(); i++) {
                engine.tickOffers(Collections.singletonList(offer));
                machine.tick();
            }
            assertEquals(
                ProcessingEngine.Status.DONE,
                engine.status(),
                kase[0] + " did not resume: " + engine.message());
            assertEquals(1L, store.count(key(b)));
            assertEquals(1L, store.count(key(a)));
        }
    }

    @Test
    void stalledProgressWithoutReasonReportsAndResumesWhenProgressMoves() {
        Item a = item("stall_progress_a");
        Item b = item("stall_progress_b");
        TaughtRecipe recipe = recipe("stall_progress", b, a);
        TestStore store = new TestStore().put(a, 1);
        FaithfulMachine machine = new FaithfulMachine("m", "test:faithful").attach(recipe);
        machine.cookTicks = 50;
        ProcessingEngine engine = new ProcessingEngine(store);
        assertTrue(engine.start(recipe, 1));
        ProcessingEngine.Offer offer = new ProcessingEngine.Offer(machine, engine.settings(), false);
        engine.tickOffers(Collections.singletonList(offer));
        machine.tick();
        assertTrue(machine.running);
        // Freeze the machine progress without touching its stop reason.
        machine.stopReason = " ";
        assertTrue(
            machine.stopReason.trim()
                .isEmpty());
        for (int i = 0; i < 25; i++) {
            engine.tickOffers(Collections.singletonList(offer));
        }
        assertEquals(ProcessingEngine.Status.WAITING_STALLED, engine.status());
        assertTrue(
            engine.message()
                .toLowerCase()
                .contains("not making progress"),
            engine.message());
        machine.stopReason = "";
        for (int i = 0; i < 120 && !engine.isFinished(); i++) {
            engine.tickOffers(Collections.singletonList(offer));
            machine.tick();
        }
        assertEquals(ProcessingEngine.Status.DONE, engine.status(), engine.message());
        assertEquals(1L, store.count(key(b)));
    }

    @Test
    void twoEnginesOnOneMachineNeverMixAndBothFinish() {
        Item a = item("shared_a");
        Item b = item("shared_b");
        Item c = item("shared_c");
        Item d = item("shared_d");
        TaughtRecipe first = recipe("first", b, a);
        TaughtRecipe second = recipe("second", d, c);
        TestStore storeA = new TestStore().put(a, 3);
        TestStore storeB = new TestStore().put(c, 2);
        FaithfulMachine machine = new FaithfulMachine("m", "test:faithful").attach(first);
        machine.attach(second);
        machine.cookTicks = 4;
        ProcessingEngine engineA = new ProcessingEngine(storeA);
        ProcessingEngine engineB = new ProcessingEngine(storeB);
        assertTrue(engineA.start(first, 3));
        assertTrue(engineB.start(second, 2));
        ProcessingEngine.Offer offerA = new ProcessingEngine.Offer(machine, engineA.settings(), false);
        ProcessingEngine.Offer offerB = new ProcessingEngine.Offer(machine, engineB.settings(), false);
        for (int i = 0; i < 200 && (!engineA.isFinished() || !engineB.isFinished()); i++) {
            engineA.tickOffers(Collections.singletonList(offerA));
            engineB.tickOffers(Collections.singletonList(offerB));
            machine.tick();
            assertTrue(machine.maxRunsInside <= 1, "two engines never put two runs in one machine");
        }
        assertEquals(ProcessingEngine.Status.DONE, engineA.status(), engineA.message());
        assertEquals(ProcessingEngine.Status.DONE, engineB.status(), engineB.message());
        assertEquals(3L, storeA.count(key(b)));
        assertEquals(0L, storeA.count(key(a)));
        assertEquals(2L, storeB.count(key(d)));
        assertEquals(0L, storeB.count(key(c)));
        assertEquals(0L, storeA.count(key(d)), "recipe A never produces recipe B's output");
        assertEquals(0L, storeB.count(key(b)), "recipe B never produces recipe A's output");
        assertEquals(0L, storeA.count(key(c)));
        assertEquals(0L, storeB.count(key(a)));
        assertTrue(machine.inputs.isEmpty() && machine.outputs.isEmpty());
    }

    @Test
    void restartAndUnloadedTicksResumeWithoutLossOrDoubling() {
        Item a = item("reload_one_a");
        Item b = item("reload_one_b");
        TaughtRecipe recipe = recipe("reload_one", b, a);
        TestStore store = new TestStore().put(a, 2);
        FaithfulMachine machine = new FaithfulMachine("m", "test:faithful").attach(recipe);
        machine.cookTicks = 12;
        ProcessingEngine engine = new ProcessingEngine(store);
        assertTrue(engine.start(recipe, 2));
        ProcessingEngine.Offer offer = new ProcessingEngine.Offer(machine, engine.settings(), false);
        engine.tickOffers(Collections.singletonList(offer));
        machine.tick();
        assertTrue(machine.running);
        assertEquals(1, machine.runsInside());
        long before = totalItems(store, machine, engine);

        NBTTagCompound saved = engine.writeToNBT();
        ProcessingEngine reloaded = new ProcessingEngine(store);
        reloaded.readFromNBT(saved);
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, reloaded.status());

        // Machine chunk unloaded: no offers for a while. The order waits and touches nothing.
        for (int i = 0; i < 5; i++) {
            reloaded.tickOffers(Collections.<ProcessingEngine.Offer>emptyList());
            assertEquals(ProcessingEngine.Status.WAITING_MACHINE, reloaded.status());
            assertTrue(reloaded.isActive());
        }
        assertEquals(before, totalItems(store, machine, reloaded));

        // Chunk loads again: same engine owner key/machine id resumes the run.
        for (int i = 0; i < 80 && !reloaded.isFinished(); i++) {
            reloaded.tickOffers(Collections.singletonList(offer));
            machine.tick();
            assertEquals(before, totalItems(store, machine, reloaded));
        }
        assertEquals(ProcessingEngine.Status.DONE, reloaded.status(), reloaded.message());
        assertEquals(2L, store.count(key(b)));
        assertEquals(2L, reloaded.runsDone());
        assertEquals(0L, store.count(key(a)));
        assertNull(machine.claimedBy, "released after completion");
    }
}
