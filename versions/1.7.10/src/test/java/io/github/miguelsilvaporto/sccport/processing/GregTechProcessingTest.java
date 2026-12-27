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
        assertEquals(0L, taught.consumedPerRun(key(circuit)), "circuit with size 0 is a tool");
        assertTrue(
            taught.toolKeys()
                .contains(key(shape)));
        assertTrue(
            taught.toolKeys()
                .contains(key(circuit)));
        assertEquals(Arrays.asList(key(shape), key(circuit)), taught.toolKeys());

        // The real GT recipe also reaches the order planner as a machine recipe with tools.
        CraftRecipe plannerRecipe = MachineRecipes.toCraftRecipe(taught);
        assertNotNull(plannerRecipe);
        assertTrue(plannerRecipe.isMachineRecipe());
        assertEquals("gregtech:gt.recipe.extruder", plannerRecipe.getMachineType());
        assertEquals(100, plannerRecipe.getDurationTicks());
        assertEquals(24L, plannerRecipe.getEuPerTick());
        assertEquals(
            2,
            plannerRecipe.getTools()
                .size());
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
        assertNotNull(tile.meta.slots[5], "ingredients go to GT input slots starting at 5");
        assertEquals(key(shape), ItemKey.of(tile.meta.slots[3]), "shape goes to special slot 3");
        assertEquals(0L, store.count(key(shape)), "tool is in the machine");

        // The machine runs (busy) and then places the result in output slot 7.
        tile.meta.mMaxProgresstime = 10;
        tile.meta.mProgresstime = 5;
        engine.tick(Arrays.<MachineTarget>asList(target));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status());
        assertEquals(0L, store.count(key(plate)));
        tile.meta.mMaxProgresstime = 0;
        tile.meta.mProgresstime = 0;
        tile.meta.slots[5] = null;
        tile.meta.slots[7] = stack(plate, 1);
        engine.tick(Arrays.<MachineTarget>asList(target));
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(1L, store.count(key(plate)));
        assertNull(tile.meta.slots[7], "only the output slot is taken");
        assertEquals(key(shape), ItemKey.of(tile.meta.slots[3]), "the shape tool stays in slot 3");

        // Next recipe needs a mould instead: old shape must go back first, mould goes to slot 3.
        TaughtRecipe second = new TaughtRecipe(
            "mold",
            target.machineType(),
            key(output),
            1,
            Arrays.asList(new RecipeIngredient(key(ingot), 1, false), new RecipeIngredient(key(mould), 1, true)));
        store.put(ingot, 1)
            .put(mould, 1);
        machineReset(tile);
        assertTrue(engine.start(second, 1));
        engine.tick(Arrays.<MachineTarget>asList(target));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status());
        assertEquals(key(mould), ItemKey.of(tile.meta.slots[3]), "the mould replaces the shape in slot 3");
        assertEquals(1L, store.count(key(shape)), "old shape came back to storage");
        assertEquals(0L, store.count(key(mould)));
        // Circuit slot 4 is a separate tool slot and is free.
        assertNull(tile.meta.slots[4]);
    }

    private static void machineReset(GtTile tile) {
        tile.meta.mMaxProgresstime = 0;
        tile.meta.mProgresstime = 0;
        tile.meta.mOutputBlocked = 0;
        for (int i = 0; i < tile.meta.slots.length; i++) {
            if (i != 3) {
                tile.meta.slots[i] = null;
            }
        }
    }
}
