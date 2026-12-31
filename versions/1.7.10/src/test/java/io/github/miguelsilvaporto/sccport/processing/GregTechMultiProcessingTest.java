package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.Test;

import gregtech.test.FakeMultiTile;
import gregtech.test.FakeMultiTile.FakeBus;
import gregtech.test.FakeMultiTile.FakeHatch;
import gregtech.test.FakeMultiTile.FakeMultiMeta;
import gregtech.test.TestMultiTarget;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.lang.Localized;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** GregTech multiblocks: buses, hatches, kept programmed circuits, refusal and conversion. */
class GregTechMultiProcessingTest {

    private static final String TYPE = "gregtech:gt.recipe.chemical_reactor";

    private static TaughtRecipe itemRecipe(Item output, Item input) {
        return new TaughtRecipe(
            "multi-item",
            TYPE,
            key(output),
            1,
            Collections.singletonList(new RecipeIngredient(key(input), 1, false)));
    }

    private static TaughtRecipe fluidRecipe(Item output, Item input, Item circuit, Fluid fluidIn, int inAmount,
        Fluid fluidOut, int outAmount) {
        List<RecipeIngredient> items = new ArrayList<RecipeIngredient>();
        items.add(new RecipeIngredient(key(input), 1, false));
        if (circuit != null) {
            items.add(new RecipeIngredient(key(circuit), 1, true));
        }
        List<RecipeFluid> fluidInputs = Collections
            .singletonList(new RecipeFluid(FluidKey.of(fluidIn, null), inAmount));
        List<RecipeFluid> fluidOutputs = Collections
            .singletonList(new RecipeFluid(FluidKey.of(fluidOut, null), outAmount));
        return new TaughtRecipe("multi-fluid", TYPE, key(output), 1, items, fluidInputs, null, fluidOutputs, false);
    }

    private static Fluid newFluid(String name) {
        Fluid fluid = new Fluid(name);
        FluidNames.nameOf(fluid);
        return fluid;
    }

    private static FakeMultiTile readyTile() {
        FakeMultiTile tile = new FakeMultiTile();
        FakeBus inputBus = new FakeBus(2);
        FakeBus outputBus = new FakeBus(2);
        FakeHatch inputHatch = new FakeHatch(8000);
        FakeHatch outputHatch = new FakeHatch(8000);
        tile.meta.mInputBusses.add(inputBus);
        tile.meta.mOutputBusses.add(outputBus);
        tile.meta.mInputHatches.add(inputHatch);
        tile.meta.mOutputHatches.add(outputHatch);
        tile.meta.mEnergyHatches.add(new Object());
        return tile;
    }

    @Test
    void multiblockIsDetectedBeforeTheGenericInventoryFallback() {
        FakeMultiTile tile = readyTile();
        MachineTarget target = MachineTargets.wrap(tile, "multi-1", "gregtech:gt.blockmachines", ForgeDirection.NORTH);
        assertNotNull(target);
        assertTrue(target instanceof GregTechMultiTarget);
        assertEquals("multi-1", target.id());
        assertEquals(TYPE, target.machineType());
        assertTrue(target.available());
        assertFalse(target.busy());
        assertNull(target.refusal(itemRecipe(item("out_a"), item("in_a"))));
        assertTrue(target.salvageAfterGone());
    }

