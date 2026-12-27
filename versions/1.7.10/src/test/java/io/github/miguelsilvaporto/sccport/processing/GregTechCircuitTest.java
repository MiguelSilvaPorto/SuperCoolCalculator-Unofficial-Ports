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
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.Test;

import gregtech.test.FakeMultiTile;
import gregtech.test.FakeMultiTile.FakeBus;
import gregtech.test.FakeMultiTile.FakeHatch;
import gregtech.test.TestMultiTarget;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import sun.misc.Unsafe;

/**
 * GregTech circuits, ghost slots, real slots, special slots, recipe validation, multiblock buses,
 * restart restoration and conservation.
 */
class GregTechCircuitTest {

    private static final Unsafe UNSAFE;
    private static final String MULTI_TYPE = "gregtech:gt.recipe.chemical_reactor";

    static {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            UNSAFE = (Unsafe) field.get(null);
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static Fluid newFluid(String name) {
        Fluid fluid = new Fluid(name);
        FluidNames.nameOf(fluid);
        return fluid;
    }

    private static FluidStack fluidStack(Fluid fluid, int amount) {
        return ProcessingTestSupport.fluidStack(fluid, amount);
    }

    private static Object gtRecipe(ItemStack[] inputs, ItemStack[] outputs, FluidStack[] fluidIn, FluidStack[] fluidOut,
        ItemStack special, int eut, int duration) {
        try {
            Class<?> recipeClass = Class.forName("gregtech.api.util.GTRecipe");
            Object recipe = UNSAFE.allocateInstance(recipeClass);
            setField(recipe, "mInputs", inputs);
            setField(recipe, "mOutputs", outputs);
            setField(recipe, "mOutputChances", full(outputs == null ? 0 : outputs.length));
            setField(recipe, "mInputChances", full(inputs == null ? 0 : inputs.length));
            setField(recipe, "mFluidInputs", fluidIn);
            setField(recipe, "mFluidInputChances", full(fluidIn == null ? 0 : fluidIn.length));
            setField(recipe, "mFluidOutputs", fluidOut);
            setField(recipe, "mFluidOutputChances", full(fluidOut == null ? 0 : fluidOut.length));
            setField(recipe, "mAltFluidInputs", null);
            setField(recipe, "mSpecialItems", special);
            setField(recipe, "mEUt", Integer.valueOf(eut));
            setField(recipe, "mDuration", Integer.valueOf(duration));
            setField(recipe, "mEnabled", Boolean.TRUE);
            setField(recipe, "mHidden", Boolean.FALSE);
            setField(recipe, "mFakeRecipe", Boolean.FALSE);
            setField(recipe, "mSpecialValue", Integer.valueOf(0));
            return recipe;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static int[] full(int length) {
        int[] values = new int[Math.max(0, length)];
        Arrays.fill(values, 10000);
        return values;
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = target.getClass()
            .getField(name);
        field.set(target, value);
    }

    private static Object field(Object target, String name) {
        return GregTechRecipes.field(target, name);
    }

    private static TaughtRecipe convert(Object gtRecipe, FakeGtMap map) {
        TaughtRecipe taught = GregTechRecipes.convert(gtRecipe, "gregtech:" + map.unlocalizedName, map.unlocalizedName);
        assertNotNull(taught);
        return taught;
    }

    private static ProcessingEngine engine(ProcessingTestSupport.TestStore store) {
        return new ProcessingEngine(store);
    }

    private static ProcessingEngine engine(ProcessingTestSupport.TestStore store,
        ProcessingTestSupport.TestFluidStore fluids) {
        ProcessingEngine engine = new ProcessingEngine(store);
        engine.setFluidStore(fluids);
        return engine;
    }

    private static void finishSingle(FakeGtMeta meta, ItemKey consumed, int count, ItemStack output) {
        int left = count;
        for (int slot = meta.getInputSlot(); slot < meta.getOutputSlot() && left > 0; slot++) {
            ItemStack stack = meta.getStackInSlot(slot);
            if (stack != null && consumed.matches(stack)) {
                int take = Math.min(left, stack.stackSize);
                if (take >= stack.stackSize) {
                    meta.setInventorySlotContents(slot, null);
                } else {
                    ItemStack rest = stack.copy();
                    rest.stackSize -= take;
                    meta.setInventorySlotContents(slot, rest);
                }
                left -= take;
            }
        }
        meta.setInventorySlotContents(meta.getOutputSlot(), output);
    }

    private static int totalRealItems(ProcessingTestSupport.TestStore store, FakeGtMeta... metas) {
        long total = store.total();
        for (FakeGtMeta meta : metas) {
            for (int slot = 0; slot < meta.getSizeInventory(); slot++) {
                ItemStack stack = meta.getStackInSlot(slot);
                if (stack != null && stack.stackSize > 0) {
                    total += stack.stackSize;
                }
            }
        }
        return (int) total;
    }

    private static long totalFluid(ProcessingTestSupport.TestFluidStore store, FakeGtMeta... metas) {
        long total = store.total();
        for (FakeGtMeta meta : metas) {
            FluidStack stack = meta.getFillableStack();
            if (stack != null && stack.amount > 0) {
                total += stack.amount;
            }
            FluidStack out = meta.getDrainableStack();
            if (out != null && out.amount > 0) {
                total += out.amount;
            }
        }
        return total;
    }

    @Test
    void ghostSlotSetsExactCircuitFreeValidatesAndRestoresPreviousSelection() {
        Item ingot = item("circuit_ingot");
        Item plate = item("circuit_plate");
        Item plate2 = item("circuit_plate_2");
        Item other = item("circuit_other");
        Item circuit = item("programmed_circuit");
        FakeGtMap map = new FakeGtMap("gt.recipe.macerator", true);
        int eut = 30;
        int duration = 100;
        Object firstRecipe = gtRecipe(
            new ItemStack[] { stack(ingot, 1), stack(circuit, 0, 2) },
            new ItemStack[] { stack(plate, 1) },
            null,
            null,
            null,
            eut,
            duration);
        map.recipes.add(firstRecipe);
        TaughtRecipe first = convert(firstRecipe, map);
        assertEquals(key(circuit, 2), first.circuit());
        assertTrue(first.circuitGhostable());
        assertEquals(eut, first.gtEut());
        assertEquals(duration, first.gtDuration());

        FakeGtTile tile = new FakeGtTile(map, true, 32L);
        tile.meta.setInventorySlotContents(4, stack(circuit, 0, 7));
        MachineTarget target = GregTechMachineTarget.wrap(tile, "gt@ghost");
        assertNotNull(target);
        assertTrue(target.selectableCircuit());
        assertEquals(key(circuit, 7), target.selectedCircuit());
        assertNull(target.refusal(first));

        ProcessingTestSupport.TestStore store = new ProcessingTestSupport.TestStore();
        store.put(ingot, 1);
        ProcessingEngine engine = engine(store);
        assertTrue(engine.start(first, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status());
        ItemStack ghost = tile.meta.getStackInSlot(4);
        assertNotNull(ghost);
        assertEquals(0, ghost.stackSize, "ghost circuits are zero-size ItemStacks");
        assertEquals(key(circuit, 2), ItemKey.of(ghost));
        assertEquals(0L, store.count(key(circuit, 2)), "no circuit item is needed or stored");
        assertEquals(1, tile.meta.getStackInSlot(5).stackSize, "consumed input is in the input slot");
        assertNull(tile.meta.getStackInSlot(6));

        finishSingle(tile.meta, key(ingot), 1, stack(plate, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(1L, store.count(key(plate)));
        ghost = tile.meta.getStackInSlot(4);
        assertNotNull(ghost, "the player's previous ghost selection is restored");
        assertEquals(key(circuit, 7), ItemKey.of(ghost));
        assertEquals(0, ghost.stackSize);
        assertTrue(
            engine.pendingItems()
                .isEmpty());

        // Tier/voltage is verified before anything is inserted.
        FakeGtTile weakTile = new FakeGtTile(map, true, 8L);
        weakTile.meta.setInventorySlotContents(4, stack(circuit, 0, 7));
        MachineTarget weakTarget = GregTechMachineTarget.wrap(weakTile, "gt@weak");
        String weakRefusal = weakTarget.refusal(first);
        assertNotNull(weakRefusal);
        assertTrue(weakRefusal.contains("EU/t"), weakRefusal);
        ProcessingTestSupport.TestStore weakStore = new ProcessingTestSupport.TestStore();
        weakStore.put(ingot, 1);
        ProcessingEngine weakEngine = engine(weakStore);
        assertTrue(weakEngine.start(first, 1));
        weakEngine.tick(Collections.singletonList(weakTarget));
        assertEquals(ProcessingEngine.Status.FAILED_IMPOSSIBLE, weakEngine.status());
        assertTrue(
            weakEngine.message()
                .contains("EU/t"));
        assertEquals(1L, weakStore.count(key(ingot)));
        assertNull(weakTile.meta.getStackInSlot(5));
        assertEquals(key(circuit, 7), ItemKey.of(weakTile.meta.getStackInSlot(4)));

        // A circuit the map does not find is refused before cleanup/insertion.
        TaughtRecipe wrongCircuit = new TaughtRecipe(
            "wrong-circuit",
            first.machineType(),
            key(plate),
            1,
            Collections.singletonList(new RecipeIngredient(key(ingot), 1, false)),
            null,
            null,
            null,
            false,
            key(circuit, 4),
            null,
            eut,
            duration);
        String wrongRefusal = target.refusal(wrongCircuit);
        assertNotNull(wrongRefusal);
        assertTrue(
            wrongRefusal.toLowerCase()
                .contains("circuit")
                || wrongRefusal.toLowerCase()
                    .contains("cannot find"),
            wrongRefusal);
        ProcessingTestSupport.TestStore wrongStore = new ProcessingTestSupport.TestStore();
        wrongStore.put(ingot, 1);
        ProcessingEngine wrongEngine = engine(wrongStore);
        assertTrue(wrongEngine.start(wrongCircuit, 1));
        wrongEngine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.FAILED_IMPOSSIBLE, wrongEngine.status());
        assertEquals(1L, wrongStore.count(key(ingot)));
        assertNull(tile.meta.getStackInSlot(5));
        assertEquals(key(circuit, 7), ItemKey.of(tile.meta.getStackInSlot(4)));

        // A recipe whose output differs from what GregTech found is refused too.
        TaughtRecipe wrongOutput = new TaughtRecipe(
            "wrong-output",
            first.machineType(),
            key(other),
            1,
            Collections.singletonList(new RecipeIngredient(key(ingot), 1, false)),
            null,
            null,
            null,
            false,
            key(circuit, 2),
            null,
            eut,
            duration);
        String outputRefusal = target.refusal(wrongOutput);
        assertNotNull(outputRefusal);
        assertTrue(outputRefusal.contains("different recipe"), outputRefusal);
        assertEquals(1L, wrongStore.count(key(ingot)));

        // Two GregTech recipes differing only by circuit number yield their own products.
        store.put(ingot, 1);
        Object secondRecipe = gtRecipe(
            new ItemStack[] { stack(ingot, 1), stack(circuit, 0, 3) },
            new ItemStack[] { stack(plate2, 1) },
            null,
            null,
            null,
            eut,
            duration);
        map.recipes.add(secondRecipe);
        TaughtRecipe second = convert(secondRecipe, map);
        assertEquals(key(circuit, 3), second.circuit());
        assertNull(target.refusal(second));

        ProcessingEngine alternating = engine(store);
        assertTrue(alternating.start(second, 1));
        alternating.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, alternating.status());
        assertEquals(key(circuit, 3), ItemKey.of(tile.meta.getStackInSlot(4)));
        finishSingle(tile.meta, key(ingot), 1, stack(plate2, 1));
        alternating.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.DONE, alternating.status());
        assertEquals(1L, store.count(key(plate2)));
        assertEquals(key(circuit, 7), ItemKey.of(tile.meta.getStackInSlot(4)));

        // The same two recipes also work on another machine, alternately.
        FakeGtTile tile2 = new FakeGtTile(map, true, 32L);
        tile2.meta.setInventorySlotContents(4, stack(circuit, 0, 1));
        MachineTarget target2 = GregTechMachineTarget.wrap(tile2, "gt@ghost2");
        ProcessingTestSupport.TestStore store2 = new ProcessingTestSupport.TestStore();
        store2.put(ingot, 2);
        ProcessingEngine engine2 = engine(store2);
        for (TaughtRecipe recipe : Arrays.asList(first, second)) {
            assertTrue(engine2.start(recipe, 1));
            engine2.tick(Collections.singletonList(target2));
            assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine2.status());
            assertEquals(recipe.circuit(), ItemKey.of(tile2.meta.getStackInSlot(4)));
            ItemStack expected = recipe == first ? stack(plate, 1) : stack(plate2, 1);
            finishSingle(tile2.meta, key(ingot), 1, expected);
            engine2.tick(Collections.singletonList(target2));
            assertEquals(ProcessingEngine.Status.DONE, engine2.status());
            assertEquals(key(circuit, 1), ItemKey.of(tile2.meta.getStackInSlot(4)));
            engine2.reset();
        }
        assertEquals(2L, store2.count(key(plate)) + store2.count(key(plate2)));
    }

    @Test
    void realCircuitSlotNeedsExactCircuitFromStorageAndReturnsIt() {
        Item ingot = item("real_ingot");
        Item plate = item("real_plate");
        Item circuit = item("programmed_circuit");
        FakeGtMap map = new FakeGtMap("gt.recipe.extruder", true);
        Object gtRecipe = gtRecipe(
            new ItemStack[] { stack(ingot, 1), stack(circuit, 0, 2) },
            new ItemStack[] { stack(plate, 1) },
            null,
            null,
            null,
            30,
            100);
        map.recipes.add(gtRecipe);
        TaughtRecipe recipe = convert(gtRecipe, map);
        FakeGtTile tile = new FakeGtTile(map, false, 32L);
        MachineTarget target = GregTechMachineTarget.wrap(tile, "gt@real");
        assertNotNull(target);
        assertFalse(target.selectableCircuit());

        ProcessingTestSupport.TestStore store = new ProcessingTestSupport.TestStore();
        store.put(ingot, 1);
        store.put(stack(circuit, 1, 1));
        ProcessingEngine engine = engine(store);
        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.FAILED_NO_TOOL, engine.status());
        assertTrue(
            engine.message()
                .contains("Missing circuit"),
            engine.message());
        assertTrue(
            engine.message()
                .contains("#2"),
            "the missing circuit number is named: " + engine.message());
        assertEquals(key(circuit, 2), engine.problemItem());
        assertEquals(1L, store.count(key(ingot)));
        assertEquals(1L, store.count(key(circuit, 1)), "only the wrong circuit was present");
        assertNull(tile.meta.getStackInSlot(5));
        assertNull(tile.meta.getStackInSlot(6));

        store.put(stack(circuit, 1, 2));
        engine.reset();
        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status());
        assertEquals(key(circuit, 2), ItemKey.of(tile.meta.getStackInSlot(5)));
        assertEquals(1, tile.meta.getStackInSlot(5).stackSize);
        assertEquals(key(ingot), ItemKey.of(tile.meta.getStackInSlot(6)));
        assertEquals(0L, store.count(key(circuit, 2)));
        assertEquals(1L, store.count(key(circuit, 1)), "the wrong circuit item was not touched");

        finishSingle(tile.meta, key(ingot), 1, stack(plate, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(1L, store.count(key(circuit, 2)), "the real circuit is returned at the order end");
        assertEquals(1L, store.count(key(circuit, 1)));
        assertEquals(1L, store.count(key(plate)));
        assertNull(tile.meta.getStackInSlot(4));
        assertNull(tile.meta.getStackInSlot(5));
        assertNull(tile.meta.getStackInSlot(6));

        // Cancel returns the real circuit and all inputs too.
        store.put(ingot, 1);
        engine.reset();
        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status());
        assertTrue(engine.cancel());
        for (int i = 0; i < 8 && !engine.isFinished(); i++) {
            engine.tick(Collections.singletonList(target));
        }
        assertEquals(ProcessingEngine.Status.CANCELLED, engine.status());
        assertEquals(1L, store.count(key(circuit, 2)));
        assertEquals(1L, store.count(key(ingot)));
        assertNull(tile.meta.getStackInSlot(5));
        assertNull(tile.meta.getStackInSlot(6));
        assertTrue(
            engine.pendingItems()
                .isEmpty());
    }

    @Test
    void specialSlotIsValidatedClearedFilledAndReturned() {
        Item ingot = item("special_ingot");
        Item plate = item("special_plate");
        Item plate2 = item("special_plate_2");
        Item lens = item("Shape_Lens");
        Item oldMould = item("old_mould");
        Item cobble = item("special_cobble");
        Item circuit = item("programmed_circuit");
        FakeGtMap map = new FakeGtMap("gt.recipe.laser", true);
        Object specialRecipe = gtRecipe(
            new ItemStack[] { stack(ingot, 1) },
            new ItemStack[] { stack(plate, 1) },
            null,
            null,
            stack(lens, 1),
            24,
            50);
        map.recipes.add(specialRecipe);
        TaughtRecipe recipe = convert(specialRecipe, map);
        assertEquals(key(lens), recipe.specialItem());

        FakeGtTile tile = new FakeGtTile(map, true, 32L);
        tile.meta.setInventorySlotContents(4, stack(circuit, 0, 7));
        tile.meta.setInventorySlotContents(3, stack(oldMould, 1));
        tile.meta.setInventorySlotContents(5, stack(cobble, 2));
        MachineTarget target = GregTechMachineTarget.wrap(tile, "gt@special");
        ProcessingTestSupport.TestStore store = new ProcessingTestSupport.TestStore();
        store.put(ingot, 1);
        store.put(lens, 1);
        ProcessingEngine engine = engine(store);
        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.WAITING_FOREIGN, engine.status());
        assertEquals(key(oldMould), ItemKey.of(tile.meta.getStackInSlot(3)), "foreign special item stays untouched");
        assertEquals(key(cobble), ItemKey.of(tile.meta.getStackInSlot(5)), "foreign input stays untouched");
        assertEquals(
            key(circuit, 7),
            ItemKey.of(tile.meta.getStackInSlot(4)),
            "ghost slot is not touched while foreign blocks");
        assertEquals(0L, store.count(key(oldMould)), "foreign special item is not taken as ours");
        assertEquals(0L, store.count(key(cobble)), "foreign input is not taken as ours");
        assertEquals(1L, store.count(key(lens)));
        assertEquals(1L, store.count(key(ingot)));
        assertTrue(
            engine.message()
                .toLowerCase()
                .contains("foreign"),
            engine.message());

        // The player removes the two foreign stacks; the order resumes by itself.
        tile.meta.setInventorySlotContents(3, null);
        tile.meta.setInventorySlotContents(5, null);
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status());
        assertEquals(key(lens), ItemKey.of(tile.meta.getStackInSlot(3)), "special item goes to slot 3");
        assertNull(tile.meta.getStackInSlot(4), "no-circuit recipe clears the ghost slot while running");
        assertEquals(key(ingot), ItemKey.of(tile.meta.getStackInSlot(5)));
        assertNull(tile.meta.getStackInSlot(6));
        assertEquals(0L, store.count(key(lens)));
        assertEquals(0L, store.count(key(ingot)));

