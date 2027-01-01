package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.FakeMachine;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.TestStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class FluidOnlyEngineTest {

    private static final FluidKey RUBBER = FluidKey.of(new Fluid("test_engine_rubber"), null);
    private static final FluidKey WATER = FluidKey.of(new Fluid("test_engine_water"), null);

    private static TaughtRecipe rubberRecipe(Item dust) {
        return new TaughtRecipe(
            "rubber",
            "test:chem",
            null,
            0,
            Collections.singletonList(RecipeIngredient.of(stack(dust, 1), 1)),
            null,
            null,
            Collections.singletonList(new RecipeFluid(RUBBER, 100)),
            false,
            null,
            null,
            -1,
            -1);
    }

    private static void advance(ProcessingEngine engine, FakeMachine machine) {
        engine.tick(Arrays.asList(machine));
    }

    @Test
    void fluidOnlyRecipeMakesFluidIntoTanksWithoutAnItemResult() {
        Item dust = item("fluid_engine_dust");
        TaughtRecipe recipe = rubberRecipe(dust);
        TestStore store = new TestStore().put(dust, 1);
        CappedFluidStore fluids = new CappedFluidStore(10000L);
        FakeMachine machine = new FakeMachine("m", "test:chem").attach(recipe, 3);
        ProcessingEngine engine = new ProcessingEngine(store);
        engine.setFluidStore(fluids);

        assertTrue(engine.start(recipe, 100L));
        for (int i = 0; i < 20 && !engine.isFinished(); i++) {
            advance(engine, machine);
            if (engine.status() == ProcessingEngine.Status.WAITING_OUTPUT) {
                machine.tick();
            }
        }

        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertTrue(engine.isFinished());
        assertEquals(100L, fluids.getAmount(RUBBER));
        assertEquals(0L, store.count(ItemKey.of(stack(dust, 1))));
        assertEquals(100L, engine.delivered());
        assertTrue(machine.outputFluids.isEmpty(), "the machine output tank must be empty after collection");
        assertTrue(machine.fluids.isEmpty(), "the machine input tank must be empty after the run");
    }

    @Test
    void whenTankNetworkHasNoRoomTheEngineWaitsAndThenDeliversWithoutLoss() {
        Item dust = item("fluid_engine_full_dust");
        TaughtRecipe recipe = rubberRecipe(dust);
        TestStore store = new TestStore().put(dust, 1);
        CappedFluidStore fluids = new CappedFluidStore(50L);
        FakeMachine machine = new FakeMachine("m", "test:chem").attach(recipe, 1);
        ProcessingEngine engine = new ProcessingEngine(store);
        engine.setFluidStore(fluids);

        assertTrue(engine.start(recipe, 100L));
        for (int i = 0; i < 10 && engine.status() != ProcessingEngine.Status.STORAGE_FULL; i++) {
            advance(engine, machine);
            if (engine.status() == ProcessingEngine.Status.WAITING_OUTPUT) {
                machine.tick();
            }
        }

        assertEquals(ProcessingEngine.Status.STORAGE_FULL, engine.status());
        assertFalse(
            engine.message()
                .isEmpty(),
            "the order says why it is waiting");
        assertEquals(50L, fluids.getAmount(RUBBER));
        assertEquals(
            Long.valueOf(50L),
            engine.pendingFluidItems()
                .get(RUBBER));
        assertFalse(engine.isFinished());

        engine.tick(Arrays.asList(machine));
        assertEquals(ProcessingEngine.Status.STORAGE_FULL, engine.status());
        assertEquals(50L, fluids.getAmount(RUBBER));

        fluids.capacity = 1000L;
        engine.tick(Arrays.asList(machine));
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(100L, fluids.getAmount(RUBBER));
        assertTrue(
            engine.pendingFluidItems()
                .isEmpty());
    }

    @Test
    void restartInTheMiddleKeepsPendingFluidAndDoesNotDoubleIt() {
        Item dust = item("fluid_engine_restart_dust");
        TaughtRecipe recipe = rubberRecipe(dust);
        TestStore store = new TestStore().put(dust, 1);
        CappedFluidStore fluids = new CappedFluidStore(40L);
        FakeMachine machine = new FakeMachine("m", "test:chem").attach(recipe, 1);
        ProcessingEngine engine = new ProcessingEngine(store);
        engine.setFluidStore(fluids);

        assertTrue(engine.start(recipe, 100L));
        for (int i = 0; i < 10 && engine.status() != ProcessingEngine.Status.STORAGE_FULL; i++) {
            advance(engine, machine);
            if (engine.status() == ProcessingEngine.Status.WAITING_OUTPUT) {
                machine.tick();
            }
        }
        assertEquals(ProcessingEngine.Status.STORAGE_FULL, engine.status());
        NBTTagCompound saved = engine.writeToNBT();

        fluids.capacity = 1000L;
        ProcessingEngine restored = new ProcessingEngine(store);
        restored.setFluidStore(fluids);
        restored.readFromNBT(saved);
        for (int i = 0; i < 5 && !restored.isFinished(); i++) {
            restored.tick(Arrays.asList(machine));
        }

        assertEquals(ProcessingEngine.Status.DONE, restored.status());
        assertEquals(100L, fluids.getAmount(RUBBER));
        assertTrue(
            restored.pendingFluidItems()
                .isEmpty());
    }

    @Test
    void cancelWhileWaitingForFluidTankRoomReturnsEverythingOnce() {
        Item dust = item("fluid_engine_cancel_dust");
        TaughtRecipe recipe = rubberRecipe(dust);
        TestStore store = new TestStore().put(dust, 1);
        CappedFluidStore fluids = new CappedFluidStore(0L);
        FakeMachine machine = new FakeMachine("m", "test:chem").attach(recipe, 1);
        ProcessingEngine engine = new ProcessingEngine(store);
        engine.setFluidStore(fluids);

        assertTrue(engine.start(recipe, 100L));
        for (int i = 0; i < 10 && engine.status() != ProcessingEngine.Status.STORAGE_FULL; i++) {
            advance(engine, machine);
            if (engine.status() == ProcessingEngine.Status.WAITING_OUTPUT) {
                machine.tick();
            }
        }
        assertEquals(ProcessingEngine.Status.STORAGE_FULL, engine.status());
        assertTrue(engine.cancel());
        fluids.capacity = 1000L;
        for (int i = 0; i < 10 && engine.isActive(); i++) {
            advance(engine, machine);
        }

        assertEquals(ProcessingEngine.Status.CANCELLED, engine.status());
        assertFalse(engine.isActive());
        assertEquals(100L, fluids.getAmount(RUBBER));
        assertTrue(
            engine.pendingFluidItems()
                .isEmpty());
    }

    @Test
    void fluidOnlyRecipeDoesNotFinishBeforeItsFluidIsProduced() {
        Item dust = item("fluid_engine_stalled_dust");
        TaughtRecipe recipe = rubberRecipe(dust);
        TestStore store = new TestStore().put(dust, 1);
        CappedFluidStore fluids = new CappedFluidStore(1000L);
        FakeMachine machine = new FakeMachine("m", "test:chem").attach(recipe, 1);
        machine.autoStart = false;
        ProcessingEngine engine = new ProcessingEngine(store);
        engine.setFluidStore(fluids);

        assertTrue(engine.start(recipe, 100L));
        for (int i = 0; i < 20 && !engine.isFinished(); i++) {
            advance(engine, machine);
            machine.tick();
        }

        assertFalse(
            engine.isFinished(),
            "a fluid-only run must wait for the machine, status=" + engine.status() + " message=" + engine.message());
        assertEquals(0L, fluids.getAmount(RUBBER));
        assertFalse(
            engine.pendingFluidItems()
                .containsKey(RUBBER));

        machine.autoStart = true;
        for (int i = 0; i < 20 && !engine.isFinished(); i++) {
            advance(engine, machine);
            if (engine.status() == ProcessingEngine.Status.WAITING_OUTPUT) {
                machine.tick();
            }
        }
        assertEquals(ProcessingEngine.Status.DONE, engine.status(), "message=" + engine.message());
        assertEquals(100L, fluids.getAmount(RUBBER));
        assertEquals(0L, store.count(ItemKey.of(stack(dust, 1))));
        assertEquals(0L, engine.delivered() - 100L);
    }

    @Test
    void foreignFluidBlocksAMachineRunUntilRemoved() {
        Item dust = item("fluid_engine_foreign_dust");
        TaughtRecipe recipe = rubberRecipe(dust);
        TestStore store = new TestStore().put(dust, 1);
        CappedFluidStore fluids = new CappedFluidStore(1000L);
        FakeMachine machine = new FakeMachine("m", "test:chem").attach(recipe, 1);
        machine.fluids.put(WATER, Integer.valueOf(50));
        ProcessingEngine engine = new ProcessingEngine(store);
        engine.setFluidStore(fluids);

        assertTrue(engine.start(recipe, 100L));
        advance(engine, machine);
        assertEquals(ProcessingEngine.Status.WAITING_FOREIGN, engine.status());
        assertTrue(
            engine.foreignReport()
                .contains("foreign")
                || !engine.foreignReport()
                    .isEmpty());
        assertEquals(
            1L,
            store.count(ItemKey.of(stack(dust, 1))),
            "nothing is consumed into a machine holding foreign fluid");
        assertEquals(
            50,
            machine.fluids.get(WATER)
                .intValue());

        machine.fluids.clear();
        for (int i = 0; i < 10 && !engine.isFinished(); i++) {
            advance(engine, machine);
            if (engine.status() == ProcessingEngine.Status.WAITING_OUTPUT) {
                machine.tick();
            }
        }
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(100L, fluids.getAmount(RUBBER));
        assertEquals(0L, store.count(ItemKey.of(stack(dust, 1))));
    }

    private static final class CappedFluidStore implements FluidStore {

        private final Map<FluidKey, Long> amounts = new LinkedHashMap<FluidKey, Long>();
        private long capacity;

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
            long taken = Math.min(have, amount);
            if (taken > 0L && !simulate) {
                long left = have - taken;
                if (left > 0L) {
                    amounts.put(fluid, Long.valueOf(left));
                } else {
                    amounts.remove(fluid);
                }
            }
            return taken;
        }

        @Override
        public long fill(FluidKey fluid, long amount, boolean simulate) {
            if (fluid == null || amount <= 0L) {
                return 0L;
            }
            long total = 0L;
            for (Long value : amounts.values()) {
                total += value == null ? 0L : value.longValue();
            }
            long accepted = Math.max(0L, Math.min(amount, capacity - total));
            if (accepted > 0L && !simulate) {
                amounts.put(fluid, Long.valueOf(getAmount(fluid) + accepted));
            }
            return accepted;
        }
    }
}
