package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.Test;

import gregtech.test.FakeHatchless.FakeMTEBrickedBlastFurnace;
import gregtech.test.FakeHatchless.FakeMTECokeOven;
import gregtech.test.FakeHatchless.FakeTileBlastFurnace;
import gregtech.test.FakeHatchless.FakeTileCokeOven;
import gregtech.test.FakeMultiTile;
import gregtech.test.FakeMultiTile.FakeBus;
import gregtech.test.FakeMultiTile.FakeHatch;
import gregtech.test.FakeMultiTile.FakeRecipeMap;
import gregtech.test.TestMultiTarget;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;

/** Engine behavior of structured multiblocks, all input modes, pre-checks, HUD data and faults. */
class MultiblockEngineTest {

    private static final String TYPE = "gregtech:gt.recipe.chemical_reactor";
    private static final String ASSEMBLY_TYPE = "gregtech:gt.recipe.fakeAssemblylineProcess";

    private static Fluid newFluid(String name) {
        Fluid fluid = new Fluid(name);
        FluidNames.nameOf(fluid);
        return fluid;
    }

    private static FluidKey fkey(Fluid fluid) {
        return FluidKey.of(fluid, null);
    }

    private static TaughtRecipe recipe(String id, String type, Item out, int outCount,
        List<RecipeIngredient> ingredients, List<RecipeFluid> fluidIn, List<RecipeFluid> fluidOut, ItemKey circuit,
        ItemKey special, int eut, int specialValue) {
        return new TaughtRecipe(
            id,
            type,
            key(out),
            outCount,
            ingredients,
            fluidIn,
            null,
            fluidOut,
            false,
            circuit,
            special,
            eut,
            -1,
            specialValue);
    }

    private static TaughtRecipe itemRecipe(String id, Item out, int outCount, Item in, int inCount) {
        return recipe(
            id,
            TYPE,
            out,
            outCount,
            Collections.singletonList(new RecipeIngredient(key(in), inCount, false)),
            null,
            null,
            null,
            null,
            -1,
            0);
    }

    private static TaughtRecipe toolRecipe(String id, Item out, Item in, Item tool) {
        return recipe(
            id,
            TYPE,
            out,
            1,
            Arrays.asList(new RecipeIngredient(key(in), 1, false), RecipeIngredient.tool(key(tool))),
            null,
            null,
            null,
            null,
            -1,
            0);
    }

    private static TaughtRecipe fluidRecipe(String id, Item out, Item in, Fluid water, int waterAmount, Fluid steam,
        int steamAmount) {
        return recipe(
            id,
            TYPE,
            out,
            1,
            Collections.singletonList(new RecipeIngredient(key(in), 1, false)),
            Collections.singletonList(new RecipeFluid(fkey(water), waterAmount)),
            Collections.singletonList(new RecipeFluid(fkey(steam), steamAmount)),
            null,
            null,
            -1,
            0);
    }

    private static TaughtRecipe fluidOnlyRecipe(String id, Item out, Fluid water, int waterAmount, Fluid steam,
        int steamAmount) {
        return recipe(
            id,
            TYPE,
            out,
            1,
            Collections.<RecipeIngredient>emptyList(),
            Arrays.asList(new RecipeFluid(fkey(water), waterAmount), new RecipeFluid(fkey(steam), steamAmount)),
            Collections.singletonList(new RecipeFluid(fkey(steam), steamAmount)),
            null,
            null,
            -1,
            0);
    }

    private static final class Fixture {

        final FakeMultiTile tile = new FakeMultiTile();
        final List<FakeBus> inputBuses = new ArrayList<FakeBus>();
        final List<FakeBus> outputBuses = new ArrayList<FakeBus>();
        final List<FakeHatch> inputHatches = new ArrayList<FakeHatch>();
        final List<FakeHatch> outputHatches = new ArrayList<FakeHatch>();

        Fixture() {
            tile.meta.mEnergyHatches.add(new Object());
        }

        Fixture input(FakeBus bus) {
            inputBuses.add(bus);
            tile.meta.mInputBusses.add(bus);
            bus.watchers.add(tile.meta);
            return this;
        }

        Fixture output(FakeBus bus) {
            outputBuses.add(bus);
            tile.meta.mOutputBusses.add(bus);
            bus.watchers.add(tile.meta);
            return this;
        }

        Fixture inputHatch(FakeHatch hatch) {
            inputHatches.add(hatch);
            tile.meta.mInputHatches.add(hatch);
            hatch.watchers.add(tile.meta);
            return this;
        }

        Fixture outputHatch(FakeHatch hatch) {
            outputHatches.add(hatch);
            tile.meta.mOutputHatches.add(hatch);
            hatch.watchers.add(tile.meta);
            return this;
        }

        FakeBus input() {
            return inputBuses.get(0);
        }

        FakeBus output() {
            return outputBuses.get(0);
        }

        Fixture energy() {
            tile.meta.mEnergyHatches.add(new Object());
            return this;
        }

        TestMultiTarget wrap(String id) {
            return TestMultiTarget.wrap(tile, id);
        }

        Standard standard() {
            input(new FakeBus(3));
            output(new FakeBus(2));
            inputHatch(new FakeHatch(8000));
            outputHatch(new FakeHatch(8000));
            return new Standard(this);
        }
    }

    private static final class Standard {

        final Fixture fixture;

        Standard(Fixture fixture) {
            this.fixture = fixture;
        }

        FakeMultiTile tile() {
            return fixture.tile;
        }

        FakeBus input() {
            return fixture.input();
        }

        FakeBus output() {
            return fixture.output();
        }

        FakeHatch inputHatch() {
            return fixture.inputHatches.get(0);
        }

        FakeHatch outputHatch() {
            return fixture.outputHatches.get(0);
        }

        TestMultiTarget wrap(String id) {
            return fixture.wrap(id);
        }
    }

    private static Standard standard() {
        return new Fixture().standard();
    }

