package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.RecipeFlow;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.FakeMachine;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.TestFluidStore;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.TestStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Real engine execution of the custom flow options with a world-free flow host. */
class FlowExecutionTest {

    private static final class FakeHost implements FlowHost {

        int portCount;
        final List<Map<ItemKey, Long>> items = new ArrayList<Map<ItemKey, Long>>();
        final List<Map<FluidKey, Long>> fluids = new ArrayList<Map<FluidKey, Long>>();
        final List<Boolean> acceptItems = new ArrayList<Boolean>();
        long energy = -1L;
        boolean signal;
        long time;
        int power = -1;
        final List<Integer> powerChanges = new ArrayList<Integer>();

        FakeHost(int ports) {
            for (int i = 0; i < ports; i++) {
                items.add(new LinkedHashMap<ItemKey, Long>());
                fluids.add(new LinkedHashMap<FluidKey, Long>());
                acceptItems.add(Boolean.TRUE);
            }
            portCount = ports;
        }

        @Override
        public int portCount() {
            return portCount;
        }

        @Override
        public boolean portEmpty(int port) {
            return items.get(port)
                .isEmpty();
        }

        @Override
        public boolean portAcceptsItems(int port) {
            return port >= 0 && port < portCount && acceptItems.get(port)
                .booleanValue();
        }

        @Override
        public int insertPortItem(int port, int slot, ItemKey key, int count, boolean simulate) {
            if (key == null || count <= 0 || !acceptItems.get(port)
                .booleanValue()) {
                return 0;
            }
            if (!simulate) {
                Map<ItemKey, Long> map = items.get(port);
                Long current = map.get(key);
                map.put(
                    key,
                    Long.valueOf((current == null ? 0L : current.longValue()) + count));
            }
            return count;
        }

        @Override
        public ItemStackHolder extractPortItem(int port, ItemKey key, int max, boolean simulate) {
            if (key == null || max <= 0) {
                return ItemStackHolder.EMPTY;
            }
            Map<ItemKey, Long> map = items.get(port);
            Long current = map.get(key);
            if (current == null || current.longValue() <= 0L) {
                return ItemStackHolder.EMPTY;
            }
            int taken = (int) Math.min(max, current.longValue());
            if (!simulate) {
                long left = current.longValue() - taken;
                if (left > 0L) {
                    map.put(key, Long.valueOf(left));
                } else {
                    map.remove(key);
                }
            }
            return new ItemStackHolder(key.toStack(taken));
        }

        @Override
        public int countPortItem(int port, ItemKey key) {
            Long value = items.get(port)
                .get(key);
            return value == null ? 0 : (int) Math.min(Integer.MAX_VALUE, value.longValue());
        }

        @Override
        public int fillPortFluid(int port, FluidKey fluid, int amount, boolean simulate) {
            if (fluid == null || amount <= 0) {
                return 0;
            }
            if (!simulate) {
                Map<FluidKey, Long> map = fluids.get(port);
                Long current = map.get(fluid);
                map.put(
                    fluid,
                    Long.valueOf((current == null ? 0L : current.longValue()) + amount));
            }
            return amount;
        }

        @Override
        public int drainPortFluid(int port, FluidKey fluid, int amount, boolean simulate) {
            if (fluid == null || amount <= 0) {
                return 0;
            }
            Map<FluidKey, Long> map = fluids.get(port);
            Long current = map.get(fluid);
            if (current == null || current.longValue() <= 0L) {
                return 0;
            }
            int taken = (int) Math.min(amount, current.longValue());
            if (!simulate) {
                long left = current.longValue() - taken;
                if (left > 0L) {
                    map.put(fluid, Long.valueOf(left));
                } else {
                    map.remove(fluid);
                }
            }
            return taken;
        }

        @Override
        public int countPortFluid(int port, FluidKey fluid) {
            Long value = fluids.get(port)
                .get(fluid);
            return value == null ? 0 : (int) Math.min(Integer.MAX_VALUE, value.longValue());
        }

        @Override
        public long machineEnergyStored() {
            return energy;
        }

        @Override
        public boolean neighborRedstone() {
            return signal;
        }

        @Override
        public long worldTime() {
            return time;
        }

        @Override
        public void setFlowPower(int newPower) {
            power = newPower;
            powerChanges.add(Integer.valueOf(newPower));
        }

