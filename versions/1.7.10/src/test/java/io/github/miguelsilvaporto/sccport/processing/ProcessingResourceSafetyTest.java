package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.Test;

import gregtech.test.FakeMultiTile;
import gregtech.test.FakeMultiTile.FakeBus;
import gregtech.test.FakeMultiTile.FakeHatch;
import gregtech.test.TestMultiTarget;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;

/** Items, fluids and machine state stay conserved through full storage, breaks and reloads. */
class ProcessingResourceSafetyTest {

    private static FluidedRecipe recipe(Item out, Item in, Fluid water, Fluid steam) {
        return new FluidedRecipe(out, in, water, steam);
    }

    private static final class FluidedRecipe {

        final TaughtRecipe value;

        FluidedRecipe(Item out, Item in, Fluid water, Fluid steam) {
            value = new TaughtRecipe(
                "safety-recipe",
                "test:any_machine",
                key(out),
                1,
                Collections.singletonList(new RecipeIngredient(key(in), 1, false)),
                Collections.singletonList(new RecipeFluid(FluidKey.of(water, null), 500)),
                null,
                Collections.singletonList(new RecipeFluid(FluidKey.of(steam, null), 600)),
                false);
        }
    }

    private static Fluid newFluid(String name) {
        Fluid fluid = new Fluid(name);
        FluidNames.nameOf(fluid);
        return fluid;
    }

    private static final class LimitedStore implements ItemStore, FluidStore {

        final ProcessingTestSupport.TestStore items = new ProcessingTestSupport.TestStore();
        final ProcessingTestSupport.TestFluidStore fluids = new ProcessingTestSupport.TestFluidStore();
        boolean acceptItems = true;
        boolean acceptFluids = true;

        @Override
        public Map<ItemKey, Long> list() {
            return items.list();
        }

        @Override
        public long count(ItemKey key) {
            return items.count(key);
        }

        @Override
        public ItemStack insert(ItemStack input, boolean simulate) {
            if (!acceptItems) {
                return input;
            }
            return items.insert(input, simulate);
        }

        @Override
        public ItemStack extract(ItemKey key, int amount, boolean simulate) {
            return items.extract(key, amount, simulate);
        }

        @Override
        public long getAmount(FluidKey fluid) {
            return fluids.getAmount(fluid);
        }

        @Override
        public long drain(FluidKey fluid, long amount, boolean simulate) {
            return fluids.drain(fluid, amount, simulate);
        }

        @Override
        public long fill(FluidKey fluid, long amount, boolean simulate) {
            if (!acceptFluids) {
                return 0L;
            }
            return fluids.fill(fluid, amount, simulate);
        }
    }