    private static int countIn(IInventory inventory, ItemKey key) {
        int count = 0;
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack != null && stack.stackSize > 0 && key.matches(stack)) {
                count += stack.stackSize;
            }
        }
        return count;
    }

    private static int countNonZero(IInventory inventory) {
        int count = 0;
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack != null && stack.stackSize > 0) {
                count += stack.stackSize;
            }
        }
        return count;
    }

    private static void clearNormalBus(FakeBus bus) {
        for (int slot = 0; slot < bus.getSizeInventory(); slot++) {
            if (slot == bus.getCircuitSlot()) {
                continue;
            }
            bus.setInventorySlotContents(slot, null);
        }
    }

    private static long totalItems(ProcessingTestSupport.TestStore store, FakeMultiTile tile) {
        long total = store.total();
        for (Object bus : tile.meta.mInputBusses) {
            total += countNonZero((IInventory) bus);
        }
        for (Object bus : tile.meta.mOutputBusses) {
            total += countNonZero((IInventory) bus);
        }
        total += countNonZero(tile.meta);
        return total;
    }

    private static long totalFluid(ProcessingTestSupport.TestFluidStore fluids, FakeMultiTile tile) {
        long total = fluids.total();
        for (Object hatch : tile.meta.mInputHatches) {
            FakeHatch h = (FakeHatch) hatch;
            if (h.fluid != null) {
                total += h.fluid.amount;
            }
        }
        for (Object hatch : tile.meta.mOutputHatches) {
            FakeHatch h = (FakeHatch) hatch;
            if (h.fluid != null) {
                total += h.fluid.amount;
            }
        }
        return total;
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
            return acceptItems ? items.insert(input, simulate) : input;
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
    void normalRoundPlacesToolsFirstInOneBusAndCancelReturnsEveryItem() {
        Standard s = standard();
        Item ingot = item("normal_ingot");
        Item plate = item("normal_plate");
        Item shape = item("Shape_Normal_Plate");
        TaughtRecipe recipe = toolRecipe("normal-bus", plate, ingot, shape);
        ProcessingTestSupport.TestStore store = new ProcessingTestSupport.TestStore();
        store.put(ingot, 1);
        store.put(shape, 1);
        TestMultiTarget target = s.wrap("normal-multi");
        ProcessingEngine engine = new ProcessingEngine(store);
        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status(), engine.message());
        assertEquals(
            key(shape),
            ItemKey.of(
                s.input()
                    .getStackInSlot(0)));
        assertEquals(
            key(ingot),
            ItemKey.of(
                s.input()
                    .getStackInSlot(1)));
        assertEquals(0L, store.count(key(shape)));
        assertEquals(0L, store.count(key(ingot)));
        assertTrue(engine.cancel());
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.CANCELLED, engine.status(), engine.message());
        assertEquals(1L, store.count(key(shape)));
        assertEquals(1L, store.count(key(ingot)));
        assertTrue(countNonZero(s.input()) == 0, "cancelling takes tools and inputs back out of the bus");
        assertTrue(
            engine.pendingItems()
                .isEmpty());
    }

    @Test
    void compressedInputBusIsNotAUsableInputBus() {
        Fixture f = new Fixture();
        FakeMultiTile.FakeHatchInputBusCompressed compressed = new FakeMultiTile.FakeHatchInputBusCompressed(2);
        f.input(compressed)
            .output(new FakeBus(2));
        Item ingot = item("compressed_ingot");
        Item plate = item("compressed_plate");
        TaughtRecipe recipe = itemRecipe("compressed", plate, 1, ingot, 1);
        TestMultiTarget target = f.wrap("compressed-bus");
        String refusal = target.refusal(recipe);
        assertNotNull(refusal);
        assertTrue(refusal.contains("no_input_bus_only_me"), refusal);
        assertTrue(
            target.structure()
                .usableInputBusses()
                .isEmpty());
        ProcessingTestSupport.TestStore store = new ProcessingTestSupport.TestStore();
        store.put(ingot, 1);
        ProcessingEngine engine = new ProcessingEngine(store);
        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.FAILED_IMPOSSIBLE, engine.status(), engine.message());
        assertEquals(1L, store.count(key(ingot)));
        assertEquals(0, countNonZero(compressed));
    }

    @Test
    void toolInAnotherBusIsBorrowedWithoutADuplicateOrStall() {
        for (boolean copyInStorage : new boolean[] { false, true }) {
            Fixture f = new Fixture();
            FakeBus bus1 = new FakeBus(2);
            FakeBus bus2 = new FakeBus(2);
            f.input(bus1)
                .input(bus2)
                .output(new FakeBus(2));
            Item ingot = item("other_tool_ingot");
            Item plate = item("other_tool_plate");
            Item tool = item("Shape_Other_Bus");
            bus2.setInventorySlotContents(0, stack(tool, 1));
            bus2.blockedKey = key(ingot);
            TaughtRecipe recipe = toolRecipe("other-bus-" + copyInStorage, plate, ingot, tool);
            ProcessingTestSupport.TestStore store = new ProcessingTestSupport.TestStore();
            store.put(ingot, 1);
            if (copyInStorage) {
                store.put(tool, 1);
            }
            TestMultiTarget target = f.wrap("other-bus-tool-" + copyInStorage);
            ProcessingEngine engine = new ProcessingEngine(store);
            assertTrue(engine.start(recipe, 1));
            engine.tick(Collections.singletonList(target));
            assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status(), engine.message());
            assertEquals(1, countIn(bus1, key(ingot)));
            assertEquals(1, countIn(bus2, key(tool)));
            assertEquals(copyInStorage ? 1L : 0L, store.count(key(tool)), "no second tool copy is taken");

            bus1.setInventorySlotContents(0, null);
            f.output()
                .setInventorySlotContents(0, stack(plate, 1));
            engine.tick(Collections.singletonList(target));
            assertEquals(ProcessingEngine.Status.DONE, engine.status(), engine.message());
            assertEquals(1L, store.count(key(plate)));
            assertEquals(1, countIn(bus2, key(tool)));
            assertEquals(copyInStorage ? 1L : 0L, store.count(key(tool)));
        }
    }

    @Test
    void toolInAnotherBusIsRefusedCleanlyWithInputSeparation() {
        Fixture f = new Fixture();
        FakeBus bus1 = new FakeBus(2);
        FakeBus bus2 = new FakeBus(2);
        f.input(bus1)
            .input(bus2)
            .output(new FakeBus(2));
        f.tile.meta.inputSeparation = true;
        Item ingot = item("separated_tool_ingot");
        Item plate = item("separated_tool_plate");
        Item tool = item("Shape_Separated_Bus");
        bus2.setInventorySlotContents(0, stack(tool, 1));
        bus2.blockedKey = key(ingot);
        TaughtRecipe recipe = toolRecipe("separated-tool", plate, ingot, tool);
        ProcessingTestSupport.TestStore store = new ProcessingTestSupport.TestStore();
        store.put(ingot, 1);
        store.put(tool, 1);
        TestMultiTarget target = f.wrap("separated-tool-target");
        String refusal = target.refusal(recipe);
        assertNotNull(refusal);
        assertTrue(refusal.contains("tool_other_bus"), refusal);
        ProcessingEngine engine = new ProcessingEngine(store);
        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.FAILED_IMPOSSIBLE, engine.status(), engine.message());
        assertEquals(1L, store.count(key(ingot)));
        assertEquals(1L, store.count(key(tool)));
        assertEquals(0, countNonZero(bus1));
        assertEquals(1, countIn(bus2, key(tool)));
    }

    @Test
    void placementFailureRollsBackEveryExtractedItemAndFluid() {
        Standard s = standard();
        Item a = item("rollback_a");
        Item b = item("rollback_b");
        Item plate = item("rollback_plate");
        TaughtRecipe recipe = recipe(
            "rollback-items",
            TYPE,
            plate,
            1,
            Arrays.asList(new RecipeIngredient(key(a), 1, false), new RecipeIngredient(key(b), 1, false)),
            null,
            null,
            null,
            null,
            -1,
            0);
        ProcessingTestSupport.TestStore store = new ProcessingTestSupport.TestStore();
        store.put(a, 1);
        store.put(b, 1);
        TestMultiTarget target = s.wrap("rollback-target");
        target.afterPlan = new Runnable() {

            @Override
            public void run() {
                s.input().blockedKey = key(b);
            }
        };
        ProcessingEngine engine = new ProcessingEngine(store);
        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(target));
        assertTrue(engine.isActive());
        assertTrue(
            engine.message()
                .contains("no_input_bus_room"),
            engine.message());
        assertEquals(1L, store.count(key(a)));
        assertEquals(1L, store.count(key(b)));
        assertEquals(0, countNonZero(s.input()));
        assertTrue(
            engine.pendingItems()
                .isEmpty());

        // Same guarantee for the second fluid hatch failing during real placement.
        Fixture f = new Fixture();
        f.input(new FakeBus(2))
            .output(new FakeBus(2))
            .inputHatch(new FakeHatch(8000))
            .inputHatch(new FakeHatch(8000))
            .outputHatch(new FakeHatch(8000));
        Fluid water = newFluid("rollback_water");
        Fluid steam = newFluid("rollback_steam");
        Item feed = item("rollback_feed");
        Item out = item("rollback_out");
        TaughtRecipe twoFluids = recipe(
            "rollback-fluids",
            TYPE,
            out,
            1,
            Collections.singletonList(new RecipeIngredient(key(feed), 1, false)),
            Arrays.asList(new RecipeFluid(fkey(water), 500), new RecipeFluid(fkey(steam), 500)),
            null,
            null,
            null,
            -1,
            0);
        ProcessingTestSupport.TestStore items2 = new ProcessingTestSupport.TestStore();
        items2.put(feed, 1);
        ProcessingTestSupport.TestFluidStore fluids = new ProcessingTestSupport.TestFluidStore();
        fluids.put(fkey(water), 500);
        fluids.put(fkey(steam), 500);
        TestMultiTarget target2 = f.wrap("rollback-fluid-target");
        target2.afterPlan = new Runnable() {

            @Override
            public void run() {
                f.inputHatches.get(1).failRealFill = true;
            }
        };
        ProcessingEngine engine2 = new ProcessingEngine(items2);
        engine2.setFluidStore(fluids);
        assertTrue(engine2.start(twoFluids, 1));
        engine2.tick(Collections.singletonList(target2));
        assertTrue(engine2.isActive());
        assertTrue(
            engine2.message()
                .contains("input_hatch_full"),
            engine2.message());
        assertEquals(1L, items2.count(key(feed)));
        assertEquals(500L, fluids.getAmount(fkey(water)));
        assertEquals(500L, fluids.getAmount(fkey(steam)));
        assertEquals(0, countNonZero(f.inputBuses.get(0)));
        assertNull(f.inputHatches.get(0).fluid);
        assertNull(f.inputHatches.get(1).fluid);
        assertTrue(
            engine2.pendingItems()
                .isEmpty());
        assertTrue(
            engine2.pendingFluidItems()
                .isEmpty());
    }

    @Test
    void multipleInputHatchesAreDistinctAndMissingOrFullHatchesRefuseBeforeTaking() {
        Fixture f = new Fixture();
        f.input(new FakeBus(2))
            .output(new FakeBus(2))
            .inputHatch(new FakeHatch(500))
            .outputHatch(new FakeHatch(8000));
        Fluid water = newFluid("hatch_water");
        Fluid steam = newFluid("hatch_steam");
        Item out = item("hatch_out");
        TaughtRecipe twoInputs = fluidOnlyRecipe("two-inputs", out, water, 500, steam, 500);
        TestMultiTarget target = f.wrap("hatch-target");
        String refusal = target.refusal(twoInputs);
        assertNotNull(refusal);
        assertTrue(refusal.contains("input_hatch_missing"), refusal);
        ProcessingTestSupport.TestFluidStore fluids = new ProcessingTestSupport.TestFluidStore();
        fluids.put(fkey(water), 500);
        fluids.put(fkey(steam), 500);
        ProcessingEngine engine = new ProcessingEngine(new ProcessingTestSupport.TestStore());
        engine.setFluidStore(fluids);
        assertTrue(engine.start(twoInputs, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.FAILED_IMPOSSIBLE, engine.status());
        assertTrue(
            engine.message()
                .contains("input_hatch_missing"),
            engine.message());
        assertEquals(500L, fluids.getAmount(fkey(water)));
        assertEquals(500L, fluids.getAmount(fkey(steam)));

        // A single hatch can hold neither two fluids nor a full one.
        Fixture one = new Fixture();
        one.input(new FakeBus(2))
            .output(new FakeBus(2))
            .inputHatch(new FakeHatch(500))
            .outputHatch(new FakeHatch(8000));
        one.inputHatches.get(0)
            .setTankFluid(water, 500);
        TestMultiTarget fullTarget = one.wrap("hatch-full");
        TaughtRecipe waterOnly = recipe(
            "water-only",
            TYPE,
            out,
            1,
            Collections.<RecipeIngredient>emptyList(),
            Collections.singletonList(new RecipeFluid(fkey(water), 500)),
            null,
            null,
            null,
            -1,
            0);
        String full = fullTarget.refusal(waterOnly);
        assertNotNull(full);
        assertTrue(full.contains("input_hatch_full"), full);
        // Fresh two hatches receive water and steam in separate hatches and cancel restores both.
        Fixture two = new Fixture();
        two.input(new FakeBus(2))
            .output(new FakeBus(2))
            .inputHatch(new FakeHatch(8000))
            .inputHatch(new FakeHatch(8000))
            .outputHatch(new FakeHatch(8000));
        ProcessingTestSupport.TestFluidStore store2 = new ProcessingTestSupport.TestFluidStore();
        store2.put(fkey(water), 500);
        store2.put(fkey(steam), 500);
        TestMultiTarget twoTarget = two.wrap("two-hatches");
        ProcessingEngine engine2 = new ProcessingEngine(new ProcessingTestSupport.TestStore());
        engine2.setFluidStore(store2);
        assertTrue(engine2.start(twoInputs, 1));
        engine2.tick(Collections.singletonList(twoTarget));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine2.status(), engine2.message());
        assertEquals(fkey(water), FluidKey.of(two.inputHatches.get(0).fluid));
        assertEquals(Integer.valueOf(500), Integer.valueOf(two.inputHatches.get(0).fluid.amount));
        assertEquals(fkey(steam), FluidKey.of(two.inputHatches.get(1).fluid));
        assertEquals(Integer.valueOf(500), Integer.valueOf(two.inputHatches.get(1).fluid.amount));
        assertTrue(engine2.cancel());
        engine2.tick(Collections.singletonList(twoTarget));
        assertEquals(ProcessingEngine.Status.CANCELLED, engine2.status(), engine2.message());
        assertEquals(500L, store2.getAmount(fkey(water)));
        assertEquals(500L, store2.getAmount(fkey(steam)));
        assertNull(two.inputHatches.get(0).fluid);
        assertNull(two.inputHatches.get(1).fluid);
    }

    @Test
    void allOutputBusesAndHatchesCollectMainByproductsAndFluidsWithFilteredAndCombinedRoom() {
        Fixture f = new Fixture();
        f.input(new FakeBus(2))
            .output(new FakeBus(2, false))
            .output(new FakeBus(2, false))
            .inputHatch(new FakeHatch(8000))
            .outputHatch(new FakeHatch(8000))
            .outputHatch(new FakeHatch(8000));
        Fluid other = newFluid("output_other");
        Fluid steam = newFluid("output_steam");
        Item ingot = item("out_ingot");
        Item plate = item("out_plate");
        Item slag = item("out_slag");
        f.outputBuses.get(0).filterStack = stack(plate, 1);
        f.outputHatches.get(0).lockedFluid = fkey(other);
        Fluid water = newFluid("output_water");
        TaughtRecipe recipe = new TaughtRecipe(
            "outputs-all",
            TYPE,
            key(plate),
            2,
            Collections.singletonList(new RecipeIngredient(key(ingot), 1, false)),
            Collections.singletonList(new RecipeFluid(fkey(water), 500)),
            Collections.singletonList(new RecipeByproduct(key(slag), 1, 5000)),
            Collections.singletonList(new RecipeFluid(fkey(steam), 600)),
            false);
        ProcessingTestSupport.TestStore store = new ProcessingTestSupport.TestStore();
        store.put(ingot, 1);
        ProcessingTestSupport.TestFluidStore fluids = new ProcessingTestSupport.TestFluidStore();
        fluids.put(fkey(water), 500);
        TestMultiTarget target = f.wrap("outputs-target");
        assertNull(target.refusal(recipe));
        ProcessingEngine engine = new ProcessingEngine(store);
        engine.setFluidStore(fluids);
        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status(), engine.message());
        // Simulate GregTech: consume inputs, emit outputs into the two buses and the accepting hatch.
        clearNormalBus(f.input());
        f.inputHatches.get(0).fluid = null;
        f.outputBuses.get(0)
            .setInventorySlotContents(0, stack(plate, 2));
        f.outputBuses.get(1)
            .setInventorySlotContents(0, stack(slag, 1));
        f.outputHatches.get(1)
            .setTankFluid(steam, 600);
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.DONE, engine.status(), engine.message());
        assertEquals(2L, store.count(key(plate)));
        assertEquals(1L, store.count(key(slag)));
        assertEquals(600L, fluids.getAmount(fkey(steam)));
        assertEquals(0L, fluids.getAmount(fkey(water)));
        assertTrue(
            engine.pendingItems()
                .isEmpty());
        assertTrue(
            engine.pendingFluidItems()
                .isEmpty());

        // Full output buses are refused before anything moves.
        Fixture full = new Fixture();
        full.input(new FakeBus(2))
            .output(new FakeBus(2, false))
            .output(new FakeBus(2, false));
        FakeBus fill = full.outputBuses.get(0);
        for (int slot = 0; slot < fill.getSizeInventory(); slot++) {
            fill.setInventorySlotContents(slot, stack(item("output_filler"), 64));
        }
        Item filler = item("output_filler2");
        FakeBus fill2 = full.outputBuses.get(1);
        for (int slot = 0; slot < fill2.getSizeInventory(); slot++) {
            fill2.setInventorySlotContents(slot, stack(filler, 64));
        }
        TaughtRecipe plateOnly = itemRecipe("output-full", plate, 1, ingot, 1);
        TestMultiTarget fullTarget = full.wrap("full-target");
        String refused = fullTarget.refusal(plateOnly);
        assertNotNull(refused);
        assertTrue(refused.contains("output_bus_full_for"), refused);

        // Combined room across two empty output buses: 63 in one bus + 1 in the other fits 2.
        Fixture combined = new Fixture();
        combined.input(new FakeBus(2))
            .inputHatch(new FakeHatch(8000))
            .output(new FakeBus(3, false))
            .output(new FakeBus(2, false))
            .outputHatch(new FakeHatch(8000));
        FakeBus first = combined.outputBuses.get(0);
        first.setInventorySlotContents(0, stack(plate, 63));
        for (int slot = 1; slot < first.getSizeInventory(); slot++) {
            first.setInventorySlotContents(slot, stack(item("combined_filler"), 64));
        }
        TestMultiTarget combinedTarget = combined.wrap("combined-target");
        assertNull(combinedTarget.refusal(recipe));
        StructuredTarget.RoundPlan plan = combinedTarget.planStructured(recipe, 1, false, Collections.emptySet());
        assertNull(plan.refusal);
        assertEquals(1, plan.runs);

        // ME and void output buses are ignored and reported as unusable, not fed.
        Fixture unusable = new Fixture();
        unusable.input(new FakeBus(2));
        FakeOutputBusME me = new FakeOutputBusME(2);
        unusable.output(me);
        TestMultiTarget meTarget = unusable.wrap("me-output");
        String meRefusal = meTarget.refusal(plateOnly);
        assertNotNull(meRefusal);
        assertTrue(meRefusal.contains("no_output_bus"), meRefusal);

        Fixture voided = new Fixture();
        voided.input(new FakeBus(2));
        FakeVoidOutputBus voidBus = new FakeVoidOutputBus(2);
        voided.output(voidBus);
        TestMultiTarget voidTarget = voided.wrap("void-output");
        String voidRefusal = voidTarget.refusal(plateOnly);
        assertNotNull(voidRefusal);
        assertTrue(voidRefusal.contains("no_output_bus"), voidRefusal);
    }

    private static final class FakeOutputBusME extends FakeBus {

        FakeOutputBusME(int normalSlots) {
            super(normalSlots);
        }
    }

    private static final class FakeVoidOutputBus extends FakeBus {

        FakeVoidOutputBus(int normalSlots) {
            super(normalSlots);
        }
    }

    @Test
    void fullNetworkWaitsForStorageAndReturnsMultiblockOutputsLater() {
        Standard s = standard();
        Item ingot = item("net_ingot");
        Item plate = item("net_plate");
        Fluid water = newFluid("net_water");
        Fluid steam = newFluid("net_steam");
        TaughtRecipe recipe = fluidRecipe("net-recipe", plate, ingot, water, 500, steam, 600);
        LimitedStore store = new LimitedStore();
        store.items.put(ingot, 1);
        store.fluids.put(fkey(water), 500);
        TestMultiTarget target = s.wrap("net-target");
        ProcessingEngine engine = new ProcessingEngine(store);
        engine.setFluidStore(store);
        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status(), engine.message());
        clearNormalBus(s.input());
        s.inputHatch().fluid = null;
        s.output()
            .setInventorySlotContents(0, stack(plate, 1));
        s.outputHatch()
            .setTankFluid(steam, 600);
        store.acceptItems = false;
        store.acceptFluids = false;
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.STORAGE_FULL, engine.status());
        assertEquals(0L, store.count(key(plate)));
        assertEquals(0L, store.getAmount(fkey(steam)));
        assertEquals(
            1L,
            engine.pendingItems()
                .get(key(plate))
                .longValue());
        assertEquals(
            600L,
            engine.pendingFluidItems()
                .get(fkey(steam))
                .longValue());
        store.acceptItems = true;
        store.acceptFluids = true;
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.DONE, engine.status(), engine.message());
        assertEquals(1L, store.count(key(plate)));
        assertEquals(600L, store.getAmount(fkey(steam)));
        assertTrue(
            engine.pendingItems()
                .isEmpty());
        assertTrue(
            engine.pendingFluidItems()
                .isEmpty());
    }

    private static final class FakeDataAccessHatch {

        public final List<TaughtRecipe> recipes = new ArrayList<TaughtRecipe>();

        public List<TaughtRecipe> getAssemblyLineRecipes() {
            return recipes;
        }
    }

    @Test
    void orderedAssemblyLineKeepsSlotOrderDuplicatesAlternativesAndChecksTheHeldRecipe() {
        Fixture f = new Fixture();
        for (int i = 0; i < 4; i++) {
            f.input(new FakeBus(2));
        }
        f.output(new FakeBus(2))
            .inputHatch(new FakeHatch(8000))
            .inputHatch(new FakeHatch(8000));
        FakeRecipeMap map = new FakeRecipeMap("gt.recipe.fakeAssemblylineProcess");
        Item a = item("al_a");
        Item b = item("al_b");
        Item plate = item("al_plate");
        Fluid water = newFluid("al_water");
        Fluid steam = newFluid("al_steam");
        TaughtRecipe recipe = new TaughtRecipe(
            "assembly-order",
            ASSEMBLY_TYPE,
            key(plate),
            1,
            Arrays.asList(
                new RecipeIngredient(key(a), 3, false),
                new RecipeIngredient(key(b), 2, false),
                new RecipeIngredient(key(a), 7, false)),
            Arrays.asList(new RecipeFluid(fkey(water), 500), new RecipeFluid(fkey(steam), 500)),
            null,
            null,
            false);
        TestMultiTarget target = TestMultiTarget.wrap(f.tile, "assembly", ASSEMBLY_TYPE, map);
        target.heldRecipes = Collections.singletonList(recipe);
        ProcessingTestSupport.TestStore store = new ProcessingTestSupport.TestStore();
        store.put(a, 10);
        store.put(b, 2);
        ProcessingTestSupport.TestFluidStore fluids = new ProcessingTestSupport.TestFluidStore();
        fluids.put(fkey(water), 500);
        fluids.put(fkey(steam), 500);
        ProcessingEngine engine = new ProcessingEngine(store);
        engine.setFluidStore(fluids);
        assertNull(target.refusal(recipe));
        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status(), engine.message());
        assertEquals(3, countIn(f.inputBuses.get(0), key(a)));
        assertEquals(2, countIn(f.inputBuses.get(1), key(b)));
        assertEquals(7, countIn(f.inputBuses.get(2), key(a)));
        assertEquals(0, countNonZero(f.inputBuses.get(3)));
        assertEquals(fkey(water), FluidKey.of(f.inputHatches.get(0).fluid));
        assertEquals(fkey(steam), FluidKey.of(f.inputHatches.get(1).fluid));
        assertTrue(engine.cancel());
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.CANCELLED, engine.status(), engine.message());
        assertEquals(10L, store.count(key(a)));
        assertEquals(2L, store.count(key(b)));
        assertEquals(500L, fluids.getAmount(fkey(water)));
        assertEquals(500L, fluids.getAmount(fkey(steam)));
        for (FakeBus bus : f.inputBuses) {
            assertEquals(0, countNonZero(bus));
        }
        assertNull(f.inputHatches.get(0).fluid);
        assertNull(f.inputHatches.get(1).fluid);

        // Wrong held recipe order is refused without moving anything.
        Fixture wrongFixture = new Fixture();
        for (int i = 0; i < 4; i++) {
            wrongFixture.input(new FakeBus(2));
        }
        wrongFixture.output(new FakeBus(2))
            .inputHatch(new FakeHatch(8000))
            .inputHatch(new FakeHatch(8000));
        TestMultiTarget wrongTarget = TestMultiTarget.wrap(wrongFixture.tile, "assembly-wrong", ASSEMBLY_TYPE, map);
        TaughtRecipe reordered = new TaughtRecipe(
            "assembly-wrong",
            ASSEMBLY_TYPE,
            key(plate),
            1,
            Arrays.asList(
                new RecipeIngredient(key(b), 2, false),
                new RecipeIngredient(key(a), 3, false),
                new RecipeIngredient(key(a), 7, false)),
            Arrays.asList(new RecipeFluid(fkey(water), 500), new RecipeFluid(fkey(steam), 500)),
            null,
            null,
            false);
        wrongTarget.heldRecipes = Collections.singletonList(recipe);
        String wrongRefusal = wrongTarget.refusal(reordered);
        assertNotNull(wrongRefusal);
        assertTrue(wrongRefusal.contains("recipe_not_held"), wrongRefusal);
        wrongTarget.heldRecipes = Collections.emptyList();
        assertTrue(
            wrongTarget.refusal(recipe)
                .contains("data_stick_missing"));

        // A data access hatch holding the recipe is accepted when no data stick is present.
        Fixture hatchFixture = new Fixture();
        for (int i = 0; i < 4; i++) {
            hatchFixture.input(new FakeBus(2));
        }
        hatchFixture.output(new FakeBus(2))
            .inputHatch(new FakeHatch(8000))
            .inputHatch(new FakeHatch(8000));
        FakeDataAccessHatch dataHatch = new FakeDataAccessHatch();
        dataHatch.recipes.add(recipe);
        hatchFixture.tile.meta.mDataAccessHatches.add(dataHatch);
        TestMultiTarget hatchTarget = TestMultiTarget.wrap(hatchFixture.tile, "assembly-data", ASSEMBLY_TYPE, map);
        assertNull(hatchTarget.refusal(recipe));
        ProcessingTestSupport.TestStore hatchStore = new ProcessingTestSupport.TestStore();
        hatchStore.put(a, 10);
        hatchStore.put(b, 2);
        ProcessingTestSupport.TestFluidStore hatchFluids = new ProcessingTestSupport.TestFluidStore();
        hatchFluids.put(fkey(water), 500);
        hatchFluids.put(fkey(steam), 500);
        ProcessingEngine hatchEngine = new ProcessingEngine(hatchStore);
        hatchEngine.setFluidStore(hatchFluids);
        assertTrue(hatchEngine.start(recipe, 1));
        hatchEngine.tick(Collections.singletonList(hatchTarget));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, hatchEngine.status(), hatchEngine.message());
        assertEquals(3, countIn(hatchFixture.inputBuses.get(0), key(a)));
        assertEquals(7, countIn(hatchFixture.inputBuses.get(2), key(a)));

        // Alternatives carry their own counts; storage only has the alternative.
        Fixture altFixture = new Fixture();
        altFixture.input(new FakeBus(2))
            .input(new FakeBus(2))
            .output(new FakeBus(2));
        Item alt = item("al_alt");
        TaughtRecipe altRecipe = new TaughtRecipe(
            "assembly-alt",
            ASSEMBLY_TYPE,
            key(plate),
            1,
            Arrays.asList(
                new RecipeIngredient(
                    key(a),
                    2,
                    false,
                    Collections.singletonList(new RecipeIngredient(key(alt), 5, false))),
                new RecipeIngredient(key(b), 1, false)),
            null,
            null,
            null,
            false);
        TestMultiTarget altTarget = TestMultiTarget.wrap(altFixture.tile, "assembly-alt-target", ASSEMBLY_TYPE, map);
        altTarget.heldRecipes = Collections.singletonList(altRecipe);
        ProcessingTestSupport.TestStore altStore = new ProcessingTestSupport.TestStore();
        altStore.put(alt, 5);
        altStore.put(b, 1);
        ProcessingEngine altEngine = new ProcessingEngine(altStore);
        assertTrue(altEngine.start(altRecipe, 1));
        altEngine.tick(Collections.singletonList(altTarget));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, altEngine.status(), altEngine.message());
        assertEquals(5, countIn(altFixture.inputBuses.get(0), key(alt)));
        assertEquals(0, countIn(altFixture.inputBuses.get(0), key(a)));
        assertEquals(1, countIn(altFixture.inputBuses.get(1), key(b)));
    }

    @Test
    void hatchlessMachinesUseControllerSlotsTanksAndRailcraftFuel() {
        Item iron = item("hl_iron");
        Item steel = item("hl_steel");
        Item coal = item("hl_coal");
        Item coke = item("hl_coke");
        Fluid creosote = newFluid("hl_creosote");
        FluidKey creosoteKey = fkey(creosote);

        // GT bricked blast furnace: input 0-2, output 3-5.
        FakeMTEBrickedBlastFurnace bricked = new FakeMTEBrickedBlastFurnace();
        MachineTarget brickedTarget = MachineTargets.wrap(bricked, "bricked", "gregtech:gt.blockmachines");
        assertTrue(brickedTarget instanceof HatchlessMultiblockTarget);
        TaughtRecipe smelt = recipe(
            "bricked-smelt",
            "gregtech:gt.recipe.blastfurnace",
            steel,
            1,
            Collections.singletonList(new RecipeIngredient(key(iron), 2, false)),
            null,
            null,
            null,
            null,
            -1,
            0);
        ProcessingTestSupport.TestStore brickStore = new ProcessingTestSupport.TestStore();
        brickStore.put(iron, 2);
        ProcessingEngine brickEngine = new ProcessingEngine(brickStore);
        assertTrue(brickEngine.start(smelt, 1));
        brickEngine.tick(Collections.singletonList(brickedTarget));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, brickEngine.status(), brickEngine.message());
        assertEquals(2, countIn(bricked.entity, key(iron)));
        bricked.entity.setInventorySlotContents(0, null);
        bricked.entity.setInventorySlotContents(3, stack(steel, 1));
        brickEngine.tick(Collections.singletonList(brickedTarget));
        assertEquals(ProcessingEngine.Status.DONE, brickEngine.status(), brickEngine.message());
        assertEquals(1L, brickStore.count(key(steel)));
        // Cancel while inputs sit in the controller slots returns them exactly once.
        brickStore.put(iron, 2);
        ProcessingEngine brickCancel = new ProcessingEngine(brickStore);
        assertTrue(brickCancel.start(smelt, 1));
        brickCancel.tick(Collections.singletonList(brickedTarget));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, brickCancel.status(), brickCancel.message());
        assertEquals(2, countIn(bricked.entity, key(iron)));
        assertTrue(brickCancel.cancel());
        brickCancel.tick(Collections.singletonList(brickedTarget));
        assertEquals(ProcessingEngine.Status.CANCELLED, brickCancel.status(), brickCancel.message());
        assertEquals(2L, brickStore.count(key(iron)));
        assertEquals(0, countIn(bricked.entity, key(iron)));
        bricked.mMachine = false;
        assertTrue(
            brickedTarget.refusal(smelt)
                .contains("not_formed"));
        bricked.mMachine = true;
        TaughtRecipe withTool = recipe(
            "bricked-tool",
            "gregtech:gt.recipe.blastfurnace",
            steel,
            1,
            Arrays.asList(new RecipeIngredient(key(iron), 1, false), RecipeIngredient.tool(key(item("hl_shape")))),
            null,
            null,
            null,
            null,
            -1,
            0);
        assertTrue(
            brickedTarget.refusal(withTool)
                .contains("hatchless_tools"));

        // GT coke oven: slot 0 input, slot 1 output, fluid output tank.
        FakeMTECokeOven gtOven = new FakeMTECokeOven();
        MachineTarget gtOvenTarget = MachineTargets.wrap(gtOven, "gt-oven", "gregtech:gt.blockmachines");
        assertTrue(gtOvenTarget instanceof HatchlessMultiblockTarget);
        TaughtRecipe coking = recipe(
            "coking",
            "gregtech:gt.recipe.cokeoven",
            coke,
            1,
            Collections.singletonList(new RecipeIngredient(key(coal), 1, false)),
            null,
            Collections.singletonList(new RecipeFluid(creosoteKey, 100)),
            null,
            null,
            -1,
            0);
        ProcessingTestSupport.TestStore ovenStore = new ProcessingTestSupport.TestStore();
        ovenStore.put(coal, 1);
        ProcessingTestSupport.TestFluidStore ovenFluids = new ProcessingTestSupport.TestFluidStore();
        ProcessingEngine ovenEngine = new ProcessingEngine(ovenStore);
        ovenEngine.setFluidStore(ovenFluids);
        assertTrue(ovenEngine.start(coking, 1));
        ovenEngine.tick(Collections.singletonList(gtOvenTarget));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, ovenEngine.status(), ovenEngine.message());
        assertEquals(1, countIn(gtOven.entity, key(coal)));
        gtOven.entity.setInventorySlotContents(0, null);
        gtOven.entity.setInventorySlotContents(1, stack(coke, 1));
        gtOven.fluid = FakeMultiTile.testFluidStack(creosote, 100);
        ovenEngine.tick(Collections.singletonList(gtOvenTarget));
        assertEquals(ProcessingEngine.Status.DONE, ovenEngine.status(), ovenEngine.message());
        assertEquals(1L, ovenStore.count(key(coke)));
        assertEquals(100L, ovenFluids.getAmount(creosoteKey));
        assertNull(gtOven.fluid);

        // Railcraft coke oven uses the master inventory and its own fluid tank.
        FakeTileCokeOven rcOven = new FakeTileCokeOven();
        MachineTarget rcOvenTarget = MachineTargets.wrap(rcOven, "rc-oven", "railcraft:block.coke.oven");
        assertTrue(rcOvenTarget instanceof HatchlessMultiblockTarget);
        TaughtRecipe rcCoking = recipe(
            "rc-coking",
            "railcraft:coke_oven",
            coke,
            1,
            Collections.singletonList(new RecipeIngredient(key(coal), 1, false)),
            null,
            Collections.singletonList(new RecipeFluid(creosoteKey, 200)),
            null,
            null,
            -1,
            0);
        ProcessingTestSupport.TestStore rcStore = new ProcessingTestSupport.TestStore();
        rcStore.put(coal, 1);
        ProcessingTestSupport.TestFluidStore rcFluids = new ProcessingTestSupport.TestFluidStore();
        ProcessingEngine rcEngine = new ProcessingEngine(rcStore);
        rcEngine.setFluidStore(rcFluids);
        assertTrue(rcEngine.start(rcCoking, 1));
        rcEngine.tick(Collections.singletonList(rcOvenTarget));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, rcEngine.status(), rcEngine.message());
        rcOven.entity.setInventorySlotContents(0, null);
        rcOven.entity.setInventorySlotContents(1, stack(coke, 1));
        rcOven.fluid = FakeMultiTile.testFluidStack(creosote, 200);
        rcEngine.tick(Collections.singletonList(rcOvenTarget));
        assertEquals(ProcessingEngine.Status.DONE, rcEngine.status(), rcEngine.message());
        assertEquals(1L, rcStore.count(key(coke)));
        assertEquals(200L, rcFluids.getAmount(creosoteKey));
        assertNull(rcOven.fluid);
        rcOven.structureValid = false;
        assertTrue(
            rcOvenTarget.refusal(rcCoking)
                .contains("not_formed"));
        rcOven.structureValid = true;

        // Railcraft blast furnace: slot 0 input, slot 1 fuel, slot 2 output.
        FakeTileBlastFurnace rcFurnace = new FakeTileBlastFurnace();
        Item fuel = item("hl_fuel");
        rcFurnace.setFuelItem(fuel);
        MachineTarget rcFurnaceTarget = MachineTargets.wrap(rcFurnace, "rc-furnace", "railcraft:block.blast.furnace");
        assertTrue(rcFurnaceTarget instanceof HatchlessMultiblockTarget);
        assertTrue(rcFurnaceTarget.hasFuelSlot());
        assertTrue(rcFurnaceTarget.acceptsFuelItem(key(fuel)));
        assertFalse(rcFurnaceTarget.acceptsFuelItem(key(iron)));
        assertEquals(1, rcFurnaceTarget.insertFuelItem(key(fuel), 1));
        assertEquals(1, rcFurnaceTarget.countFuelItems());
        TaughtRecipe rcSmelt = recipe(
            "rc-smelt",
            "railcraft:blast_furnace",
            steel,
            1,
            Collections.singletonList(new RecipeIngredient(key(iron), 1, false)),
            null,
            null,
            null,
            null,
            -1,
            0);
        ProcessingTestSupport.TestStore furnaceStore = new ProcessingTestSupport.TestStore();
        furnaceStore.put(iron, 1);
        ProcessingEngine furnaceEngine = new ProcessingEngine(furnaceStore);
        assertTrue(furnaceEngine.start(rcSmelt, 1));
        furnaceEngine.tick(Collections.singletonList(rcFurnaceTarget));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, furnaceEngine.status(), furnaceEngine.message());
        assertEquals(1, countIn(rcFurnace.entity, key(iron)));
        rcFurnace.entity.setInventorySlotContents(0, null);
        rcFurnace.entity.setInventorySlotContents(2, stack(steel, 1));
        furnaceEngine.tick(Collections.singletonList(rcFurnaceTarget));
        assertEquals(ProcessingEngine.Status.DONE, furnaceEngine.status(), furnaceEngine.message());
        assertEquals(1L, furnaceStore.count(key(steel)));
    }

    @Test
    void normalModeRefusesWhenNoSingleInputBusFitsAllIngredients() {
        Fixture f = new Fixture();
        f.input(new FakeBus(1))
            .input(new FakeBus(1))
            .output(new FakeBus(2));
        Item a = item("nosplit_a");
        Item b = item("nosplit_b");
        Item out = item("nosplit_out");
        TaughtRecipe recipe = recipe(
            "nosplit",
            TYPE,
            out,
            1,
            Arrays.asList(new RecipeIngredient(key(a), 1, false), new RecipeIngredient(key(b), 1, false)),
            null,
            null,
            null,
            null,
            -1,
            0);
        TestMultiTarget target = f.wrap("nosplit-target");
        String refused = target.refusal(recipe);
        assertNotNull(refused);
        assertTrue(refused.contains("input_bus_full_for"), refused);
        ProcessingTestSupport.TestStore store = new ProcessingTestSupport.TestStore();
        store.put(a, 1);
        store.put(b, 1);
        ProcessingEngine engine = new ProcessingEngine(store);
        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.FAILED_IMPOSSIBLE, engine.status());
        assertEquals(1L, store.count(key(a)));
        assertEquals(1L, store.count(key(b)));
        assertEquals(0, countNonZero(f.inputBuses.get(0)));
        assertEquals(0, countNonZero(f.inputBuses.get(1)));
    }

    @Test
    void repeatParallelModeSwitchHeatCleanroomVoltagePowerAndExoticEnergy() {
        // Default is one run per round even when the machine reports parallel 3.
        Standard one = standard();
        one.tile().meta.parallel = 3;
        Item ingot = item("par_ingot");
        Item plate = item("par_plate");
        TaughtRecipe parRecipe = itemRecipe("parallel", plate, 1, ingot, 1);
        ProcessingTestSupport.TestStore oneStore = new ProcessingTestSupport.TestStore();
        oneStore.put(ingot, 3);
        TestMultiTarget oneTarget = one.wrap("par-one");
        ProcessingEngine oneEngine = new ProcessingEngine(oneStore);
        assertTrue(oneEngine.start(parRecipe, 3));
        oneEngine.tick(Collections.singletonList(oneTarget));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, oneEngine.status(), oneEngine.message());
        assertEquals(1, countIn(one.input(), key(ingot)));
        assertEquals(2L, oneStore.count(key(ingot)));

        // Unlocked the machine is filled up to its real parallel in one round.
        Standard rep = standard();
        rep.tile().meta.parallel = 3;
        ProcessingTestSupport.TestStore repStore = new ProcessingTestSupport.TestStore();
        repStore.put(ingot, 3);
        TestMultiTarget repTarget = rep.wrap("par-repeat");
        ProcessingEngine repEngine = new ProcessingEngine(repStore);
        ProcessingSettings repSettings = new ProcessingSettings();
        repSettings.setLockMode(ProcessingSettings.LockMode.OFF);
        repEngine.applySettings(repSettings);
        assertTrue(repEngine.start(parRecipe, 3));
        repEngine.tick(Collections.singletonList(repTarget));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, repEngine.status(), repEngine.message());
        assertEquals(3, countIn(rep.input(), key(ingot)));
        assertEquals(0L, repStore.count(key(ingot)));
        clearNormalBus(rep.input());
        rep.output()
            .setInventorySlotContents(0, stack(plate, 3));
        repEngine.tick(Collections.singletonList(repTarget));
        assertEquals(ProcessingEngine.Status.DONE, repEngine.status(), repEngine.message());
        assertEquals(3L, repStore.count(key(plate)));

        // Mode switch to the second recipe map and restore of the previous mode after the task.
        Standard mode = standard();
        FakeRecipeMap firstMap = new FakeRecipeMap();
        FakeRecipeMap secondMap = new FakeRecipeMap("gt.recipe.precise_assembler_2");
        mode.tile().meta.availableRecipeMaps.clear();
        mode.tile().meta.availableRecipeMaps.add(firstMap);
        mode.tile().meta.availableRecipeMaps.add(secondMap);
        mode.tile().meta.supportsMachineModeSwitch = true;
        mode.tile().meta.machineMode = 0;
        TaughtRecipe secondModeRecipe = new TaughtRecipe(
            "mode-recipe",
            "gregtech:" + secondMap.unlocalizedName,
            key(plate),
            1,
            Collections.singletonList(new RecipeIngredient(key(ingot), 1, false)));
        ProcessingTestSupport.TestStore modeStore = new ProcessingTestSupport.TestStore();
        modeStore.put(ingot, 1);
        TestMultiTarget modeTarget = TestMultiTarget
            .wrap(mode.tile(), "mode-target", secondModeRecipe.machineType(), firstMap);
        ProcessingEngine modeEngine = new ProcessingEngine(modeStore);
        assertNull(modeTarget.refusal(secondModeRecipe));
        assertTrue(modeEngine.start(secondModeRecipe, 1));
        modeEngine.tick(Collections.singletonList(modeTarget));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, modeEngine.status(), modeEngine.message());
        assertEquals(1, mode.tile().meta.machineMode, "the required machine mode is selected");
        clearNormalBus(mode.input());
        mode.output()
            .setInventorySlotContents(0, stack(plate, 1));
        modeEngine.tick(Collections.singletonList(modeTarget));
        assertEquals(ProcessingEngine.Status.DONE, modeEngine.status(), modeEngine.message());
        assertEquals(0, mode.tile().meta.machineMode, "the previous machine mode is restored");
        // Cancelling a switched-mode task also restores the previous mode and every item.
        modeStore.put(ingot, 1);
        ProcessingEngine cancelModeEngine = new ProcessingEngine(modeStore);
        assertTrue(cancelModeEngine.start(secondModeRecipe, 1));
        cancelModeEngine.tick(Collections.singletonList(modeTarget));
        assertEquals(1, mode.tile().meta.machineMode);
        assertTrue(cancelModeEngine.cancel());
        cancelModeEngine.tick(Collections.singletonList(modeTarget));
        assertEquals(ProcessingEngine.Status.CANCELLED, cancelModeEngine.status(), cancelModeEngine.message());
        assertEquals(0, mode.tile().meta.machineMode);
        assertEquals(1L, modeStore.count(key(ingot)));
        assertEquals(0, countNonZero(mode.input()));

        // A machine that cannot switch modes refuses with needs_mode.
        Standard locked = standard();
        locked.tile().meta.availableRecipeMaps.clear();
        locked.tile().meta.availableRecipeMaps.add(firstMap);
        locked.tile().meta.availableRecipeMaps.add(secondMap);
        locked.tile().meta.supportsMachineModeSwitch = false;
        TestMultiTarget lockedTarget = TestMultiTarget
            .wrap(locked.tile(), "mode-locked", secondModeRecipe.machineType(), firstMap);
        String modeRefusal = lockedTarget.refusal(secondModeRecipe);
        assertNotNull(modeRefusal);
        assertTrue(modeRefusal.contains("needs_mode"), modeRefusal);

        // Coil heat, cleanroom and voltage are checked before anything is taken.
        Standard heat = standard();
        heat.tile().meta.heatingCapacity = 1200;
        TaughtRecipe hotRecipe = recipe(
            "hot",
            TYPE,
            plate,
            1,
            Collections.singletonList(new RecipeIngredient(key(ingot), 1, false)),
            null,
            null,
            null,
            null,
            -1,
            1800);
        String hot = heat.wrap("hot-target")
            .refusal(hotRecipe);
        assertNotNull(hot);
        assertTrue(hot.contains("needs_heat"), hot);
        heat.tile().meta.heatingCapacity = 2000;
        assertNull(
            heat.wrap("hot-target")
                .refusal(hotRecipe));

        Standard clean = standard();
        clean.tile().meta.cleanroomReference = new FakeCleanroomReference(false, 100);
        TaughtRecipe cleanRecipe = recipe(
            "clean",
            TYPE,
            plate,
            1,
            Collections.singletonList(new RecipeIngredient(key(ingot), 1, false)),
            null,
            null,
            null,
            null,
            -1,
            -200);
        String dirty = clean.wrap("clean-target")
            .refusal(cleanRecipe);
        assertNotNull(dirty);
        assertTrue(dirty.contains("needs_cleanroom"), dirty);
        clean.tile().meta.cleanroomReference = new FakeCleanroomReference(true, 100);
        assertNull(
            clean.wrap("clean-target")
                .refusal(cleanRecipe));
        clean.tile().meta.cleanroomReference = new FakeCleanroomReference(true, 0);
        assertTrue(
            clean.wrap("clean-target")
                .refusal(cleanRecipe)
                .contains("needs_cleanroom"));

        Standard volt = standard();
        volt.tile().meta.maxInputVoltage = 512;
        volt.tile().meta.maxInputAmps = 2;
        volt.tile().meta.maxInputEu = 0;
        TaughtRecipe highVoltage = recipe(
            "volt",
            TYPE,
            plate,
            1,
            Collections.singletonList(new RecipeIngredient(key(ingot), 1, false)),
            null,
            null,
            null,
            null,
            2048,
            0);
        String low = volt.wrap("volt-target")
            .refusal(highVoltage);
        assertNotNull(low);
        assertTrue(low.contains("needs_voltage"), low);
        volt.tile().meta.maxInputEu = 4096;
        assertNull(
            volt.wrap("volt-target")
                .refusal(highVoltage));

        Standard power = standard();
        power.tile().meta.storedEu = 0;
        power.tile().meta.mProgresstime = 5;
        power.tile().meta.mMaxProgresstime = 20;
        TestMultiTarget powerTarget = power.wrap("power-target");
        assertTrue(
            powerTarget.stallReason(parRecipe)
                .contains("no_power"));
        power.tile().meta.storedEu = 500;
        assertNull(powerTarget.stallReason(parRecipe));
        // Exotic energy hatches count as energy hatches.
        Fixture exotic = new Fixture();
        exotic.tile.meta.mEnergyHatches.clear();
        exotic.input(new FakeBus(2))
            .output(new FakeBus(2));
        exotic.tile.meta.mExoticEnergyHatches.add(new Object());
        Standard exoticStandard = new Standard(exotic);
        assertNull(
            exoticStandard.wrap("exotic-target")
                .refusal(parRecipe));
    }

    public static final class FakeCleanroomReference {

        private final boolean valid;
        private final int cleanness;

        public FakeCleanroomReference(boolean valid, int cleanness) {
            this.valid = valid;
            this.cleanness = cleanness;
        }

        public FakeCleanroom getCleanroom() {
            return new FakeCleanroom(valid, cleanness);
        }
    }

    public static final class FakeCleanroom {

        private final boolean valid;
        private final int cleanness;

        FakeCleanroom(boolean valid, int cleanness) {
            this.valid = valid;
            this.cleanness = cleanness;
        }

        public boolean isValidCleanroom() {
            return valid;
        }

        public int getCleanness() {
            return cleanness;
        }
    }

    @Test
    void chunkUnloadPausesAndResumesOrCancelsWithoutLosingInputsAndNbtLedgerSurvivesRestart() {
        Fixture f = new Fixture();
        f.input(new FakeBus(2))
            .output(new FakeBus(2))
            .inputHatch(new FakeHatch(8000))
            .outputHatch(new FakeHatch(8000));
        FakeWorldMap world = FakeWorldMap.create();
        world.put(5, 6, 7, Blocks.stone, f.tile);
        Item ingot = item("chunk_ingot");
        Item plate = item("chunk_plate");
        TaughtRecipe recipe = itemRecipe("chunk", plate, 1, ingot, 1);
        ProcessingTestSupport.TestStore store = new ProcessingTestSupport.TestStore();
        store.put(ingot, 2);
        TestMultiTarget target = f.wrap("chunk-target");
        ProcessingEngine engine = new ProcessingEngine(store);
        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status(), engine.message());
        assertEquals(1, countIn(f.inputBuses.get(0), key(ingot)));
        assertEquals(1L, store.count(key(ingot)));
        world.unload(5, 6, 7);
        engine.tick(Collections.singletonList(target));
        assertTrue(engine.isActive());
        assertTrue(
            engine.message()
                .contains("chunk_unloaded"),
            engine.message());
        assertEquals(1, countIn(f.inputBuses.get(0), key(ingot)));
        assertEquals(1L, store.count(key(ingot)));
        // Cancel while the chunk is unloaded waits, then returns the loaded item after reload.
        assertTrue(engine.cancel());
        engine.tick(Collections.singletonList(target));
        assertTrue(engine.isActive(), "cancel must not lose the ledger while the chunk is unloaded");
        assertEquals(ProcessingEngine.Status.CANCELLING, engine.status());
        assertEquals(1, countIn(f.inputBuses.get(0), key(ingot)));
        world.load(5, 6, 7);
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.CANCELLED, engine.status(), engine.message());
        assertEquals(2L, store.count(key(ingot)));
        assertEquals(0, countNonZero(f.inputBuses.get(0)));

        // NBT ledger survives a restart mid-run; the machine finishes and conserves everything.
        ProcessingTestSupport.TestStore store2 = new ProcessingTestSupport.TestStore();
        store2.put(ingot, 1);
        ProcessingEngine first = new ProcessingEngine(store2);
        assertTrue(first.start(recipe, 1));
        first.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, first.status());
        NBTTagCompound saved = first.writeToNBT();
        ProcessingEngine reloaded = new ProcessingEngine(store2);
        reloaded.readFromNBT(saved);
        TestMultiTarget reborn = f.wrap("chunk-target");
        reloaded.tick(Collections.singletonList(reborn));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, reloaded.status(), reloaded.message());
        assertEquals(1, countIn(f.inputBuses.get(0), key(ingot)));
        clearNormalBus(f.inputBuses.get(0));
        f.outputBuses.get(0)
            .setInventorySlotContents(0, stack(plate, 1));
        reloaded.tick(Collections.singletonList(reborn));
        assertEquals(ProcessingEngine.Status.DONE, reloaded.status(), reloaded.message());
        assertEquals(1L, store2.count(key(plate)));
        assertEquals(0L, store2.count(key(ingot)));
        assertEquals(0, countNonZero(f.inputBuses.get(0)));
        assertEquals(0, countNonZero(f.outputBuses.get(0)));
    }

    @Test
    void thousandRandomMultiblockSequencesConserveEveryItemAndFluid() {
        Item ingot = item("rand_ingot");
        Item plate = item("rand_plate");
        Item tool = item("Shape_Rand_Tool");
        Item circuit = item("programmed_circuit");
        Fluid water = newFluid("rand_water");
        Fluid steam = newFluid("rand_steam");
        FluidKey waterKey = fkey(water);
        FluidKey steamKey = fkey(steam);
        TaughtRecipe simple = itemRecipe("rand-simple", plate, 1, ingot, 1);
        TaughtRecipe fluid = fluidRecipe("rand-fluid", plate, ingot, water, 500, steam, 500);
        TaughtRecipe withTool = recipe(
            "rand-tool",
            TYPE,
            plate,
            1,
            Arrays.asList(new RecipeIngredient(key(ingot), 1, false), RecipeIngredient.tool(key(tool))),
            null,
            null,
            key(circuit, 2),
            null,
            -1,
            0);
        TaughtRecipe[] recipes = { simple, fluid, withTool };
        Random random = new Random(20261227L);
        for (int iteration = 0; iteration < 1000; iteration++) {
            int pick = iteration % recipes.length;
            TaughtRecipe recipe = recipes[pick];
            Fixture f = new Fixture();
            f.input(new FakeBus(2))
                .output(new FakeBus(2))
                .inputHatch(new FakeHatch(8000))
                .outputHatch(new FakeHatch(8000));
            ProcessingTestSupport.TestStore store = new ProcessingTestSupport.TestStore();
            store.put(ingot, 1);
            if (pick == 2) {
                store.put(tool, 1);
                store.put(stack(circuit, 1, 2));
            }
            ProcessingTestSupport.TestFluidStore fluids = new ProcessingTestSupport.TestFluidStore();
            if (pick == 1) {
                fluids.put(waterKey, 5000);
            }
            long initialItems = totalItems(store, f.tile);
            long initialFluids = totalFluid(fluids, f.tile);
            TestMultiTarget target = f.wrap("rand-" + iteration);
            ProcessingEngine engine = new ProcessingEngine(store);
            engine.setFluidStore(fluids);
            assertTrue(engine.start(recipe, 1));
            engine.tick(Collections.singletonList(target));
            assertEquals(
                ProcessingEngine.Status.WAITING_OUTPUT,
                engine.status(),
                "iter " + iteration + " pick " + pick + " msg " + engine.message());
            int action = random.nextInt(100);
            if (action < 12) {
                worldBreak(f, engine, target, iteration);
            } else if (action < 24) {
                NBTTagCompound saved = engine.writeToNBT();
                ProcessingEngine reloaded = new ProcessingEngine(store);
                reloaded.setFluidStore(fluids);
                reloaded.readFromNBT(saved);
                engine = reloaded;
                target = f.wrap("rand-" + iteration);
                engine.tick(Collections.singletonList(target));
            }
            if (random.nextBoolean()) {
                finishRun(f, recipe, pick, ingot, plate, water, steam, tool, circuit, engine, target);
                assertTrue(engine.isFinished(), "finish iter " + iteration);
                assertEquals(
                    ProcessingEngine.Status.DONE,
                    engine.status(),
                    "iter " + iteration + " " + engine.message());
            } else {
                assertTrue(engine.cancel());
                for (int tick = 0; tick < 6 && !engine.isFinished(); tick++) {
                    engine.tick(Collections.singletonList(target));
                }
                assertTrue(engine.isFinished(), "cancel iter " + iteration + " status " + engine.status());
                assertEquals(ProcessingEngine.Status.CANCELLED, engine.status(), "iter " + iteration);
            }
            assertTrue(
                engine.pendingItems()
                    .isEmpty(),
                "pending items iter " + iteration);
            assertTrue(
                engine.pendingFluidItems()
                    .isEmpty(),
                "pending fluid iter " + iteration);
            assertEquals(initialItems, totalItems(store, f.tile), "items conserved iter " + iteration);
            assertEquals(initialFluids, totalFluid(fluids, f.tile), "fluids conserved iter " + iteration);
            assertTrue(
                countNonZero(f.inputBuses.get(0)) == 0 || pick == 2 && engine.status() == ProcessingEngine.Status.DONE,
                "iteration " + iteration
                    + " pick "
                    + pick
                    + " action "
                    + action
                    + " status "
                    + engine.status()
                    + " input="
                    + countNonZero(f.inputBuses.get(0))
                    + " output="
                    + countNonZero(f.outputBuses.get(0)));
        }
    }

    private void worldBreak(Fixture f, ProcessingEngine engine, TestMultiTarget target, int iteration) {
        f.tile.meta.mMachine = false;
        engine.tick(Collections.singletonList(target));
        assertTrue(engine.isActive(), "broken structure keeps order iter " + iteration);
        assertTrue(
            engine.message()
                .contains("not_formed"),
            engine.message());
        f.tile.meta.mMachine = true;
    }

    private static void finishRun(Fixture f, TaughtRecipe recipe, int pick, Item ingot, Item plate, Fluid water,
        Fluid steam, Item tool, Item circuit, ProcessingEngine engine, TestMultiTarget target) {
        removeKey(f.inputBuses.get(0), key(ingot), 1);
        if (pick == 1) {
            f.inputHatches.get(0).fluid = null;
        }
        f.outputBuses.get(0)
            .setInventorySlotContents(0, stack(plate, 1));
        if (pick == 1) {
            f.outputHatches.get(0)
                .setTankFluid(steam, 500);
        }
        for (int tick = 0; tick < 4 && !engine.isFinished(); tick++) {
            engine.tick(Collections.singletonList(target));
        }
    }

    private static void removeKey(FakeBus bus, ItemKey key, int amount) {
        int left = amount;
        for (int slot = 0; slot < bus.getSizeInventory() && left > 0; slot++) {
            if (slot == bus.getCircuitSlot()) {
                continue;
            }
            ItemStack stack = bus.getStackInSlot(slot);
            if (stack != null && stack.stackSize > 0 && key.matches(stack)) {
                int take = Math.min(left, stack.stackSize);
                if (take >= stack.stackSize) {
                    bus.setInventorySlotContents(slot, null);
                } else {
                    ItemStack rest = stack.copy();
                    rest.stackSize -= take;
                    bus.setInventorySlotContents(slot, rest);
                }
                left -= take;
            }
        }
    }

}