        void addItem(int port, ItemStack stack) {
            Map<ItemKey, Long> map = items.get(port);
            ItemKey itemKey = ItemKey.of(stack);
            Long current = map.get(itemKey);
            map.put(
                itemKey,
                Long.valueOf((current == null ? 0L : current.longValue()) + stack.stackSize));
        }

        void addFluid(int port, FluidKey key, long amount) {
            Map<FluidKey, Long> map = fluids.get(port);
            Long current = map.get(key);
            map.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + amount));
        }

        void moveItemsToMachine(int port, FakeMachine machine) {
            Map<ItemKey, Long> map = items.get(port);
            for (Map.Entry<ItemKey, Long> entry : new ArrayList<Map.Entry<ItemKey, Long>>(map.entrySet())) {
                long left = entry.getValue() == null ? 0L : entry.getValue()
                    .longValue();
                while (left > 0L) {
                    int count = (int) Math.min(left, 64L);
                    machine.putInput(entry.getKey()
                        .toStack(count));
                    left -= count;
                }
            }
            map.clear();
        }
    }

    private static ProcessingEngine engine(TestStore store, TestFluidStore fluids, FakeHost host) {
        ProcessingEngine engine = new ProcessingEngine(store);
        engine.setFluidStore(fluids);
        engine.setFlowHost(host);
        return engine;
    }

    private static RecipeFlow flow(List<RecipeFlow.Route> routes, List<Integer> fluidTargets, int delay,
        boolean waitEmpty, int maxWait, int resultFrom, int rsOut, int rsIn, int energy, int batch, int cycle) {
        return new RecipeFlow(
            routes,
            fluidTargets,
            delay,
            waitEmpty,
            maxWait,
            resultFrom,
            rsOut,
            rsIn,
            energy,
            batch,
            0,
            cycle,
            "",
            null);
    }

    private static RecipeFlow oneRoute(RecipeFlow.Route route) {
        return flow(
            Collections.singletonList(route),
            Collections.<Integer>emptyList(),
            0,
            false,
            0,
            0,
            RecipeFlow.RS_OUT_NONE,
            RecipeFlow.RS_IN_IGNORE,
            0,
            0,
            0);
    }

    @Test
    void fixedMachineSlotAndPortRouteDeliverInputsAndCollectTheOutput() {
        Item a = item("flow_slot_a");
        Item b = item("flow_slot_b");
        Item out = item("flow_slot_out");
        RecipeFlow flow = flow(
            Arrays.asList(new RecipeFlow.Route(RecipeFlow.TARGET_MACHINE, 2, 0), new RecipeFlow.Route(1, -1, 0)),
            Collections.<Integer>emptyList(),
            0,
            false,
            0,
            0,
            0,
            0,
            0,
            0,
            0);
        TaughtRecipe recipe = new TaughtRecipe(
            "slot_port",
            "test:press",
            key(out),
            1,
            Arrays.asList(new RecipeIngredient(key(a), 1, false), new RecipeIngredient(key(b), 1, false)))
                .withFlow(flow);
        TestStore store = new TestStore().put(a, 1)
            .put(b, 1);
        FakeHost host = new FakeHost(1);
        FakeMachine machine = new FakeMachine("slot", "test:press").attach(recipe, 0);
        ProcessingEngine engine = engine(store, new TestFluidStore(), host);
        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(machine));
        assertTrue(
            machine.events.contains("insertIngredientAt:2:" + key(a) + ":1"),
            "fixed machine slot is used: " + machine.events);
        assertEquals(1L, host.countPortItem(0, key(b)));
        assertEquals(0L, store.count(key(a)));
        assertEquals(0L, store.count(key(b)));

        host.moveItemsToMachine(0, machine);
        assertEquals(0, host.countPortItem(0, key(b)));
        machine.tick();
        engine.tick(Collections.singletonList(machine));
        for (int guard = 0; guard < 10 && !engine.isFinished(); guard++) {
            machine.tick();
            engine.tick(Collections.singletonList(machine));
        }
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(1L, store.count(key(out)));
        assertTrue(host.portEmpty(0));
    }

    @Test
    void spreadUsesFreePortsWithoutTouchingExistingItemsAndFluidTargetsAPort() {
        Item a = item("flow_spread_a");
        Item out = item("flow_spread_out");
        Item existing = item("flow_spread_existing");
        Fluid fluid = new Fluid("scc_flow_spread_fluid");
        FluidNames.nameOf(fluid);
        FluidKey fluidKey = FluidKey.of(fluid, null);
        RecipeFlow flow = flow(
            Collections.singletonList(new RecipeFlow.Route(RecipeFlow.TARGET_SPREAD, -1, 0)),
            Collections.singletonList(Integer.valueOf(2)),
            0,
            false,
            0,
            0,
            0,
            0,
            0,
            0,
            0);
        TaughtRecipe recipe = new TaughtRecipe(
            "spread",
            "test:press",
            key(out),
            1,
            Collections.singletonList(new RecipeIngredient(key(a), 2, false)),
            Collections.singletonList(new RecipeFluid(fluidKey, 100)),
            Collections.<RecipeByproduct>emptyList(),
            false).withFlow(flow);
        TestStore store = new TestStore().put(a, 2);
        TestFluidStore fluidStore = new TestFluidStore().put(fluidKey, 100);
        FakeHost host = new FakeHost(3);
        host.addItem(0, stack(existing, 1));
        FakeMachine machine = new FakeMachine("spread", "test:press").attach(recipe, 0);
        ProcessingEngine engine = engine(store, fluidStore, host);
        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(machine));
        assertEquals(0L, machine.countIngredient(key(a)), "spread items go to ports, not the machine");
        assertEquals(1L, host.countPortItem(0, key(existing)), "existing item is left alone");
        assertEquals(0, host.countPortItem(0, key(a)), "spread skips a non-empty port");
        assertEquals(1, host.countPortItem(1, key(a)));
        assertEquals(1, host.countPortItem(2, key(a)));
        assertEquals(100, host.countPortFluid(1, fluidKey));
        assertEquals(0L, fluidStore.getAmount(fluidKey));

        // Simulate the machine pulling the spread items in from the linked ports.
        host.moveItemsToMachine(1, machine);
        host.moveItemsToMachine(2, machine);
        machine.fluids.put(fluidKey, Integer.valueOf(host.countPortFluid(1, fluidKey)));
        host.fluids.get(1)
            .remove(fluidKey);
        assertEquals(2, machine.countIngredient(key(a)));
        machine.tick();
        assertEquals(0L, machine.countIngredient(key(a)));
        engine.tick(Collections.singletonList(machine));
        for (int guard = 0; guard < 10 && !engine.isFinished(); guard++) {
            machine.tick();
            engine.tick(Collections.singletonList(machine));
        }
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(1L, store.count(key(out)));
        assertEquals(1L, host.countPortItem(0, key(existing)));
    }

    @Test
    void wavesWaitForTheDelayAndForTheMachineToEmpty() {
        Item a = item("flow_wave_a");
        Item b = item("flow_wave_b");
        Item out = item("flow_wave_out");
        RecipeFlow flow = flow(
            Arrays.asList(
                new RecipeFlow.Route(RecipeFlow.TARGET_MACHINE, -1, 0),
                new RecipeFlow.Route(RecipeFlow.TARGET_MACHINE, -1, 1)),
            Collections.<Integer>emptyList(),
            40,
            true,
            0,
            0,
            0,
            0,
            0,
            0,
            0);
        TaughtRecipe recipe = new TaughtRecipe(
            "waves",
            "test:press",
            key(out),
            1,
            Arrays.asList(new RecipeIngredient(key(a), 1, false), new RecipeIngredient(key(b), 1, false)))
                .withFlow(flow);
        TestStore store = new TestStore().put(a, 1)
            .put(b, 1);
        FakeHost host = new FakeHost(0);
        FakeMachine machine = new FakeMachine("waves", "test:press").attach(recipe, 0);
        ProcessingEngine engine = engine(store, new TestFluidStore(), host);
        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(machine));
        assertEquals(1, machine.countIngredient(key(a)));
        assertEquals(0, machine.countIngredient(key(b)), "wave 1 waits");
        assertTrue(engine.hasStaged());

        host.time = 39L;
        engine.tick(Collections.singletonList(machine));
        assertEquals(0, machine.countIngredient(key(b)), "delay is not over yet");
        host.time = 40L;
        engine.tick(Collections.singletonList(machine));
        assertEquals(0, machine.countIngredient(key(b)), "waitEmpty holds wave 1 while wave 0 is still in the machine");

        // The machine consumed wave 0, so wave 1 may go in.
        assertEquals(1, machine.takeIngredient(key(a), 1));
        engine.tick(Collections.singletonList(machine));
        assertEquals(1, machine.countIngredient(key(b)), "wave 1 arrives once the previous wave is gone");
        assertFalse(engine.hasStaged());

        machine.putInput(stack(a, 1));
        machine.tick();
        engine.tick(Collections.singletonList(machine));
        for (int guard = 0; guard < 10 && !engine.isFinished(); guard++) {
            machine.tick();
            engine.tick(Collections.singletonList(machine));
        }
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(1L, store.count(key(out)));
        assertEquals(0L, store.count(key(a)));
        assertEquals(0L, store.count(key(b)));
    }

    @Test
    void waitEmptyContinuesAfterMaxWaitAndCancelReturnsStagedAndPortItems() {
        Item a = item("flow_maxwait_a");
        Item b = item("flow_maxwait_b");
        Item out = item("flow_maxwait_out");
        RecipeFlow flow = flow(
            Arrays.asList(
                new RecipeFlow.Route(RecipeFlow.TARGET_MACHINE, -1, 0),
                new RecipeFlow.Route(1, -1, 1)),
            Collections.<Integer>emptyList(),
            0,
            true,
            1,
            0,
            0,
            0,
            0,
            0,
            0);
        TaughtRecipe recipe = new TaughtRecipe(
            "maxwait",
            "test:press",
            key(out),
            1,
            Arrays.asList(new RecipeIngredient(key(a), 1, false), new RecipeIngredient(key(b), 1, false)))
                .withFlow(flow);
        TestStore store = new TestStore().put(a, 1)
            .put(b, 1);
        FakeHost host = new FakeHost(1);
        FakeMachine machine = new FakeMachine("maxwait", "test:press").attach(recipe, 0);
        ProcessingEngine engine = engine(store, new TestFluidStore(), host);
        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(machine));
        assertEquals(1, machine.countIngredient(key(a)));
        host.time = 19L;
        engine.tick(Collections.singletonList(machine));
        assertEquals(0L, host.countPortItem(0, key(b)), "before maxWait");
        host.time = 20L;
        engine.tick(Collections.singletonList(machine));
        assertEquals(1L, host.countPortItem(0, key(b)), "maxWait forces wave 1 into the port");
        assertTrue(engine.cancel());
        for (int guard = 0; guard < 20 && !engine.isFinished(); guard++) {
            engine.tick(Collections.singletonList(machine));
        }
        assertEquals(0L, host.countPortItem(0, key(b)), "port item returns on cancel");
        assertEquals(1L, store.count(key(a)), "machine item returns on cancel");
        assertEquals(1L, store.count(key(b)));
    }

    @Test
    void redstoneAndEnergyGatesBlockPreparationAndPowerPulsesAndHolds() {
        Item a = item("flow_gate_a");
        Item out = item("flow_gate_out");
        RecipeFlow redstone = flow(
            Collections.singletonList(new RecipeFlow.Route(RecipeFlow.TARGET_MACHINE, -1, 0)),
            Collections.<Integer>emptyList(),
            0,
            false,
            0,
            0,
            RecipeFlow.RS_OUT_PULSE,
            RecipeFlow.RS_IN_HIGH,
            1000,
            0,
            0);
        TaughtRecipe recipe = new TaughtRecipe(
            "gates",
            "test:press",
            key(out),
            1,
            Collections.singletonList(new RecipeIngredient(key(a), 1, false))).withFlow(redstone);
        TestStore store = new TestStore().put(a, 1);
        FakeHost host = new FakeHost(0);
        host.signal = false;
        host.energy = 0L;
        FakeMachine machine = new FakeMachine("gates", "test:press").attach(recipe, 0);
        ProcessingEngine engine = engine(store, new TestFluidStore(), host);
        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(machine));
        assertEquals(ProcessingEngine.Status.WAITING_REDSTONE, engine.status());
        assertEquals(1L, store.count(key(a)));
        host.signal = true;
        engine.tick(Collections.singletonList(machine));
        assertEquals(ProcessingEngine.Status.WAITING_FLOW, engine.status());
        assertEquals(1L, store.count(key(a)), "energy gate blocks before taking ingredients");
        assertTrue(engine.message()
            .contains("flow_energy"));
        host.energy = 1000L;
        engine.tick(Collections.singletonList(machine));
        assertEquals(1, machine.countIngredient(key(a)));
        assertEquals(15, host.power, "pulse powers the calculator");
        assertEquals(0L, store.count(key(a)));

        // The machine output arrives; collecting it clears the pulse.
        machine.tick();
        engine.tick(Collections.singletonList(machine));
        for (int guard = 0; guard < 10 && !engine.isFinished(); guard++) {
            machine.tick();
            engine.tick(Collections.singletonList(machine));
        }
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(0, host.power);
        assertEquals(1L, store.count(key(out)));
    }

    @Test
    void pulseTurnsOffWithTimeAndHoldStaysUntilResultArrives() {
        Item a = item("flow_power_a");
        Item out = item("flow_power_out");
        for (int mode : new int[] { RecipeFlow.RS_OUT_PULSE, RecipeFlow.RS_OUT_HOLD }) {
            RecipeFlow flow = flow(
                Collections.singletonList(new RecipeFlow.Route(RecipeFlow.TARGET_MACHINE, -1, 0)),
                Collections.<Integer>emptyList(),
                0,
                false,
                0,
                1,
                mode,
                0,
                0,
                0,
                0);
            TaughtRecipe recipe = new TaughtRecipe(
                "power" + mode,
                "test:press",
                key(out),
                1,
                Collections.singletonList(new RecipeIngredient(key(a), 1, false))).withFlow(flow);
            TestStore store = new TestStore().put(a, 1);
            TestFluidStore fluids = new TestFluidStore();
            FakeHost host = new FakeHost(1);
            FakeMachine machine = new FakeMachine("power" + mode, "test:press").attach(recipe, 0);
            ProcessingEngine engine = engine(store, fluids, host);
            assertTrue(engine.start(recipe, 1));
            engine.tick(Collections.singletonList(machine));
            assertEquals(1, machine.countIngredient(key(a)));
            assertEquals(15, host.power);
            host.time = 6L;
            engine.tick(Collections.singletonList(machine));
            if (mode == RecipeFlow.RS_OUT_PULSE) {
                assertEquals(0, host.power, "pulse ends after a few ticks");
            } else {
                assertEquals(15, host.power, "hold stays on while the task runs");
            }
            // Deliver the output to the result port; collecting it clears hold and finishes.
            machine.tick();
            host.addItem(0, stack(out, 1));
            machine.outputs.clear();
            engine.tick(Collections.singletonList(machine));
            for (int guard = 0; guard < 10 && !engine.isFinished(); guard++) {
                engine.tick(Collections.singletonList(machine));
            }
            assertEquals(ProcessingEngine.Status.DONE, engine.status());
            assertEquals(0, host.power);
            assertEquals(1L, store.count(key(out)));
        }
    }

    @Test
    void resultPortCollectsItemsByproductsAndFluidOutputs() {
        Item a = item("flow_result_a");
        Item out = item("flow_result_out");
        Item extra = item("flow_result_extra");
        Fluid fluidOut = new Fluid("scc_flow_result_fluid");
        FluidNames.nameOf(fluidOut);
        FluidKey fluidOutKey = FluidKey.of(fluidOut, null);
        RecipeFlow flow = flow(
            Collections.singletonList(new RecipeFlow.Route(RecipeFlow.TARGET_MACHINE, -1, 0)),
            Collections.<Integer>emptyList(),
            0,
            false,
            0,
            1,
            0,
            0,
            0,
            0,
            0);
        TaughtRecipe recipe = new TaughtRecipe(
            "result",
            "test:press",
            key(out),
            1,
            Collections.singletonList(new RecipeIngredient(key(a), 1, false)),
            Collections.<RecipeFluid>emptyList(),
            Collections.singletonList(new RecipeByproduct(key(extra), 1, RecipeByproduct.FULL_CHANCE)),
            Collections.singletonList(new RecipeFluid(fluidOutKey, 250)),
            false).withFlow(flow);
        TestStore store = new TestStore().put(a, 1);
        TestFluidStore fluidStore = new TestFluidStore();
        FakeHost host = new FakeHost(1);
        FakeMachine machine = new FakeMachine("result", "test:press").attach(recipe, 0);
        machine.extraOutputKey = key(extra);
        machine.extraOutputCount = 1;
        ProcessingEngine engine = engine(store, fluidStore, host);
        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(machine));
        assertEquals(1, machine.countIngredient(key(a)));
        machine.tick();
        // Outputs are moved by the machine into the linked result port instead of its own output.
        machine.outputs.clear();
        machine.outputFluids.clear();
        host.addItem(0, stack(out, 1));
        host.addItem(0, stack(extra, 1));
        host.addFluid(0, fluidOutKey, 250L);
        engine.tick(Collections.singletonList(machine));
        for (int guard = 0; guard < 10 && !engine.isFinished(); guard++) {
            engine.tick(Collections.singletonList(machine));
        }
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(1L, store.count(key(out)));
        assertEquals(1L, store.count(key(extra)));
        assertEquals(250L, fluidStore.getAmount(fluidOutKey));
        assertTrue(host.items.get(0)
            .isEmpty());
        assertTrue(host.fluids.get(0)
            .isEmpty());
    }

    @Test
    void batchOptionLimitsPreparedRunsAndCycleSpacesTheNextBatch() {
        Item a = item("flow_batch_a");
        Item out = item("flow_batch_out");
        RecipeFlow batchFlow = flow(
            Collections.singletonList(new RecipeFlow.Route(RecipeFlow.TARGET_MACHINE, -1, 0)),
            Collections.<Integer>emptyList(),
            0,
            false,
            0,
            0,
            0,
            0,
            0,
            2,
            0);
        TaughtRecipe batchRecipe = new TaughtRecipe(
            "batch",
            "test:press",
            key(out),
            1,
            Collections.singletonList(new RecipeIngredient(key(a), 1, false))).withFlow(batchFlow);
        TestStore store = new TestStore().put(a, 4);
        FakeHost host = new FakeHost(0);
        FakeMachine machine = new FakeMachine("batch", "test:press").attach(batchRecipe, 0);
        ProcessingEngine engine = engine(store, new TestFluidStore(), host);
        assertTrue(engine.start(batchRecipe, 4));
        engine.tick(Collections.singletonList(machine));
        assertEquals(2, machine.countIngredient(key(a)), "batch option loads two runs at once");
        assertEquals(2L, store.count(key(a)));

        RecipeFlow cycleFlow = flow(
            Collections.singletonList(new RecipeFlow.Route(RecipeFlow.TARGET_MACHINE, -1, 0)),
            Collections.<Integer>emptyList(),
            0,
            false,
            0,
            0,
            0,
            0,
            0,
            0,
            20);
        TaughtRecipe cycleRecipe = new TaughtRecipe(
            "cycle",
            "test:press",
            key(out),
            1,
            Collections.singletonList(new RecipeIngredient(key(a), 1, false))).withFlow(cycleFlow);
        TestStore cycleStore = new TestStore().put(a, 2);
        FakeHost cycleHost = new FakeHost(0);
        FakeMachine cycleMachine = new FakeMachine("cycle", "test:press").attach(cycleRecipe, 0);
        ProcessingEngine cycleEngine = engine(cycleStore, new TestFluidStore(), cycleHost);
        assertTrue(cycleEngine.start(cycleRecipe, 2));
        cycleEngine.tick(Collections.singletonList(cycleMachine));
        cycleMachine.tick();
        cycleEngine.tick(Collections.singletonList(cycleMachine));
        for (int guard = 0; guard < 10 && cycleEngine.status() != ProcessingEngine.Status.WAITING_FLOW; guard++) {
            cycleMachine.tick();
            cycleEngine.tick(Collections.singletonList(cycleMachine));
        }
        assertEquals(ProcessingEngine.Status.WAITING_FLOW, cycleEngine.status());
        assertEquals(1L, cycleStore.count(key(a)), "cycle delays the next run");
        cycleHost.time = 20L;
        for (int guard = 0; guard < 20 && !cycleEngine.isFinished(); guard++) {
            cycleMachine.tick();
            cycleEngine.tick(Collections.singletonList(cycleMachine));
        }
        assertEquals(ProcessingEngine.Status.DONE, cycleEngine.status());
        assertEquals(2L, cycleStore.count(key(out)));
        assertEquals(0L, cycleStore.count(key(a)));
    }

}