        finishSingle(tile.meta, key(ingot), 1, stack(plate, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(1L, store.count(key(plate)));
        assertEquals(key(circuit, 7), ItemKey.of(tile.meta.getStackInSlot(4)), "previous ghost restored");
        assertEquals(key(lens), ItemKey.of(tile.meta.getStackInSlot(3)), "special item stays like a tool");

        // Next recipe without a special item clears and returns the previous special item.
        Object plainRecipe = gtRecipe(
            new ItemStack[] { stack(ingot, 1) },
            new ItemStack[] { stack(plate2, 1) },
            null,
            null,
            null,
            24,
            50);
        map.recipes.add(plainRecipe);
        TaughtRecipe plain = convert(plainRecipe, map);
        assertNull(plain.specialItem());
        store.put(ingot, 1);
        engine.reset();
        assertTrue(engine.start(plain, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status());
        assertNull(tile.meta.getStackInSlot(3), "stale special slot item is cleared before the recipe");
        assertEquals(1L, store.count(key(lens)), "old lens returned to storage");
        assertEquals(key(ingot), ItemKey.of(tile.meta.getStackInSlot(5)));
        assertNull(tile.meta.getStackInSlot(4));
        finishSingle(tile.meta, key(ingot), 1, stack(plate2, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(key(circuit, 7), ItemKey.of(tile.meta.getStackInSlot(4)));

        // A missing special item is named instead of inserting the recipe.
        FakeGtTile missingTile = new FakeGtTile(map, true, 32L);
        MachineTarget missingTarget = GregTechMachineTarget.wrap(missingTile, "gt@missing-special");
        ProcessingTestSupport.TestStore missingStore = new ProcessingTestSupport.TestStore();
        missingStore.put(ingot, 1);
        ProcessingEngine missing = engine(missingStore);
        assertTrue(missing.start(recipe, 1));
        missing.tick(Collections.singletonList(missingTarget));
        assertEquals(ProcessingEngine.Status.FAILED_NO_TOOL, missing.status());
        assertTrue(
            missing.message()
                .contains("Missing special item"),
            missing.message());
        assertEquals(key(lens), missing.problemItem());
        assertEquals(1L, missingStore.count(key(ingot)));
        assertNull(missingTile.meta.getStackInSlot(3));
        assertNull(missingTile.meta.getStackInSlot(5));
        assertTrue(
            missing.pendingItems()
                .isEmpty());

        // Validation asks GregTech with the special slot and rejects a different special item.
        TaughtRecipe wrongSpecial = new TaughtRecipe(
            "wrong-special",
            recipe.machineType(),
            key(plate),
            1,
            Collections.singletonList(new RecipeIngredient(key(ingot), 1, false)),
            null,
            null,
            null,
            false,
            null,
            key(oldMould),
            24,
            50);
        String wrongRefusal = target.refusal(wrongSpecial);
        assertNotNull(wrongRefusal);
        assertTrue(
            wrongRefusal.toLowerCase()
                .contains("cannot find")
                || wrongRefusal.toLowerCase()
                    .contains("special")
                || wrongRefusal.toLowerCase()
                    .contains("different recipe"),
            wrongRefusal);
    }

    @Test
    void singleBlockFluidsAndLeftoversAreReturnedBeforeRecipe() {
        Item ingot = item("fluid_ingot");
        Item plate = item("fluid_plate");
        Item cobble = item("fluid_cobble");
        Fluid water = newFluid("scc_circuit_water");
        Fluid lava = newFluid("scc_circuit_lava");
        FluidKey waterKey = FluidKey.of(water, null);
        FluidKey lavaKey = FluidKey.of(lava, null);
        FakeGtMap map = new FakeGtMap("gt.recipe.chemical_reactor", false);
        Object gtRecipe = gtRecipe(
            new ItemStack[] { stack(ingot, 1) },
            new ItemStack[] { stack(plate, 1) },
            new FluidStack[] { fluidStack(water, 500) },
            null,
            null,
            30,
            50);
        map.recipes.add(gtRecipe);
        TaughtRecipe recipe = convert(gtRecipe, map);
        FakeGtTile tile = new FakeGtTile(map, true, 32L);
        tile.meta.fillable = fluidStack(lava, 300);
        tile.meta.setInventorySlotContents(5, stack(cobble, 1));
        MachineTarget target = GregTechMachineTarget.wrap(tile, "gt@fluid");
        assertNotNull(target);
        assertTrue(target.acceptsFluids());
        ProcessingTestSupport.TestStore store = new ProcessingTestSupport.TestStore();
        store.put(ingot, 1);
        ProcessingTestSupport.TestFluidStore fluids = new ProcessingTestSupport.TestFluidStore();
        fluids.put(waterKey, 500);
        ProcessingEngine engine = engine(store, fluids);
        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.WAITING_FOREIGN, engine.status());
        assertNotNull(tile.meta.fillable);
        assertEquals(300, tile.meta.fillable.amount, "foreign input fluid stays untouched");
        assertEquals(lava, tile.meta.fillable.getFluid());
        assertEquals(0L, fluids.getAmount(lavaKey), "foreign input fluid is never taken as ours");
        assertEquals(500L, fluids.getAmount(waterKey), "recipe fluid is not inserted while foreign blocks");
        assertEquals(0L, store.count(key(cobble)));
        assertEquals(1L, store.count(key(ingot)));
        assertTrue(
            engine.message()
                .toLowerCase()
                .contains("foreign"),
            engine.message());

        // The player clears the foreign cobble and lava; the order resumes by itself.
        tile.meta.fillable = null;
        tile.meta.setInventorySlotContents(5, null);
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status());
        assertNotNull(tile.meta.fillable);
        assertEquals(500, tile.meta.fillable.amount);
        assertEquals(water, tile.meta.fillable.getFluid());
        assertEquals(0L, fluids.getAmount(lavaKey));
        assertEquals(0L, fluids.getAmount(waterKey));
        assertEquals(0L, store.count(key(cobble)));
        assertEquals(0L, store.count(key(ingot)));
        assertEquals(key(ingot), ItemKey.of(tile.meta.getStackInSlot(5)));

        // Simulate consumption of water and output, then verify leftovers are conserved.
        tile.meta.fillable = null;
        finishSingle(tile.meta, key(ingot), 1, stack(plate, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(1L, store.count(key(plate)));
        assertEquals(0L, fluids.getAmount(lavaKey));
        assertEquals(0L, fluids.getAmount(waterKey), "the recipe consumed the 500 mB of water");
        assertTrue(
            engine.pendingItems()
                .isEmpty());
        assertTrue(
            engine.pendingFluidItems()
                .isEmpty());
    }

    @Test
    void multiblockChoosesOneBusIgnoresCraftingBusesAndHandlesRealBuses() {
        Item ingot = item("multi_circuit_ingot");
        Item plate = item("multi_circuit_plate");
        Item shape = item("Shape_Extruder_Plate");
        Item circuit = item("programmed_circuit");
        TaughtRecipe recipe = new TaughtRecipe(
            "multi-bus",
            MULTI_TYPE,
            key(plate),
            1,
            Arrays.asList(new RecipeIngredient(key(ingot), 1, false), RecipeIngredient.tool(key(shape))),
            null,
            null,
            null,
            false,
            key(circuit, 2),
            null,
            -1,
            -1);

        FakeMultiTile tile = new FakeMultiTile();
        FakeCraftingInputBus crafting = new FakeCraftingInputBus(4);
        FakeBus small = new FakeBus(1);
        FakeBus chosen = new FakeBus(2);
        tile.meta.mInputBusses.add(crafting);
        tile.meta.mInputBusses.add(small);
        tile.meta.mInputBusses.add(chosen);
        FakeBus outputBus = new FakeBus(2);
        tile.meta.mOutputBusses.add(outputBus);
        tile.meta.mEnergyHatches.add(new Object());
        MachineTarget target = TestMultiTarget.wrap(tile, "multi-bus");
        assertNotNull(target);
        assertNull(target.refusal(recipe));

        ProcessingTestSupport.TestStore store = new ProcessingTestSupport.TestStore();
        store.put(ingot, 1);
        store.put(shape, 1);
        ProcessingEngine engine = engine(store);
        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status());
        assertTrue(allEmpty(crafting), "crafting input ME buses must not be directly fed");
        assertTrue(allEmptyNormal(small), "the too-small bus is not chosen");
        assertEquals(2, countNonCircuit(chosen));
        assertEquals(key(shape), ItemKey.of(chosen.getStackInSlot(0)));
        assertEquals(key(ingot), ItemKey.of(chosen.getStackInSlot(1)));
        ItemStack ghost = chosen.getStackInSlot(chosen.getCircuitSlot());
        assertNotNull(ghost);
        assertEquals(0, ghost.stackSize);
        assertEquals(key(circuit, 2), ItemKey.of(ghost));
        assertEquals(0L, store.count(key(shape)));
        assertEquals(0L, store.count(key(ingot)));

        // Finish: output bus only; the selected bus ghost is restored.
        chosen.setInventorySlotContents(1, null);
        outputBus.setInventorySlotContents(0, stack(plate, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(1L, store.count(key(plate)));
        assertNull(chosen.getStackInSlot(chosen.getCircuitSlot()));
        assertEquals(key(shape), ItemKey.of(chosen.getStackInSlot(0)), "tool stays in the chosen bus");

        // Only a crafting input ME bus is not a usable input bus.
        FakeMultiTile onlyCrafting = new FakeMultiTile();
        onlyCrafting.meta.mInputBusses.add(new FakeCraftingInputBus(2));
        onlyCrafting.meta.mOutputBusses.add(new FakeBus(2));
        onlyCrafting.meta.mEnergyHatches.add(new Object());
        MachineTarget crateOnly = TestMultiTarget.wrap(onlyCrafting, "only-crafting");
        String refusal = crateOnly.refusal(recipe);
        assertNotNull(refusal);
        assertTrue(refusal.contains("no_input_bus") || refusal.contains("no input bus"), refusal);

        // A real-slot input bus receives and returns the actual circuit item.
        FakeMultiTile realTile = new FakeMultiTile();
        FakeBus realBus = new FakeBus(3, false);
        realTile.meta.mInputBusses.add(realBus);
        FakeBus realOut = new FakeBus(2);
        realTile.meta.mOutputBusses.add(realOut);
        realTile.meta.mEnergyHatches.add(new Object());
        MachineTarget realTarget = TestMultiTarget.wrap(realTile, "multi-real");
        TaughtRecipe plain = new TaughtRecipe(
            "multi-real-recipe",
            MULTI_TYPE,
            key(plate),
            1,
            Collections.singletonList(new RecipeIngredient(key(ingot), 1, false)),
            null,
            null,
            null,
            false,
            key(circuit, 2),
            null,
            -1,
            -1);
        ProcessingTestSupport.TestStore realStore = new ProcessingTestSupport.TestStore();
        realStore.put(ingot, 1);
        realStore.put(stack(circuit, 1, 2));
        ProcessingEngine realEngine = engine(realStore);
        assertTrue(realEngine.start(plain, 1));
        realEngine.tick(Collections.singletonList(realTarget));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, realEngine.status());
        assertEquals(1, countOf(realBus, key(circuit, 2)));
        assertEquals(1, countOf(realBus, key(ingot)));
        assertEquals(0L, realStore.count(key(circuit, 2)));
        realBus.setInventorySlotContents(1, null);
        realOut.setInventorySlotContents(0, stack(plate, 1));
        realEngine.tick(Collections.singletonList(realTarget));
        assertEquals(ProcessingEngine.Status.DONE, realEngine.status());
        assertEquals(1L, realStore.count(key(circuit, 2)), "real circuit returned at the order end");
        assertTrue(allEmptyNormal(realBus));
    }

    @Test
    void severalCalculatorsShareOneMultiblockExclusively() {
        FakeMultiTile tile = readyMulti();
        Item ingot = item("share_ingot");
        Item plate = item("share_plate");
        TaughtRecipe recipe = new TaughtRecipe(
            "share",
            MULTI_TYPE,
            key(plate),
            1,
            Collections.singletonList(new RecipeIngredient(key(ingot), 1, false)));
        ProcessingTestSupport.TestStore store = new ProcessingTestSupport.TestStore();
        store.put(ingot, 2);
        MachineTarget firstTarget = TestMultiTarget.wrap(tile, "share-a");
        MachineTarget secondTarget = TestMultiTarget.wrap(tile, "share-b");
        ProcessingEngine first = engine(store);
        ProcessingEngine second = engine(store);
        assertTrue(first.start(recipe, 1));
        assertTrue(second.start(recipe, 1));
        first.tick(Collections.singletonList(firstTarget));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, first.status());
        second.tick(Collections.singletonList(secondTarget));
        assertEquals(ProcessingEngine.Status.WAITING_MACHINE, second.status());
        assertEquals(1L, store.count(key(ingot)), "second calculator did not double-feed the multiblock");
        FakeBus inputBus = (FakeBus) tile.meta.mInputBusses.get(0);
        assertEquals(1, countNonCircuit(inputBus));

        FakeBus outputBus = (FakeBus) tile.meta.mOutputBusses.get(0);
        inputBus.setInventorySlotContents(0, null);
        outputBus.setInventorySlotContents(0, stack(plate, 1));
        first.tick(Collections.singletonList(firstTarget));
        assertEquals(ProcessingEngine.Status.DONE, first.status());
        assertEquals(1L, store.count(key(plate)));

        second.tick(Collections.singletonList(secondTarget));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, second.status());
        assertEquals(0L, store.count(key(ingot)));
        assertEquals(1, countNonCircuit(inputBus));
        inputBus.setInventorySlotContents(0, null);
        outputBus.setInventorySlotContents(0, stack(plate, 1));
        second.tick(Collections.singletonList(secondTarget));
        assertEquals(ProcessingEngine.Status.DONE, second.status());
        assertEquals(2L, store.count(key(plate)));
    }

    @Test
    void restartAndMachineGoneRestoreGhostAndConserveItems() {
        Item ingot = item("restart_ingot");
        Item plate = item("restart_plate");
        Item circuit = item("programmed_circuit");
        FakeGtMap map = new FakeGtMap("gt.recipe.macerator", true);
        Object gtRecipe = gtRecipe(
            new ItemStack[] { stack(ingot, 1), stack(circuit, 0, 2) },
            new ItemStack[] { stack(plate, 1) },
            null,
            null,
            null,
            30,
            50);
        map.recipes.add(gtRecipe);
        TaughtRecipe recipe = convert(gtRecipe, map);

        FakeGtTile tile = new FakeGtTile(map, true, 32L);
        tile.meta.setInventorySlotContents(4, stack(circuit, 0, 7));
        MachineTarget target = GregTechMachineTarget.wrap(tile, "gt@restart");
        ProcessingTestSupport.TestStore store = new ProcessingTestSupport.TestStore();
        store.put(ingot, 1);
        ProcessingEngine engine = engine(store);
        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status());
        assertEquals(key(circuit, 2), ItemKey.of(tile.meta.getStackInSlot(4)));
        NBTTagCompound saved = engine.writeToNBT();

        ProcessingEngine reloaded = engine(store);
        reloaded.readFromNBT(saved);
        FakeGtTile reloadedTile = tile.copyForReload();
        MachineTarget reborn = GregTechMachineTarget.wrap(reloadedTile, "gt@restart");
        reloaded.tick(Collections.singletonList(reborn));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, reloaded.status());
        finishSingle(reloadedTile.meta, key(ingot), 1, stack(plate, 1));
        reloaded.tick(Collections.singletonList(reborn));
        assertEquals(ProcessingEngine.Status.DONE, reloaded.status());
        assertEquals(1L, store.count(key(plate)));
        assertEquals(key(circuit, 7), ItemKey.of(reloadedTile.meta.getStackInSlot(4)));
        assertEquals(0L, store.count(key(circuit, 2)));
        assertTrue(
            reloaded.pendingItems()
                .isEmpty());

        // Restart mid-order and cancel also restores the saved selection.
        store.put(ingot, 1);
        {
            ProcessingEngine second = engine(store);
            assertTrue(second.start(recipe, 1));
            second.tick(Collections.singletonList(reborn));
            assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, second.status());
            assertEquals(key(circuit, 2), ItemKey.of(reloadedTile.meta.getStackInSlot(4)));
            NBTTagCompound savedCancel = second.writeToNBT();
            FakeGtTile cancelTile = reloadedTile.copyForReload();
            ProcessingEngine afterRestart = engine(store);
            afterRestart.readFromNBT(savedCancel);
            MachineTarget reborn2 = GregTechMachineTarget.wrap(cancelTile, "gt@restart");
            afterRestart.tick(Collections.singletonList(reborn2));
            assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, afterRestart.status());
            assertTrue(afterRestart.cancel());
            for (int i = 0; i < 8 && !afterRestart.isFinished(); i++) {
                afterRestart.tick(Collections.singletonList(reborn2));
            }
            assertEquals(ProcessingEngine.Status.CANCELLED, afterRestart.status());
            assertEquals(key(circuit, 7), ItemKey.of(cancelTile.meta.getStackInSlot(4)));
            assertEquals(1L, store.count(key(ingot)), "cancelled input returned after restart");
            assertTrue(
                afterRestart.pendingItems()
                    .isEmpty());
        }

        // Machine taken away: ghost selection is restored without duplicating its items.
        FakeGtTile goneTile = new FakeGtTile(map, true, 32L);
        goneTile.meta.setInventorySlotContents(4, stack(circuit, 0, 7));
        MachineTarget goneTarget = GregTechMachineTarget.wrap(goneTile, "gt@gone");
        ProcessingTestSupport.TestStore goneStore = new ProcessingTestSupport.TestStore();
        goneStore.put(ingot, 1);
        ProcessingEngine goneEngine = engine(goneStore);
        assertTrue(goneEngine.start(recipe, 1));
        goneEngine.tick(Collections.singletonList(goneTarget));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, goneEngine.status());
        goneTile.invalidate();
        goneEngine.tick(Collections.singletonList(goneTarget));
        assertEquals(ProcessingEngine.Status.FAILED_MACHINE_GONE, goneEngine.status());
        assertEquals(key(circuit, 7), ItemKey.of(goneTile.meta.getStackInSlot(4)));
        assertEquals(0L, goneStore.count(key(ingot)), "gone block contents are not duplicated into storage");
        assertEquals(1, goneTile.meta.getStackInSlot(5).stackSize, "item remains in the dropped machine");
        assertTrue(
            goneEngine.pendingItems()
                .isEmpty());
    }

    @Test
    void nonGhostCircuitKindsUseRealItemsAndClearGhostWhileRunning() {
        Item ingot = item("bio_ingot");
        Item plate = item("bio_plate");
        Item bio = item("bio_circuit");
        Item breakthrough = item("breakthrough_circuit");
        Item programmed = item("programmed_circuit");
        assertFalse(GregTechRecipes.isGhostCircuitKey(key(bio)));
        assertFalse(GregTechRecipes.isGhostCircuitKey(key(breakthrough)));
        assertTrue(GregTechRecipes.isCircuitStack(stack(bio, 1)));
        assertTrue(GregTechRecipes.isCircuitStack(stack(breakthrough, 1)));
        assertTrue(GregTechRecipes.isGhostCircuitKey(key(programmed)));

        FakeGtMap map = new FakeGtMap("gt.recipe.macerator", true);
        Object gtRecipe = gtRecipe(
            new ItemStack[] { stack(ingot, 1), stack(bio, 0) },
            new ItemStack[] { stack(plate, 1) },
            null,
            null,
            null,
            30,
            50);
        map.recipes.add(gtRecipe);
        TaughtRecipe recipe = convert(gtRecipe, map);
        assertEquals(key(bio), recipe.circuit());
        assertFalse(recipe.circuitGhostable(), "the ghost slot does not accept this kind of circuit");

        FakeGtTile tile = new FakeGtTile(map, true, 32L);
        tile.meta.setInventorySlotContents(4, stack(programmed, 0, 7));
        MachineTarget target = GregTechMachineTarget.wrap(tile, "gt@bio");
        ProcessingTestSupport.TestStore store = new ProcessingTestSupport.TestStore();
        store.put(ingot, 1);
        store.put(bio, 1);
        ProcessingEngine engine = engine(store);
        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status());
        assertNull(tile.meta.getStackInSlot(4), "ghost slot is cleared for a recipe it cannot provide");
        assertEquals(key(bio), ItemKey.of(tile.meta.getStackInSlot(5)));
        assertEquals(1, tile.meta.getStackInSlot(5).stackSize);
        assertEquals(key(ingot), ItemKey.of(tile.meta.getStackInSlot(6)));
        assertEquals(0L, store.count(key(bio)));

        finishSingle(tile.meta, key(ingot), 1, stack(plate, 1));
        engine.tick(Collections.singletonList(target));
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(1L, store.count(key(bio)), "real circuit returned to storage");
        assertEquals(key(programmed, 7), ItemKey.of(tile.meta.getStackInSlot(4)));
    }

    @Test
    void plannerAndRecipeRoundTripKeepCircuitSpecialAndGtMetadata() {
        Item ingot = item("plan_ingot");
        Item plate = item("plan_plate");
        Item circuit = item("programmed_circuit");
        Item lens = item("Shape_Lens");
        Fluid water = newFluid("scc_plan_water");
        FluidKey waterKey = FluidKey.of(water, null);
        FakeGtMap map = new FakeGtMap("gt.recipe.laser", true);
        Object gtRecipe = gtRecipe(
            new ItemStack[] { stack(ingot, 1), stack(circuit, 0, 2) },
            new ItemStack[] { stack(plate, 1) },
            new FluidStack[] { fluidStack(water, 500) },
            null,
            stack(lens, 1),
            30,
            80);
        map.recipes.add(gtRecipe);
        TaughtRecipe recipe = convert(gtRecipe, map);
        assertEquals(key(circuit, 2), recipe.circuit());
        assertEquals(key(lens), recipe.specialItem());
        assertEquals(30, recipe.gtEut());
        assertEquals(80, recipe.gtDuration());

        CraftRecipe plannerRecipe = MachineRecipes.toCraftRecipe(recipe);
        assertNotNull(plannerRecipe);
        assertEquals(key(circuit, 2), ItemKey.of(plannerRecipe.getCircuit()));
        assertEquals(key(lens), ItemKey.of(plannerRecipe.getSpecialItem()));
        assertTrue(plannerRecipe.isCircuitFree());
        assertEquals(30, plannerRecipe.getGtEut());
        assertEquals(80, plannerRecipe.getGtDuration());
        TaughtRecipe roundtrip = MachineRecipes.fromCraftRecipe(plannerRecipe);
        assertNotNull(roundtrip);
        assertEquals(recipe.circuit(), roundtrip.circuit());
        assertEquals(recipe.specialItem(), roundtrip.specialItem());
        assertEquals(30, roundtrip.gtEut());
        assertEquals(80, roundtrip.gtDuration());
        TaughtRecipe nbt = RecipeNbt.readRecipe(RecipeNbt.writeRecipe(recipe));
        assertNotNull(nbt);
        assertEquals(recipe.circuit(), nbt.circuit());
        assertEquals(recipe.specialItem(), nbt.specialItem());
        assertEquals(30, nbt.gtEut());
        assertEquals(80, nbt.gtDuration());

        MachineRecipeSource source = new MachineRecipeSource(RecipeSource.empty(), Collections.singletonList(recipe));
        Map<ItemKey, Long> freeStock = new LinkedHashMap<ItemKey, Long>();
        freeStock.put(key(ingot), 1L);
        freeStock.put(key(lens), 1L);
        ProcessingTestSupport.TestFluidStore fluids = new ProcessingTestSupport.TestFluidStore();
        fluids.put(waterKey, 500);
        CraftPlan free = CraftPlanner.plan(
            stack(plate, 1),
            1L,
            freeStock,
            source,
            fluids,
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            Collections.singleton(recipe.machineType()));
        assertTrue(free.isPossible(), "missing=" + free.getMissingItems());
        assertFalse(
            free.getItemsTaken()
                .containsKey(key(circuit, 2)));
        assertEquals(
            1L,
            free.getItemsTaken()
                .get(key(ingot))
                .longValue());

        CraftPlan missingCircuit = CraftPlanner.plan(stack(plate, 1), 1L, freeStock, source, fluids, FluidOption.AUTO);
        assertFalse(missingCircuit.isPossible());
        assertTrue(
            missingCircuit.getMissingItems()
                .containsKey(key(circuit, 2)));

        Map<ItemKey, Long> wrongStock = new LinkedHashMap<ItemKey, Long>(freeStock);
        wrongStock.put(key(circuit, 1), 1L);
        CraftPlan wrong = CraftPlanner.plan(stack(plate, 1), 1L, wrongStock, source, fluids, FluidOption.AUTO);
        assertFalse(wrong.isPossible());
        assertTrue(
            wrong.getMissingItems()
                .containsKey(key(circuit, 2)));
        assertFalse(
            wrong.getMissingItems()
                .containsKey(key(circuit, 1)));

        Map<ItemKey, Long> fullStock = new LinkedHashMap<ItemKey, Long>(wrongStock);
        fullStock.put(key(circuit, 2), 1L);
        CraftPlan withCircuit = CraftPlanner.plan(stack(plate, 1), 1L, fullStock, source, fluids, FluidOption.AUTO);
        assertTrue(withCircuit.isPossible(), "missing=" + withCircuit.getMissingItems());
        assertEquals(
            1L,
            withCircuit.getItemsTaken()
                .get(key(ingot))
                .longValue());

        Map<ItemKey, Long> noLens = new LinkedHashMap<ItemKey, Long>();
        noLens.put(key(ingot), 1L);
        noLens.put(key(circuit, 2), 1L);
        CraftPlan missingSpecial = CraftPlanner.plan(stack(plate, 1), 1L, noLens, source, fluids, FluidOption.AUTO);
        assertFalse(missingSpecial.isPossible());
        assertTrue(
            missingSpecial.getMissingItems()
                .containsKey(key(lens)));

        NetworkMachines.Info info = new NetworkMachines.Info();
        info.addMachineType(recipe.machineType());
        info.addSelectableCircuitType(recipe.machineType());
        assertTrue(
            info.selectableCircuitTypes()
                .contains(recipe.machineType()));
    }

    @Test
    void randomPrepareAndCancelSequencesConserveEveryRealItemAndFluid() {
        Item ingot = item("random_ingot");
        Item plate = item("random_plate");
        Item gear = item("random_gear");
        Item circuit = item("programmed_circuit");
        Item lens = item("Shape_Lens");
        Item oldMould = item("random_mould");
        Item cobble = item("random_cobble");
        Item shape = item("Shape_Extruder_Plate");
        Fluid water = newFluid("scc_random_water");
        FluidKey waterKey = FluidKey.of(water, null);

        SimpleMap ghostMap = new SimpleMap("gt.recipe.macerator");
        SimpleMap realMap = new SimpleMap("gt.recipe.macerator");
        FakeGtTile ghostTile = new FakeGtTile(ghostMap, true, 32L);
        FakeGtTile realTile = new FakeGtTile(realMap, false, 32L);
        ghostTile.meta.setInventorySlotContents(3, stack(oldMould, 1));
        ghostTile.meta.setInventorySlotContents(4, stack(circuit, 0, 7));
        ghostTile.meta.setInventorySlotContents(5, stack(cobble, 2));
        realTile.meta.setInventorySlotContents(5, stack(cobble, 1));
        MachineTarget ghostTarget = GregTechMachineTarget.wrap(ghostTile, "gt@random-ghost");
        MachineTarget realTarget = GregTechMachineTarget.wrap(realTile, "gt@random-real");

        ProcessingTestSupport.TestStore store = new ProcessingTestSupport.TestStore();
        store.put(ingot, 20);
        store.put(stack(circuit, 20, 2));
        store.put(lens, 20);
        store.put(shape, 20);
        ProcessingTestSupport.TestFluidStore fluids = new ProcessingTestSupport.TestFluidStore();
        fluids.put(waterKey, 100000);
        List<TaughtRecipe> recipes = new ArrayList<TaughtRecipe>();
        recipes.add(
            new TaughtRecipe(
                "random-none",
                "gregtech:" + ghostMap.unlocalizedName,
                key(plate),
                1,
                Collections.singletonList(new RecipeIngredient(key(ingot), 1, false))));
        recipes.add(
            new TaughtRecipe(
                "random-ghost",
                "gregtech:" + ghostMap.unlocalizedName,
                key(gear),
                1,
                Collections.singletonList(new RecipeIngredient(key(ingot), 1, false)),
                null,
                null,
                null,
                false,
                key(circuit, 2),
                null,
                -1,
                -1));
        recipes.add(
            new TaughtRecipe(
                "random-real",
                "gregtech:" + realMap.unlocalizedName,
                key(plate),
                1,
                Collections.singletonList(new RecipeIngredient(key(ingot), 1, false)),
                null,
                null,
                null,
                false,
                key(circuit, 2),
                null,
                -1,
                -1));
        recipes.add(
            new TaughtRecipe(
                "random-special",
                "gregtech:" + ghostMap.unlocalizedName,
                key(plate),
                1,
                Collections.singletonList(new RecipeIngredient(key(ingot), 1, false)),
                null,
                null,
                null,
                false,
                null,
                key(lens),
                -1,
                -1));
        recipes.add(
            new TaughtRecipe(
                "random-tool",
                "gregtech:" + ghostMap.unlocalizedName,
                key(plate),
                1,
                Arrays.asList(new RecipeIngredient(key(ingot), 1, false), RecipeIngredient.tool(key(shape)))));
        recipes.add(
            new TaughtRecipe(
                "random-fluid",
                "gregtech:" + ghostMap.unlocalizedName,
                key(plate),
                1,
                Collections.singletonList(new RecipeIngredient(key(ingot), 1, false)),
                Collections.singletonList(new RecipeFluid(waterKey, 500)),
                null,
                null,
                false));

        int initialItems = totalRealItems(store, ghostTile.meta, realTile.meta);
        long initialFluid = totalFluid(fluids, ghostTile.meta, realTile.meta);
        Random random = new Random(20261227L);
        for (int i = 0; i < 80; i++) {
            boolean useGhostMachine = random.nextBoolean();
            TaughtRecipe recipe = recipes.get(random.nextInt(recipes.size()));
            MachineTarget target = useGhostMachine ? ghostTarget : realTarget;
            ProcessingEngine engine = engine(store, fluids);
            if (!engine.start(recipe, 1)) {
                continue;
            }
            engine.tick(Collections.singletonList(target));
            if (engine.status() == ProcessingEngine.Status.WAITING_OUTPUT) {
                engine.cancel();
            }
            for (int tick = 0; tick < 8 && !engine.isFinished(); tick++) {
                engine.tick(Collections.singletonList(target));
            }
            if (!engine.isFinished()) {
                engine.cancel();
                for (int tick = 0; tick < 8 && !engine.isFinished(); tick++) {
                    engine.tick(Collections.singletonList(target));
                }
            }
            assertTrue(engine.isFinished(), "engine stopped iter " + i);
            assertTrue(
                engine.pendingItems()
                    .isEmpty(),
                "pending items at iter " + i);
            assertTrue(
                engine.pendingFluidItems()
                    .isEmpty(),
                "pending fluids at iter " + i);
            assertEquals(initialItems, totalRealItems(store, ghostTile.meta, realTile.meta), "items iter " + i);
            assertEquals(initialFluid, totalFluid(fluids, ghostTile.meta, realTile.meta), "fluid iter " + i);
            if (useGhostMachine) {
                assertEquals(key(circuit, 7), ItemKey.of(ghostTile.meta.getStackInSlot(4)), "ghost iter " + i);
            } else {
                assertNull(realTile.meta.getStackInSlot(4), "real machine has no ghost slot iter " + i);
            }
        }
    }

    private static FakeMultiTile readyMulti() {
        FakeMultiTile tile = new FakeMultiTile();
        tile.meta.mInputBusses.add(new FakeBus(2));
        tile.meta.mOutputBusses.add(new FakeBus(2));
        tile.meta.mInputHatches.add(new FakeHatch(8000));
        tile.meta.mOutputHatches.add(new FakeHatch(8000));
        tile.meta.mEnergyHatches.add(new Object());
        return tile;
    }

    private static int countOf(FakeBus bus, ItemKey key) {
        int count = 0;
        for (int i = 0; i < bus.getSizeInventory(); i++) {
            ItemStack stack = bus.getStackInSlot(i);
            if (stack != null && key.matches(stack)) {
                count += stack.stackSize;
            }
        }
        return count;
    }

    private static int countNonCircuit(FakeBus bus) {
        int count = 0;
        for (int i = 0; i < bus.getSizeInventory(); i++) {
            ItemStack stack = bus.getStackInSlot(i);
            if (stack != null && stack.stackSize > 0) {
                count += stack.stackSize;
            }
        }
        return count;
    }

    private static boolean allEmpty(FakeBus bus) {
        for (int i = 0; i < bus.getSizeInventory(); i++) {
            if (bus.getStackInSlot(i) != null) {
                return false;
            }
        }
        return true;
    }

    private static boolean allEmptyNormal(FakeBus bus) {
        for (int i = 0; i < bus.normalSlots(); i++) {
            if (bus.getStackInSlot(i) != null) {
                return false;
            }
        }
        return true;
    }

    /** Class name deliberately contains CraftingInput: the adapter must ignore it as a feed bus. */
    private static final class FakeCraftingInputBus extends FakeBus {

        FakeCraftingInputBus(int normalSlots) {
            super(normalSlots);
        }
    }

    private static final class SimpleMap {

        public final String unlocalizedName;

        SimpleMap(String unlocalizedName) {
            this.unlocalizedName = unlocalizedName;
        }
    }

    private static final class FakeGtMap {

        public final String unlocalizedName;
        public final boolean specialSensitive;
        public final List<Object> recipes = new ArrayList<Object>();

        FakeGtMap(String unlocalizedName, boolean specialSensitive) {
            this.unlocalizedName = unlocalizedName;
            this.specialSensitive = specialSensitive;
        }

        public int getAmperage() {
            return 1;
        }

        public FakeQuery findRecipeQuery() {
            return new FakeQuery(this);
        }
    }

    private static final class FakeQuery {

        private final FakeGtMap map;
        private ItemStack[] items = new ItemStack[0];
        private FluidStack[] fluids = new FluidStack[0];
        private ItemStack specialSlot;
        private long voltage = Long.MAX_VALUE;

        FakeQuery(FakeGtMap map) {
            this.map = map;
        }

        public FakeQuery items(ItemStack... value) {
            this.items = value == null ? new ItemStack[0] : value;
            return this;
        }

        public FakeQuery fluids(FluidStack... value) {
            this.fluids = value == null ? new FluidStack[0] : value;
            return this;
        }

        public FakeQuery specialSlot(ItemStack value) {
            this.specialSlot = value;
            return this;
        }

        public FakeQuery voltage(long value) {
            this.voltage = value;
            return this;
        }

        public FakeQuery cachedRecipe(Object ignored) {
            return this;
        }

        public Object find() {
            for (Object recipe : map.recipes) {
                if (!Boolean.TRUE.equals(field(recipe, "mEnabled")) || Boolean.TRUE.equals(field(recipe, "mHidden"))
                    || Boolean.TRUE.equals(field(recipe, "mFakeRecipe"))) {
                    continue;
                }
                int eut = GregTechRecipes.intField(recipe, "mEUt", 0);
                long maxPower = voltage <= 0 ? 0L
                    : (voltage > Long.MAX_VALUE / Math.max(1, map.getAmperage()) ? Long.MAX_VALUE
                        : voltage * Math.max(1, map.getAmperage()));
                if (eut > maxPower) {
                    continue;
                }
                if (!itemsMatch(recipe)) {
                    continue;
                }
                if (!fluidsMatch(recipe)) {
                    continue;
                }
                if (map.specialSensitive && !specialMatches(recipe)) {
                    continue;
                }
                return recipe;
            }
            return null;
        }

        private boolean itemsMatch(Object recipe) {
            Object raw = field(recipe, "mInputs");
            if (!(raw instanceof ItemStack[])) {
                return true;
            }
            for (ItemStack required : (ItemStack[]) raw) {
                if (required == null || required.getItem() == null) {
                    continue;
                }
                ItemKey requiredKey = ItemKey.of(required);
                if (required.stackSize <= 0) {
                    if (!contains(requiredKey)) {
                        return false;
                    }
                } else {
                    int have = 0;
                    for (ItemStack available : items) {
                        if (available != null && available.getItem() != null
                            && available.stackSize > 0
                            && requiredKey.equals(ItemKey.of(available))) {
                            have += available.stackSize;
                        }
                    }
                    if (have < required.stackSize) {
                        return false;
                    }
                }
            }
            return true;
        }

        private boolean contains(ItemKey key) {
            for (ItemStack available : items) {
                if (available != null && available.getItem() != null && key.equals(ItemKey.of(available))) {
                    return true;
                }
            }
            return false;
        }

        private boolean fluidsMatch(Object recipe) {
            Object raw = field(recipe, "mFluidInputs");
            if (!(raw instanceof FluidStack[])) {
                return true;
            }
            for (FluidStack required : (FluidStack[]) raw) {
                if (required == null || required.getFluid() == null) {
                    continue;
                }
                FluidKey requiredKey = FluidKey.of(required.getFluid(), required.tag);
                int have = 0;
                for (FluidStack available : fluids) {
                    if (available != null && available.getFluid() != null
                        && requiredKey.equals(FluidKey.of(available.getFluid(), available.tag))) {
                        have += available.amount;
                    }
                }
                if (have < required.amount) {
                    return false;
                }
            }
            return true;
        }

        private boolean specialMatches(Object recipe) {
            Object raw = field(recipe, "mSpecialItems");
            if (!(raw instanceof ItemStack)) {
                return true;
            }
            ItemStack required = (ItemStack) raw;
            if (required.getItem() == null) {
                return true;
            }
            if (specialSlot == null || specialSlot.getItem() == null) {
                return false;
            }
            return ItemKey.of(required)
                .equals(ItemKey.of(specialSlot));
        }
    }

    private static final class FakeGtTile extends TileEntity {

        final FakeGtMeta meta;

        FakeGtTile(Object map, boolean selectable, long voltage) {
            this.meta = new FakeGtMeta(map, selectable, voltage);
        }

        public Object getMetaTileEntity() {
            return meta;
        }

        FakeGtTile copyForReload() {
            FakeGtTile copy = new FakeGtTile(meta.map, meta.selectable, meta.voltage);
            copy.meta.mProgresstime = meta.mProgresstime;
            copy.meta.mMaxProgresstime = meta.mMaxProgresstime;
            copy.meta.mOutputBlocked = meta.mOutputBlocked;
            copy.meta.fillable = meta.fillable;
            copy.meta.drainable = meta.drainable;
            for (int i = 0; i < meta.getSizeInventory(); i++) {
                ItemStack stack = meta.getStackInSlot(i);
                copy.meta.setInventorySlotContents(i, stack == null ? null : stack.copy());
            }
            return copy;
        }
    }

    private static final class FakeGtMeta implements IInventory {

        final Object map;
        final boolean selectable;
        final long voltage;
        public final int mInputSlotCount = 3;
        public final ItemStack[] mOutputItems = new ItemStack[2];
        public int mProgresstime;
        public int mMaxProgresstime;
        public int mOutputBlocked;
        FluidStack fillable;
        FluidStack drainable;
        private final ItemStack[] slots = new ItemStack[12];

        FakeGtMeta(Object map, boolean selectable, long voltage) {
            this.map = map;
            this.selectable = selectable;
            this.voltage = voltage;
        }

        public Object getRecipeMap() {
            return map;
        }

        public int getInputSlot() {
            return 5;
        }

        public int getOutputSlot() {
            return 8;
        }

        public int getSpecialSlotIndex() {
            return 3;
        }

        public int getCircuitSlot() {
            return 4;
        }

        public boolean allowSelectCircuit() {
            return selectable;
        }

        public long maxEUInput() {
            return voltage;
        }

        public FluidStack getFillableStack() {
            return fillable;
        }

        public FluidStack setFillableStack(FluidStack stack) {
            fillable = stack;
            return stack;
        }

        public FluidStack getDrainableStack() {
            return drainable;
        }

        public FluidStack setDrainableStack(FluidStack stack) {
            drainable = stack;
            return stack;
        }

        @Override
        public int getSizeInventory() {
            return slots.length;
        }

        @Override
        public ItemStack getStackInSlot(int index) {
            return slots[index];
        }

        @Override
        public ItemStack decrStackSize(int index, int count) {
            ItemStack current = slots[index];
            if (current == null) {
                return null;
            }
            if (current.stackSize <= count) {
                slots[index] = null;
                return current;
            }
            ItemStack taken = current.splitStack(count);
            if (current.stackSize <= 0) {
                slots[index] = null;
            }
            return taken;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int index) {
            return null;
        }

        @Override
        public void setInventorySlotContents(int index, ItemStack stack) {
            slots[index] = stack;
        }

        @Override
        public String getInventoryName() {
            return "gt_circuit_test";
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }

        @Override
        public int getInventoryStackLimit() {
            return 64;
        }

        @Override
        public void markDirty() {}

        @Override
        public boolean isUseableByPlayer(EntityPlayer player) {
            return true;
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int index, ItemStack stack) {
            return true;
        }
    }
}
