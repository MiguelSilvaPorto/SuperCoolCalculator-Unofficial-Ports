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
import java.util.Arrays;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.TestStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import sun.misc.Unsafe;

/**
 * GregTech side of rules 1-4: real GTRecipe objects are read with shapes/moulds/circuits as
 * tools, and the Extruder/Forming Press slot layout (special slot 3, circuit slot 4, inputs
 * from 5, outputs after) is driven through the adapter.
 */
class GregTechProcessingTest {

    private static final Unsafe UNSAFE;

    static {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            UNSAFE = (Unsafe) field.get(null);
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @Test
    void realGtRecipeWithShapeAndMouldIsReadWithToolsNotConsumed() throws Exception {
        Class<?> recipeClass = Class.forName("gregtech.api.util.GTRecipe");
        Object recipe = UNSAFE.allocateInstance(recipeClass);
        Item plate = item("steel_plate");
        Item ingot = item("steel_ingot");
        Item shape = item("Shape_Mold_Plate");
        Item circuit = item("programmed_circuit");

        set(recipe, "mInputs", new ItemStack[] { stack(ingot, 1), stack(shape, 1), stack(circuit, 0) });
        set(recipe, "mOutputs", new ItemStack[] { stack(plate, 1) });
        set(recipe, "mOutputChances", new int[] { 10000 });
        set(recipe, "mFluidInputs", null);
        set(recipe, "mFluidOutputs", null);
        set(recipe, "mEnabled", Boolean.TRUE);
        set(recipe, "mHidden", Boolean.FALSE);
        set(recipe, "mFakeRecipe", Boolean.FALSE);
        set(recipe, "mSpecialValue", Integer.valueOf(0));
        set(recipe, "mDuration", Integer.valueOf(100));
        set(recipe, "mEUt", Integer.valueOf(24));

        TaughtRecipe taught = GregTechRecipes.convert(recipe, "gregtech:gt.recipe.extruder", "extruder");
        assertNotNull(taught, "the real GTRecipe is understood");
        assertEquals("gregtech:gt.recipe.extruder", taught.machineType());
        assertEquals(key(plate), taught.output());
        assertEquals(1, taught.outputCount());
        assertEquals(100, taught.durationTicks());
        assertEquals(24L, taught.euPerTick());
        assertEquals(1, taught.consumedPerRun(key(ingot)), "steel ingot is consumed");
        assertEquals(0L, taught.consumedPerRun(key(shape)), "shape is a tool, never consumed");
        assertEquals(0L, taught.consumedPerRun(key(circuit)), "circuit with size 0 is not consumed");
        assertTrue(
            taught.toolKeys()
                .contains(key(shape)));
        assertFalse(
            taught.toolKeys()
                .contains(key(circuit)),
            "the circuit is carried separately from regular tools");
        assertEquals(Arrays.asList(key(shape)), taught.toolKeys());
        assertEquals(key(circuit), taught.circuit());
        assertTrue(taught.circuitGhostable());

        // The real GT recipe also reaches the order planner as a machine recipe with tools.
        CraftRecipe plannerRecipe = MachineRecipes.toCraftRecipe(taught);
        assertNotNull(plannerRecipe);
        assertTrue(plannerRecipe.isMachineRecipe());
        assertEquals("gregtech:gt.recipe.extruder", plannerRecipe.getMachineType());
        assertEquals(100, plannerRecipe.getDurationTicks());
        assertEquals(24L, plannerRecipe.getEuPerTick());
        assertEquals(
            1,
            plannerRecipe.getTools()
                .size());
        assertNotNull(plannerRecipe.getCircuit());
        assertEquals(key(circuit), ItemKey.of(plannerRecipe.getCircuit()));
        assertTrue(plannerRecipe.isCircuitFree());
        MachineRecipeSource source = new MachineRecipeSource(
            RecipeSource.empty(),
            java.util.Collections.singletonList(taught));
        java.util.Map<ItemKey, Long> stock = new java.util.LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), 1L);
        stock.put(key(shape), 1L);
        stock.put(key(circuit), 1L);
        CraftPlan plan = CraftPlanner.plan(stack(plate, 1), 1L, stock, source, FluidStore.empty(), FluidOption.AUTO);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertEquals(
            1,
            plan.getSteps()
                .size());
        assertEquals(
            1L,
            plan.getItemsTaken()
                .get(key(ingot))
                .longValue());
        assertFalse(
            plan.getItemsTaken()
                .containsKey(key(shape)),
            "shape tool not consumed");
        assertFalse(
            plan.getItemsTaken()
                .containsKey(key(circuit)),
            "circuit tool not consumed");
        assertEquals(
            1L,
            plan.getItemsLeft()
                .get(key(plate))
                .longValue());