    @Test
    void fullOutputHoldsPendingItemsAndFluidsThroughReloadWithoutLossOrDuplication() {
        Item ingot = item("safe_ingot");
        Item plate = item("safe_plate");
        Fluid water = newFluid("scc_safe_water");
        Fluid steam = newFluid("scc_safe_steam");
        FluidKey waterKey = FluidKey.of(water, null);
        FluidKey steamKey = FluidKey.of(steam, null);
        TaughtRecipe recipe = recipe(plate, ingot, water, steam).value;

        LimitedStore store = new LimitedStore();
        store.items.put(ingot, 1);
        store.fluids.put(waterKey, 500);
        store.acceptItems = false;
        store.acceptFluids = false;
        ProcessingEngine engine = new ProcessingEngine(store);
        engine.setFluidStore(store);
        ProcessingTestSupport.FakeMachine machine = new ProcessingTestSupport.FakeMachine(
            "safe-machine",
            "test:any_machine");
        machine.attach(recipe, 0);

        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(machine));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status());
        machine.tick();
        engine.tick(Collections.singletonList(machine));
        assertEquals(ProcessingEngine.Status.STORAGE_FULL, engine.status());
        assertEquals(
            1L,
            engine.pendingItems()
                .get(key(plate))
                .longValue());
        assertEquals(
            600L,
            engine.pendingFluidItems()
                .get(steamKey)
                .longValue());
        assertEquals(0L, store.count(key(plate)));
        assertEquals(0L, store.getAmount(steamKey));
        assertEquals(0L, engine.runsDone());

        NBTTagCompound saved = engine.writeToNBT();
        store.acceptItems = true;
        store.acceptFluids = true;
        ProcessingEngine reloaded = new ProcessingEngine(store);
        reloaded.setFluidStore(store);
        reloaded.readFromNBT(saved);
        assertEquals(
            1L,
            reloaded.pendingItems()
                .get(key(plate))
                .longValue());
        assertEquals(
            600L,
            reloaded.pendingFluidItems()
                .get(steamKey)
                .longValue());
        ProcessingTestSupport.FakeMachine reborn = new ProcessingTestSupport.FakeMachine(
            "safe-machine",
            "test:any_machine");
        reloaded.tick(Collections.singletonList(reborn));
        assertEquals(ProcessingEngine.Status.DONE, reloaded.status());
        assertEquals(1L, reloaded.runsDone());
        assertEquals(1L, store.count(key(plate)));
        assertEquals(0L, store.count(key(ingot)));
        assertEquals(600L, store.getAmount(steamKey));
        assertEquals(0L, store.getAmount(waterKey));
        assertTrue(
            reloaded.pendingItems()
                .isEmpty());
        assertTrue(
            reloaded.pendingFluidItems()
                .isEmpty());
        assertTrue(reborn.inputs.isEmpty());
        assertTrue(reborn.fluids.isEmpty());
        assertTrue(reborn.outputFluids.isEmpty());
    }

    @Test
    void brokenFormedMultiblockPausesAndResumesWithConservation() {
        FakeMultiTile tile = readyMultiblock();
        MachineTarget target = TestMultiTarget.wrap(tile, "safe-multi");
        assertNotNull(target);
        FakeBus inputBus = (FakeBus) tile.meta.mInputBusses.get(0);
        FakeHatch inputHatch = (FakeHatch) tile.meta.mInputHatches.get(0);
        Item ingot = item("salvage_ingot");
        Item plate = item("salvage_plate");
        Item circuit = item("integrated_circuit_salvage");
        Fluid water = newFluid("scc_salvage_water");
        Fluid steam = newFluid("scc_salvage_steam");
        FluidKey waterKey = FluidKey.of(water, null);
        TaughtRecipe recipe = fluidRecipe(plate, ingot, circuit, water, steam);
        ProcessingTestSupport.TestStore store = new ProcessingTestSupport.TestStore();
        store.put(ingot, 2);
        store.put(circuit, 1);
        ProcessingTestSupport.TestFluidStore fluids = new ProcessingTestSupport.TestFluidStore();
        fluids.put(waterKey, 1000);
        ProcessingEngine engine = new ProcessingEngine(store);
        engine.setFluidStore(fluids);

        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status());
        ItemStack salvageGhost = inputBus.getStackInSlot(inputBus.getCircuitSlot());
        assertNotNull(salvageGhost);
        assertEquals(0, salvageGhost.stackSize, "the recipe circuit is a free ghost, not a stored item");
        assertEquals(key(circuit), ItemKey.of(salvageGhost));
        assertEquals(1L, store.count(key(circuit)), "the stored circuit item stays in storage");
        assertEquals(Integer.valueOf(500), Integer.valueOf(inputHatch.fluid.amount));
        assertEquals(1, countBus(inputBus, ingot));

        // Breaking the formed structure pauses the order without losing loaded inputs or ghost.
        tile.meta.mMachine = false;
        engine.tick(Collections.singletonList(target));
        assertTrue(engine.isActive(), "a broken structure pauses instead of failing the order");
        assertEquals(ProcessingEngine.Status.WAITING_STALLED, engine.status());
        assertTrue(
            engine.message()
                .toLowerCase()
                .contains("not_formed"));
        assertEquals(1L, store.count(key(ingot)));
        assertEquals(1L, store.count(key(circuit)));
        assertEquals(0L, store.count(key(plate)));
        assertEquals(500L, fluids.getAmount(waterKey), "the loaded water stays in the hatch while paused");
        assertEquals(0L, fluids.getAmount(FluidKey.of(steam, null)));
        assertEquals(1, countBus(inputBus, ingot));
        assertEquals(Integer.valueOf(500), Integer.valueOf(inputHatch.fluid.amount));

        // Repaired machine consumes the loaded inputs and produces the outputs; exact conservation.
        FakeBus outputBus = (FakeBus) tile.meta.mOutputBusses.get(0);
        FakeHatch outputHatch = (FakeHatch) tile.meta.mOutputHatches.get(0);
        tile.meta.mMachine = true;
        inputBus.setInventorySlotContents(0, null);
        inputHatch.fluid = null;
        outputBus.setInventorySlotContents(0, stack(plate, 1));
        outputHatch.setTankFluid(steam, 600);
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.DONE, engine.status(), engine.message());
        assertEquals(1L, store.count(key(ingot)), "the consumed ingot became the plate, no duplication");
        assertEquals(1L, store.count(key(circuit)), "stored circuit is untouched");
        assertEquals(1L, store.count(key(plate)));
        assertEquals(500L, fluids.getAmount(waterKey), "only the unloaded half of the water remains");
        assertEquals(600L, fluids.getAmount(FluidKey.of(steam, null)));
        assertNull(inputBus.getStackInSlot(0));
        assertNull(inputBus.getStackInSlot(inputBus.getCircuitSlot()));
        assertNull(inputHatch.fluid);
        assertNull(outputBus.getStackInSlot(0));
        assertNull(outputHatch.fluid);
        assertTrue(
            engine.pendingItems()
                .isEmpty());
        assertTrue(
            engine.pendingFluidItems()
                .isEmpty());
        assertEquals(12345L, tile.meta.storedEu);
    }

    @Test
    void brokenControllerDoesNotTakeItemsOutOfStillExistingBuses() {
        FakeMultiTile tile = readyMultiblock();
        MachineTarget target = TestMultiTarget.wrap(tile, "broken-controller");
        assertNotNull(target);
        FakeBus inputBus = (FakeBus) tile.meta.mInputBusses.get(0);
        FakeHatch inputHatch = (FakeHatch) tile.meta.mInputHatches.get(0);
        Item ingot = item("broken_ingot");
        Item plate = item("broken_plate");
        Fluid water = newFluid("scc_broken_water");
        Fluid steam = newFluid("scc_broken_steam");
        FluidKey waterKey = FluidKey.of(water, null);
        TaughtRecipe recipe = fluidRecipe(plate, ingot, null, water, steam);
        ProcessingTestSupport.TestStore store = new ProcessingTestSupport.TestStore();
        store.put(ingot, 1);
        ProcessingTestSupport.TestFluidStore fluids = new ProcessingTestSupport.TestFluidStore();
        fluids.put(waterKey, 500);
        ProcessingEngine engine = new ProcessingEngine(store);
        engine.setFluidStore(fluids);
        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status());
        assertEquals(1, countBus(inputBus, ingot));
        assertEquals(Integer.valueOf(500), Integer.valueOf(inputHatch.fluid.amount));

        tile.invalidate();
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.FAILED_MACHINE_GONE, engine.status());
        assertEquals(0L, store.count(key(ingot)), "controller break leaves the remaining bus/hatch contents there");
        assertEquals(1, countBus(inputBus, ingot), "the item is still in the world, not duplicated");
        assertEquals(Integer.valueOf(500), Integer.valueOf(inputHatch.fluid.amount));
        assertTrue(
            engine.pendingItems()
                .isEmpty());
        assertTrue(
            engine.pendingFluidItems()
                .isEmpty());
    }

    @Test
    void unloadedChunkReloadResumesMultiblockWorkWithExactConservation() {
        FakeMultiTile tile = readyMultiblock();
        MachineTarget firstTarget = TestMultiTarget.wrap(tile, "reload-multi");
        FakeBus inputBus = (FakeBus) tile.meta.mInputBusses.get(0);
        FakeBus outputBus = (FakeBus) tile.meta.mOutputBusses.get(0);
        FakeHatch inputHatch = (FakeHatch) tile.meta.mInputHatches.get(0);
        FakeHatch outputHatch = (FakeHatch) tile.meta.mOutputHatches.get(0);
        Item ingot = item("reload_ingot");
        Item plate = item("reload_plate");
        Item circuit = item("integrated_circuit_reload");
        Fluid water = newFluid("scc_reload_water");
        Fluid steam = newFluid("scc_reload_steam");
        FluidKey waterKey = FluidKey.of(water, null);
        FluidKey steamKey = FluidKey.of(steam, null);
        TaughtRecipe recipe = fluidRecipe(plate, ingot, circuit, water, steam);
        ProcessingTestSupport.TestStore store = new ProcessingTestSupport.TestStore();
        store.put(ingot, 1);
        store.put(circuit, 1);
        ProcessingTestSupport.TestFluidStore fluids = new ProcessingTestSupport.TestFluidStore();
        fluids.put(waterKey, 500);
        ProcessingEngine engine = new ProcessingEngine(store);
        engine.setFluidStore(fluids);
        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(firstTarget));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status());
        assertEquals(1, countBus(inputBus, ingot));
        ItemStack reloadGhost = inputBus.getStackInSlot(inputBus.getCircuitSlot());
        assertNotNull(reloadGhost);
        assertEquals(0, reloadGhost.stackSize);
        assertEquals(key(circuit), ItemKey.of(reloadGhost));
        assertEquals(1L, store.count(key(circuit)));
        assertEquals(Integer.valueOf(500), Integer.valueOf(inputHatch.fluid.amount));

        NBTTagCompound saved = engine.writeToNBT();
        ProcessingEngine reloaded = new ProcessingEngine(store);
        reloaded.setFluidStore(fluids);
        reloaded.readFromNBT(saved);
        MachineTarget secondTarget = TestMultiTarget.wrap(tile, "reload-multi");
        reloaded.tick(Collections.singletonList(secondTarget));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, reloaded.status());
        assertEquals(1, countBus(inputBus, ingot));

        // The machine finishes while the chunk was reloaded: outputs arrive in the buses/hatches.
        inputBus.setInventorySlotContents(0, null);
        inputHatch.fluid = null;
        outputBus.setInventorySlotContents(0, stack(plate, 1));
        outputHatch.setTankFluid(steam, 600);
        reloaded.tick(Collections.singletonList(secondTarget));
        assertEquals(ProcessingEngine.Status.DONE, reloaded.status());
        assertEquals(1L, store.count(key(plate)));
        assertEquals(1L, store.count(key(circuit)), "the ghost did not consume the stored circuit item");
        assertEquals(600L, fluids.getAmount(steamKey));
        assertEquals(0L, fluids.getAmount(waterKey));
        assertNull(inputBus.getStackInSlot(inputBus.getCircuitSlot()), "the previous ghost selection is restored");
        assertNull(inputBus.getStackInSlot(0));
        assertNull(inputHatch.fluid);
        assertNull(outputBus.getStackInSlot(0));
        assertNull(outputHatch.fluid);
        assertTrue(
            reloaded.pendingItems()
                .isEmpty());
        assertTrue(
            reloaded.pendingFluidItems()
                .isEmpty());
    }

    private static FakeMultiTile readyMultiblock() {
        FakeMultiTile tile = new FakeMultiTile();
        tile.meta.mInputBusses.add(new FakeBus(2));
        tile.meta.mOutputBusses.add(new FakeBus(2));
        tile.meta.mInputHatches.add(new FakeHatch(8000));
        tile.meta.mOutputHatches.add(new FakeHatch(8000));
        tile.meta.mEnergyHatches.add(new Object());
        return tile;
    }

    private static TaughtRecipe fluidRecipe(Item plate, Item ingot, Item circuit, Fluid water, Fluid steam) {
        java.util.List<RecipeIngredient> items = new java.util.ArrayList<RecipeIngredient>();
        items.add(new RecipeIngredient(key(ingot), 1, false));
        if (circuit != null) {
            items.add(new RecipeIngredient(key(circuit), 1, true));
        }
        return new TaughtRecipe(
            "safety-fluid",
            "gregtech:gt.recipe.chemical_reactor",
            key(plate),
            1,
            items,
            Collections.singletonList(new RecipeFluid(FluidKey.of(water, null), 500)),
            null,
            Collections.singletonList(new RecipeFluid(FluidKey.of(steam, null), 600)),
            false);
    }

    private static int countBus(FakeBus bus, Item item) {
        int count = 0;
        ItemKey wanted = key(item);
        for (int i = 0; i < bus.getSizeInventory(); i++) {
            ItemStack stack = bus.getStackInSlot(i);
            if (stack != null && wanted.matches(stack)) {
                count += stack.stackSize;
            }
        }
        return count;
    }

    @Test
    void pendingFluidReturnsCanBeFlushedToAdjacentTankWhenOwnStoreIsFull() {
        Item ingot = item("safe_break_ingot");
        Item plate = item("safe_break_plate");
        Fluid water = newFluid("scc_safe_break_water");
        Fluid steam = newFluid("scc_safe_break_steam");
        FluidKey steamKey = FluidKey.of(steam, null);
        TaughtRecipe recipe = recipe(plate, ingot, water, steam).value;

        LimitedStore store = new LimitedStore();
        store.items.put(ingot, 1);
        store.fluids.put(FluidKey.of(water, null), 500);
        store.acceptFluids = false; // network fluid store is full
        ProcessingEngine engine = new ProcessingEngine(store);
        engine.setFluidStore(store);
        ProcessingTestSupport.FakeMachine machine = new ProcessingTestSupport.FakeMachine(
            "safe-break-machine",
            "test:any_machine");
        machine.attach(recipe, 0);

        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(machine));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status());
        machine.tick();
        engine.tick(Collections.singletonList(machine));
        assertEquals(ProcessingEngine.Status.STORAGE_FULL, engine.status());
        assertEquals(
            600L,
            engine.pendingFluidItems()
                .get(steamKey)
                .longValue());
        assertTrue(
            engine.pendingItems()
                .isEmpty(),
            "item output was already accepted");

        // Simulate break: own network fluid store is still full, but an adjacent tank can take it.
        ProcessingTestSupport.TestFluidStore adjacentTank = new ProcessingTestSupport.TestFluidStore();
        engine.flushPendingFluidsTo(adjacentTank);

        assertTrue(
            engine.pendingFluidItems()
                .isEmpty(),
            "pending fluid must not stay lost in the engine");
        assertEquals(600L, adjacentTank.getAmount(steamKey), "all fluid must end up in the adjacent tank");
        assertEquals(0L, store.getAmount(steamKey), "the full network store must not receive a duplicate");
    }
}