    @Test
    void impossibleMultiblockSetupsAreRefusedWithAReason() {
        FakeMultiTile tile = new FakeMultiTile();
        FakeMultiMeta meta = tile.meta;
        MachineTarget target = TestMultiTarget.wrap(tile, "refuse");
        assertNotNull(target);
        Item out = item("out_refuse");
        Item in = item("in_refuse");
        TaughtRecipe itemRecipe = itemRecipe(out, in);

        meta.mMachine = false;
        assertTrue(
            target.refusal(itemRecipe)
                .toLowerCase()
                .contains("formed"));
        meta.mMachine = true;
        assertTrue(
            target.refusal(itemRecipe)
                .toLowerCase()
                .contains("refusal.no_input_bus"),
            "no input bus");
        meta.mInputBusses.add(new FakeBus(2));
        assertTrue(
            target.refusal(itemRecipe)
                .toLowerCase()
                .contains("refusal.no_output_bus"),
            "no output bus");
        meta.mOutputBusses.add(new FakeBus(2));
        assertTrue(
            target.refusal(itemRecipe)
                .toLowerCase()
                .contains("refusal.no_energy_hatch"),
            "no energy hatch");
        meta.mEnergyHatches.add(new Object());
        assertNull(target.refusal(itemRecipe));

        meta.allowedToWork = false;
        assertTrue(
            target.refusal(itemRecipe)
                .toLowerCase()
                .contains("disabled"));
        meta.allowedToWork = true;
        meta.hasMaintenanceChecks = true;
        meta.repairStatus = 5;
        assertTrue(
            target.refusal(itemRecipe)
                .toLowerCase()
                .contains("maintenance"));
        meta.repairStatus = 6;
        assertNull(target.refusal(itemRecipe));

        FakeBus outputBus = (FakeBus) meta.mOutputBusses.get(0);
        for (int slot = 0; slot < outputBus.getSizeInventory(); slot++) {
            outputBus.setInventorySlotContents(slot, stack(in, 1));
        }
        assertTrue(
            target.refusal(itemRecipe)
                .toLowerCase()
                .contains("refusal.output_bus_full"));
        for (int slot = 0; slot < outputBus.getSizeInventory(); slot++) {
            outputBus.setInventorySlotContents(slot, null);
        }

        Fluid water = newFluid("scc_multi_water");
        Fluid steam = newFluid("scc_multi_steam");
        TaughtRecipe fluid = fluidRecipe(out, in, null, water, 500, steam, 600);
        assertTrue(
            target.refusal(fluid)
                .toLowerCase()
                .contains("refusal.no_input_hatch"),
            "no input hatch");
        meta.mInputHatches.add(new FakeHatch(8000));
        assertTrue(
            target.refusal(fluid)
                .toLowerCase()
                .contains("refusal.no_output_hatch"),
            "no output hatch");
        meta.mOutputHatches.add(new FakeHatch(8000));
        assertNull(target.refusal(fluid));
        FakeHatch outputHatch = (FakeHatch) meta.mOutputHatches.get(0);
        outputHatch.setTankFluid(water, outputHatch.capacity);
        assertTrue(
            target.refusal(fluid)
                .toLowerCase()
                .contains("refusal.output_hatch_full"));
    }