        // A machine with a selectable circuit slot does not need the circuit item at all.
        java.util.Map<ItemKey, Long> withoutCircuit = new java.util.LinkedHashMap<ItemKey, Long>();
        withoutCircuit.put(key(ingot), 1L);
        withoutCircuit.put(key(shape), 1L);
        CraftPlan free = CraftPlanner.plan(
            stack(plate, 1),
            1L,
            withoutCircuit,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            java.util.Collections.<ItemKey>emptyList(),
            java.util.Collections.<ItemKey, Long>emptyMap(),
            java.util.Collections.<ItemKey>emptySet(),
            java.util.Collections.singleton("gregtech:gt.recipe.extruder"));
        assertTrue(free.isPossible(), "missing=" + free.getMissingItems());
        CraftPlan needsCircuit = CraftPlanner
            .plan(stack(plate, 1), 1L, withoutCircuit, source, FluidStore.empty(), FluidOption.AUTO);
        assertFalse(needsCircuit.isPossible());
        assertTrue(
            needsCircuit.getMissingItems()
                .containsKey(key(circuit)),
            "without a selectable circuit slot, the exact circuit is missing");

        // A chance output must not be promised to the planner.
        set(recipe, "mOutputChances", new int[] { 5000 });
        assertNull(GregTechRecipes.convert(recipe, "gregtech:gt.recipe.extruder", "extruder"));

        // Moulds are tools too, recognised by their real GT item names.
        Item mould = item("Shape_Mold_Gear");
        assertTrue(GregTechRecipes.isToolStack(stack(mould, 1)));
        assertTrue(GregTechRecipes.isToolStack(stack(ingot, 0)));
        assertFalse(GregTechRecipes.isToolStack(stack(ingot, 1)));
    }

    private static void set(Object target, String name, Object value) throws Exception {
        Field field = target.getClass()
            .getField(name);
        field.set(target, value);
    }

    // A minimal stand-in for the real GT tile + meta with the real Extruder slot layout.
    private static final class GtRecipeMap {

        public final String unlocalizedName = "gt.recipe.extruder";
    }

    public static final class GtTile {

        public final GtMeta meta = new GtMeta();
        public long storedEu;
        public long capacityEu;
        public long inputVoltage;
        public long inputAmperage = 1L;

        public Object getMetaTileEntity() {
            return meta;
        }

        public long getStoredEU() {
            return storedEu;
        }

        public long getEUCapacity() {
            return capacityEu;
        }

        public long getInputVoltage() {
            return inputVoltage;
        }

        public long getInputAmperage() {
            return inputAmperage;
        }
    }

    public static final class GtMeta implements IInventory {

        public final GtRecipeMap map = new GtRecipeMap();
        public final int mInputSlotCount = 2;
        public final ItemStack[] mOutputItems = new ItemStack[2];
        public int mProgresstime;
        public int mMaxProgresstime;
        public int mOutputBlocked;
        private final ItemStack[] slots = new ItemStack[10];

        public Object getRecipeMap() {
            return map;
        }

        public int getInputSlot() {
            return 5;
        }

        public int getOutputSlot() {
            return 7;
        }

        public int getSpecialSlotIndex() {
            return 3;
        }

        public int getCircuitSlot() {
            return 4;
        }

        public boolean allowSelectCircuit() {
            return true;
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
            return "gt";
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

    @Test
    void machineTargetReportsVoltageAndPowerToThePlanner() {
        GtTile tile = new GtTile();
        GregTechMachineTarget target = GregTechMachineTarget.wrap(tile, "gt@power");
        assertNotNull(target);
        assertEquals(32L, target.voltage(), "unknown voltage defaults to LV");
        assertTrue(target.powered(), "unknown power defaults to powered");
        tile.capacityEu = 1000L;
        tile.inputVoltage = 128L;
        tile.storedEu = 0L;
        assertEquals(128L, target.voltage());
        assertFalse(target.powered(), "an empty buffer is a machine without power");
        tile.storedEu = 100L;
        assertTrue(target.powered());
    }

    @Test
    void extruderAndFormingPressSlotsPutShapesAndMouldsInToolsAndOutputOnlyAtEnd() {
        Item ingot = item("gt_ingot");
        Item plate = item("gt_plate");
        Item shape = item("Shape_Extruder_Plate");
        Item mould = item("Shape_Mold_Gear");
        Item output = item("gt_gear");
        GtTile tile = new GtTile();
        GregTechMachineTarget target = GregTechMachineTarget.wrap(tile, "gt@1,2,3");
        assertNotNull(target);
        assertEquals("gregtech:gt.recipe.extruder", target.machineType());

        TaughtRecipe recipe = new TaughtRecipe(
            "extrude",
            target.machineType(),
            key(plate),
            1,
            Arrays.asList(new RecipeIngredient(key(ingot), 1, false), new RecipeIngredient(key(shape), 1, true)));
        TestStore store = new TestStore().put(ingot, 1)
            .put(shape, 1);
        ProcessingEngine engine = new ProcessingEngine(store);
        assertTrue(engine.start(recipe, 1));
        engine.tick(Arrays.<MachineTarget>asList(target));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status());
        assertEquals(1, target.countIngredient(key(ingot)));
        assertNotNull(tile.meta.slots[5], "tools and ingredients go to GT input slots starting at 5");
        assertEquals(key(shape), ItemKey.of(tile.meta.slots[5]), "kept shape goes to an input slot");
        assertEquals(key(ingot), ItemKey.of(tile.meta.slots[6]), "consumed ingredient goes to the next input slot");
        assertNull(tile.meta.slots[3], "the special slot is only used by special-slot recipe items");
        assertEquals(0L, store.count(key(shape)), "tool is in the machine");
        assertEquals(0L, store.count(key(ingot)), "ingredient is in the machine");

        // The machine runs (busy) and then places the result in output slot 7.
        tile.meta.mMaxProgresstime = 10;
        tile.meta.mProgresstime = 5;
        engine.tick(Arrays.<MachineTarget>asList(target));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status());
        assertEquals(0L, store.count(key(plate)));
        tile.meta.mMaxProgresstime = 0;
        tile.meta.mProgresstime = 0;
        tile.meta.slots[6] = null;
        tile.meta.slots[7] = stack(plate, 1);
        engine.tick(Arrays.<MachineTarget>asList(target));
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(1L, store.count(key(plate)));
        assertNull(tile.meta.slots[7], "only the output slot is taken");
        assertEquals(key(shape), ItemKey.of(tile.meta.slots[5]), "the shape tool stays in its input slot");

        // Next recipe needs a mould instead: old shape must go back first, mould goes to the input slot.
        TaughtRecipe second = new TaughtRecipe(
            "mold",
            target.machineType(),
            key(output),
            1,
            Arrays.asList(new RecipeIngredient(key(ingot), 1, false), new RecipeIngredient(key(mould), 1, true)));
        store.put(ingot, 1)
            .put(mould, 1);
        tile.meta.mMaxProgresstime = 0;
        tile.meta.mProgresstime = 0;
        tile.meta.mOutputBlocked = 0;
        assertTrue(engine.start(second, 1));
        engine.tick(Arrays.<MachineTarget>asList(target));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status());
        assertEquals(key(mould), ItemKey.of(tile.meta.slots[5]), "the mould replaces the shape in the input slot");
        assertEquals(key(ingot), ItemKey.of(tile.meta.slots[6]), "the new ingredient is in the input slot");
        assertEquals(1L, store.count(key(shape)), "old shape came back to storage");
        assertEquals(0L, store.count(key(mould)));
        assertNull(tile.meta.slots[3], "the special slot remains unused for regular input tools");
        // Circuit slot 4 is a selectable ghost slot and stays empty for a recipe without a circuit.
        assertNull(tile.meta.slots[4]);
    }

    @Test
    void singleBlockReportsOutputFullAndPowerStallReasons() {
        Item ingot = item("stall_single_ingot");
        Item plate = item("stall_single_plate");
        GtTile tile = new GtTile();
        GregTechMachineTarget target = GregTechMachineTarget.wrap(tile, "gt@stall");
        assertNotNull(target);
        TaughtRecipe recipe = new TaughtRecipe(
            "stall_single",
            target.machineType(),
            key(plate),
            1,
            Arrays.asList(RecipeIngredient.of(stack(ingot, 1), 1)));
        tile.meta.mOutputBlocked = 1;
        assertTrue(
            target.stallReason(recipe)
                .toLowerCase()
                .contains("output is full"));
        tile.meta.mOutputBlocked = 0;
        tile.meta.mMaxProgresstime = 20;
        tile.meta.mProgresstime = 0;
        assertTrue(
            target.stallReason(recipe)
                .toLowerCase()
                .contains("power"));
        tile.meta.mProgresstime = 5;
        assertNull(target.stallReason(recipe));
    }

    /**
     * MTEBasicMachine counts mOutputBlocked up from the moment a new recipe finds no room until the output is
     * empty again. It does not run meanwhile, so the result may be taken, and has to be.
     */
    @Test
    void aMachineStoppedByAFullOutputIsEmptiedAndARunningOneIsNot() {
        Item plate = item("blocked_plate");
        GtTile tile = new GtTile();
        TestStore store = new TestStore();
        ProcessingEngine engine = new ProcessingEngine(store);
        tile.meta.slots[7] = stack(plate, 64);
        tile.meta.mOutputBlocked = 301;
        tile.meta.mMaxProgresstime = 20;
        tile.meta.mProgresstime = 5;
        engine.tick(Arrays.<MachineTarget>asList(GregTechMachineTarget.wrap(tile, "gt@blocked")));
        assertEquals(0L, store.count(key(plate)), "it still works on the last item");
        tile.meta.mMaxProgresstime = 0;
        tile.meta.mProgresstime = 0;
        engine.tick(Arrays.<MachineTarget>asList(GregTechMachineTarget.wrap(tile, "gt@blocked")));
        assertEquals(64L, store.count(key(plate)));
        assertNull(tile.meta.slots[7]);
    }
}