    @Test
    void stallReasonsExplainStoppedMultiblockAndEarlyOrderWaits() {
        FakeMultiTile tile = readyTile();
        MachineTarget target = TestMultiTarget.wrap(tile, "stall-multi");
        assertNotNull(target);
        Item out = item("stall_multi_out");
        Item in = item("stall_multi_in");
        TaughtRecipe recipe = itemRecipe(out, in);
        assertNull(target.stallReason(recipe));

        tile.meta.mMachine = false;
        assertTrue(
            target.stallReason(recipe)
                .toLowerCase()
                .contains("formed"));
        tile.meta.mMachine = true;
        tile.meta.allowedToWork = false;
        assertTrue(
            target.stallReason(recipe)
                .toLowerCase()
                .contains("disabled"));
        tile.meta.allowedToWork = true;
        tile.meta.hasMaintenanceChecks = true;
        tile.meta.repairStatus = 5;
        assertTrue(
            target.stallReason(recipe)
                .toLowerCase()
                .contains("maintenance"));
        tile.meta.repairStatus = 6;
        tile.meta.storedEu = 0L;
        tile.meta.mProgresstime = 5;
        tile.meta.mMaxProgresstime = 20;
        assertTrue(
            target.stallReason(recipe)
                .toLowerCase()
                .contains("power"));
        tile.meta.storedEu = 12345L;
        tile.meta.mProgresstime = 0;
        tile.meta.mMaxProgresstime = 0;
        FakeBus outputBus = (FakeBus) tile.meta.mOutputBusses.get(0);
        for (int slot = 0; slot < outputBus.getSizeInventory(); slot++) {
            outputBus.setInventorySlotContents(slot, stack(item("stall_filler"), 64));
        }
        assertTrue(
            target.stallReason(recipe)
                .toLowerCase()
                .contains("output_bus_full"));

        // Mid-run maintenance stops the engine without losing the order; repairing resumes.
        FakeMultiTile runTile = readyTile();
        FakeBus inputBus = (FakeBus) runTile.meta.mInputBusses.get(0);
        FakeBus outBus = (FakeBus) runTile.meta.mOutputBusses.get(0);
        MachineTarget runTarget = TestMultiTarget.wrap(runTile, "stall-run");
        ProcessingTestSupport.TestStore store = new ProcessingTestSupport.TestStore();
        store.put(in, 2);
        ProcessingEngine engine = new ProcessingEngine(store);
        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(runTarget));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status());
        assertEquals(1, countItem(inputBus, in));
        runTile.meta.hasMaintenanceChecks = true;
        runTile.meta.repairStatus = 5;
        engine.tick(Collections.singletonList(runTarget));
        assertEquals(ProcessingEngine.Status.WAITING_MAINTENANCE, engine.status());
        assertTrue(
            engine.message()
                .toLowerCase()
                .contains("maintenance"));
        assertTrue(engine.isActive(), "the order is kept while maintenance is incomplete");
        assertEquals(1, countItem(inputBus, in), "the loaded run stays in the machine");
        assertEquals(1L, store.count(key(in)), "nothing new is taken while stopped");
        runTile.meta.repairStatus = 6;
        inputBus.setInventorySlotContents(0, null);
        outBus.setInventorySlotContents(0, stack(out, 1));
        engine.tick(Collections.singletonList(runTarget));
        assertEquals(ProcessingEngine.Status.DONE, engine.status(), engine.message());
        assertEquals(1L, store.count(key(out)));
        assertEquals(1L, store.count(key(in)));
        assertNull(inputBus.getStackInSlot(0));
    }

    @Test
    void windowSnapshotCarriesTheImpossibleReason() {
        TileEntityProcessingCalculator tile = new TileEntityProcessingCalculator(SccTier.BASIC);
        tile.engine()
            .fail(Localized.key("scc_processing.refusal.not_formed"));
        NBTTagCompound sync = tile.syncTag();
        assertEquals("FAILED_IMPOSSIBLE", sync.getString("status"));
        assertEquals(Localized.key("scc_processing.refusal.not_formed"), sync.getString("message"));
    }

    @Test
    void engineFailsAnImpossibleOrderWithoutConsumingAnything() {
        FakeMultiTile tile = new FakeMultiTile();
        tile.meta.mInputBusses.add(new FakeBus(2));
        tile.meta.mOutputBusses.add(new FakeBus(2));
        tile.meta.mEnergyHatches.add(new Object());
        tile.meta.mMachine = false;
        MachineTarget target = TestMultiTarget.wrap(tile, "refuse-engine");
        Item in = item("in_refuse_engine");
        Item out = item("out_refuse_engine");
        ProcessingTestSupport.TestStore store = new ProcessingTestSupport.TestStore();
        store.put(in, 2);
        ProcessingEngine engine = new ProcessingEngine(store);
        TaughtRecipe recipe = itemRecipe(out, in);
        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.FAILED_IMPOSSIBLE, engine.status());
        assertTrue(
            engine.message()
                .toLowerCase()
                .contains("refusal.not_formed"));
        assertEquals(2L, store.count(key(in)));
        assertEquals(0L, store.count(key(out)));
        assertTrue(
            engine.pendingItems()
                .isEmpty());
        assertTrue(
            engine.pendingFluidItems()
                .isEmpty());
        long storedEu = tile.meta.storedEu;
        assertEquals(12345L, storedEu);
    }

    @Test
    void multiblockRunsThroughBusesAndHatchesAndKeepsTheProgrammedCircuit() {
        FakeMultiTile tile = readyTile();
        FakeBus inputBus = (FakeBus) tile.meta.mInputBusses.get(0);
        FakeBus outputBus = (FakeBus) tile.meta.mOutputBusses.get(0);
        FakeHatch inputHatch = (FakeHatch) tile.meta.mInputHatches.get(0);
        FakeHatch outputHatch = (FakeHatch) tile.meta.mOutputHatches.get(0);
        MachineTarget target = TestMultiTarget.wrap(tile, "run-multi");
        assertNotNull(target);

        Item ingot = item("multi_ingot");
        Item plate = item("multi_plate");
        Item circuit = item("integrated_circuit_1");
        Fluid water = newFluid("scc_multi_run_water");
        Fluid steam = newFluid("scc_multi_run_steam");
        FluidKey waterKey = FluidKey.of(water, null);
        FluidKey steamKey = FluidKey.of(steam, null);
        TaughtRecipe recipe = fluidRecipe(plate, ingot, circuit, water, 500, steam, 600);

        ProcessingTestSupport.TestStore store = new ProcessingTestSupport.TestStore();
        store.put(ingot, 2);
        store.put(circuit, 1);
        ProcessingTestSupport.TestFluidStore fluids = new ProcessingTestSupport.TestFluidStore();
        fluids.put(waterKey, 1000);
        ProcessingEngine engine = new ProcessingEngine(store);
        engine.setFluidStore(fluids);

        assertNull(target.refusal(recipe));
        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status());
        ItemStack ghost = inputBus.getStackInSlot(inputBus.getCircuitSlot());
        assertNotNull(ghost, "circuit goes to the selectable bus circuit slot");
        assertEquals(0, ghost.stackSize, "GregTech ghost circuits are zero-size stacks");
        assertEquals(key(circuit), ItemKey.of(ghost));
        assertEquals(Integer.valueOf(500), Integer.valueOf(inputHatch.fluid.amount), "fluid goes to the input hatch");
        assertEquals(1, countItem(inputBus, ingot));
        assertEquals(1L, store.count(key(ingot)));
        assertEquals(1L, store.count(key(circuit)), "the ghost circuit does not take any circuit item from storage");
        assertEquals(0, countItem(inputBus, circuit), "the ghost circuit is not a real item in normal slots");
        assertEquals(500L, fluids.getAmount(waterKey));

        // The machine consumes the ingredient and water and produces the plate and steam; the ghost is restored.
        inputBus.setInventorySlotContents(0, null);
        inputHatch.fluid = null;
        outputBus.setInventorySlotContents(0, stack(plate, 1));
        outputHatch.setTankFluid(steam, 600);
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(1L, store.count(key(plate)));
        assertEquals(600L, fluids.getAmount(steamKey));
        assertEquals(1L, store.count(key(circuit)), "storage circuit was neither consumed nor duplicated");
        assertNull(
            inputBus.getStackInSlot(inputBus.getCircuitSlot()),
            "the player's empty ghost selection is restored");
        assertNull(inputBus.getStackInSlot(0));
        assertNull(inputHatch.fluid);
        assertNull(outputBus.getStackInSlot(0));
        assertNull(outputHatch.fluid);
        assertTrue(
            engine.pendingItems()
                .isEmpty());
        assertTrue(
            engine.pendingFluidItems()
                .isEmpty());
        assertEquals(12345L, tile.meta.storedEu, "machine energy is not touched by the calculator");

        // A second run again sets the free ghost circuit without asking storage for anything.
        assertNull(target.refusal(recipe));
        engine.reset();
        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status());
        ghost = inputBus.getStackInSlot(inputBus.getCircuitSlot());
        assertNotNull(ghost);
        assertEquals(0, ghost.stackSize);
        assertEquals(key(circuit), ItemKey.of(ghost));
        inputBus.setInventorySlotContents(0, null);
        inputHatch.fluid = null;
        outputBus.setInventorySlotContents(0, stack(plate, 1));
        outputHatch.setTankFluid(steam, 600);
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(2L, store.count(key(plate)));
        assertEquals(1200L, fluids.getAmount(steamKey));
        assertEquals(1L, store.count(key(circuit)));
        assertNull(inputBus.getStackInSlot(inputBus.getCircuitSlot()));
        assertEquals(12345L, tile.meta.storedEu);

        // Changing the recipe circuit changes the free ghost during the run and restores the player's
        // previous selection afterwards; no circuit item is ever taken from storage.
        Item circuit2 = item("integrated_circuit_2");
        inputBus.setInventorySlotContents(inputBus.getCircuitSlot(), stack(circuit, 0));
        store.put(circuit2, 1);
        store.put(ingot, 1);
        fluids.put(waterKey, 500);
        TaughtRecipe other = fluidRecipe(plate, ingot, circuit2, water, 500, steam, 600);
        engine.reset();
        assertTrue(engine.start(other, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status());
        ghost = inputBus.getStackInSlot(inputBus.getCircuitSlot());
        assertNotNull(ghost);
        assertEquals(0, ghost.stackSize);
        assertEquals(key(circuit2), ItemKey.of(ghost));
        assertEquals(1L, store.count(key(circuit)), "storage circuit is untouched");
        assertEquals(1L, store.count(key(circuit2)), "storage circuit is untouched");
        inputBus.setInventorySlotContents(0, null);
        inputHatch.fluid = null;
        outputBus.setInventorySlotContents(0, stack(plate, 1));
        outputHatch.setTankFluid(steam, 600);
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        ghost = inputBus.getStackInSlot(inputBus.getCircuitSlot());
        assertNotNull(ghost, "previous player ghost selection is restored");
        assertEquals(0, ghost.stackSize);
        assertEquals(key(circuit), ItemKey.of(ghost));
        assertEquals(1L, store.count(key(circuit)));
        assertEquals(1L, store.count(key(circuit2)));
    }

    private static int countItem(FakeBus bus, Item item) {
        int count = 0;
        net.minecraft.inventory.IInventory inv = bus;
        ItemKey wanted = key(item);
        for (int i = 0; i < inv.getSizeInventory(); i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack != null && wanted.matches(stack)) {
                count += stack.stackSize;
            }
        }
        return count;
    }

    @Test
    void gtRecipeConversionKeepsFluidsByproductsAndToolsAndSkipsUnsupportedShapes() throws Exception {
        Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        sun.misc.Unsafe unsafe = (sun.misc.Unsafe) field.get(null);
        Class<?> recipeClass = Class.forName("gregtech.api.util.GTRecipe");
        Object recipe = unsafe.allocateInstance(recipeClass);
        Item ingot = item("gt_multi_ingot");
        Item plate = item("gt_multi_plate");
        Item slag = item("gt_multi_slag");
        Item circuit = item("programmed_circuit");
        Fluid water = newFluid("scc_gt_multi_water");
        Fluid steam = newFluid("scc_gt_multi_steam");
        FluidStack waterStack = ProcessingTestSupport.fluidStack(water, 500);
        FluidStack steamStack = ProcessingTestSupport.fluidStack(steam, 600);

        setField(recipe, "mInputs", new ItemStack[] { stack(ingot, 2), stack(circuit, 0) });
        setField(recipe, "mOutputs", new ItemStack[] { stack(plate, 1), stack(slag, 1) });
        setField(recipe, "mOutputChances", new int[] { 10000, 5000 });
        setField(recipe, "mFluidInputs", new FluidStack[] { waterStack });
        setField(recipe, "mFluidInputChances", new int[] { 10000 });
        setField(recipe, "mFluidOutputs", new FluidStack[] { steamStack });
        setField(recipe, "mFluidOutputChances", new int[] { 10000 });
        setField(recipe, "mAltFluidInputs", null);
        setField(recipe, "mEnabled", Boolean.TRUE);
        setField(recipe, "mHidden", Boolean.FALSE);
        setField(recipe, "mFakeRecipe", Boolean.FALSE);
        setField(recipe, "mSpecialValue", Integer.valueOf(0));

        TaughtRecipe taught = GregTechRecipes.convert(recipe, TYPE, "chemical_reactor");
        assertNotNull(taught);
        assertEquals(2L, taught.consumedPerRun(key(ingot)));
        assertEquals(key(circuit), taught.circuit());
        assertFalse(
            taught.toolKeys()
                .contains(key(circuit)),
            "circuit is stored separately from regular tools");
        assertEquals(
            1,
            taught.fluidIngredients()
                .size());
        assertEquals(
            500,
            taught.fluidIngredients()
                .get(0)
                .amount());
        assertEquals(
            1,
            taught.fluidOutputs()
                .size());
        assertEquals(
            600,
            taught.fluidOutputs()
                .get(0)
                .amount());
        assertEquals(
            1,
            taught.byproducts()
                .size());
        assertEquals(
            5000,
            taught.byproducts()
                .get(0)
                .chance());

        CraftRecipe planner = MachineRecipes.toCraftRecipe(taught);
        assertNotNull(planner);
        assertEquals(
            500L,
            planner.getFluidInputs()
                .values()
                .iterator()
                .next()
                .longValue());
        assertEquals(
            600L,
            planner.getFluidOutputs()
                .values()
                .iterator()
                .next()
                .longValue());
        TaughtRecipe roundtrip = MachineRecipes.fromCraftRecipe(planner);
        assertNotNull(roundtrip);
        assertEquals(
            1,
            roundtrip.fluidOutputs()
                .size());
        assertEquals(
            600,
            roundtrip.fluidOutputs()
                .get(0)
                .amount());
        assertEquals(
            1,
            roundtrip.fluidIngredients()
                .size());
        assertEquals(
            500,
            roundtrip.fluidIngredients()
                .get(0)
                .amount());
        assertEquals(key(circuit), roundtrip.circuit());
        assertFalse(
            roundtrip.toolKeys()
                .contains(key(circuit)));
        assertNotNull(RecipeNbt.readRecipe(RecipeNbt.writeRecipe(taught)));
        assertEquals(
            1,
            RecipeNbt.readRecipe(RecipeNbt.writeRecipe(taught))
                .fluidOutputs()
                .size());

        // Alternative fluid inputs are not a single concrete fluid and are skipped.
        setField(recipe, "mAltFluidInputs", new FluidStack[][] { { waterStack, steamStack } });
        assertNull(GregTechRecipes.convert(recipe, TYPE, "chemical_reactor"));
        setField(recipe, "mAltFluidInputs", null);

        // A chancy fluid input cannot be planned as an always-consumed ingredient.
        setField(recipe, "mFluidInputChances", new int[] { 5000 });
        assertNull(GregTechRecipes.convert(recipe, TYPE, "chemical_reactor"));
        setField(recipe, "mFluidInputChances", new int[] { 10000 });

        // Recipes with only chance item outputs have no deterministic main output.
        setField(recipe, "mOutputChances", new int[] { 5000, 5000 });
        assertNull(GregTechRecipes.convert(recipe, TYPE, "chemical_reactor"));
        setField(recipe, "mOutputChances", new int[] { 10000, 5000 });

        // Low gravity shapes (-100/-300) are skipped as impossible, but cleanroom (-200) is kept.
        setField(recipe, "mSpecialValue", Integer.valueOf(-100));
        assertNull(GregTechRecipes.convert(recipe, TYPE, "chemical_reactor"));
        setField(recipe, "mSpecialValue", Integer.valueOf(-300));
        assertNull(GregTechRecipes.convert(recipe, TYPE, "chemical_reactor"));
        setField(recipe, "mSpecialValue", Integer.valueOf(-200));
        TaughtRecipe cleanroom = GregTechRecipes.convert(recipe, TYPE, "chemical_reactor");
        assertNotNull(cleanroom, "cleanroom recipes are usable with a cleanroom pre-check");
        assertTrue(cleanroom.needsCleanroom());
        assertEquals(-200, cleanroom.gtSpecialValue());
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = target.getClass()
            .getField(name);
        field.set(target, value);
    }
}
