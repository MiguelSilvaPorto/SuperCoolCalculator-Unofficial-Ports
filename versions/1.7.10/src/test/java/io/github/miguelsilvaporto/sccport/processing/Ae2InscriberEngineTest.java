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

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import appeng.api.features.InscriberProcessType;
import appeng.core.features.registries.entries.InscriberRecipe;
import appeng.tile.inventory.AppEngInternalInventory;
import appeng.tile.misc.TileInscriber;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.TestStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import sun.misc.Unsafe;

/** Rules 1-6 exercised with the real AE2 Inscriber class and its real 4-slot inventory. */
class Ae2InscriberEngineTest {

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

    private static TileInscriber inscriber() throws Exception {
        TileInscriber tile;
        try {
            tile = new TileInscriber();
        } catch (Throwable unavailableApi) {
            // Unit tests do not boot Forge/AE2; the real class with its real inventory still works.
            tile = (TileInscriber) UNSAFE.allocateInstance(TileInscriber.class);
            Field inv = TileInscriber.class.getDeclaredField("inv");
            inv.setAccessible(true);
            inv.set(tile, new AppEngInternalInventory(null, 4));
        }
        return tile;
    }

    @Test
    void realInscriberSlotsKeepThePressToolAndResultOnlyComesFromOutputSlot() throws Exception {
        TileInscriber tile = inscriber();
        Ae2InscriberTarget target = Ae2InscriberTarget.wrap(tile, "inscriber@0,0,0");
        assertNotNull(target, "the real AE2 Inscriber is recognized");
        assertEquals(Ae2InscriberTarget.MACHINE_TYPE, target.machineType());

        Item press = tool("inscriber_press");
        Item iron = item("iron_block");
        ItemKey pressKey = key(press);
        // The press is already in the real top slot (slot 0); output slot is slot 3.
        IInventory inv = tile.getInternalInventory();
        inv.setInventorySlotContents(0, stack(press, 1));
        assertEquals(1, target.countTool(pressKey));
        assertTrue(target.heldTools()
            .contains(pressKey));

        TaughtRecipe recipe = new TaughtRecipe(
            "press",
            Ae2InscriberTarget.MACHINE_TYPE,
            pressKey,
            1,
            Arrays.asList(
                new RecipeIngredient(key(iron), 1, false),
                new RecipeIngredient(pressKey, 1, true)));
        TestStore store = new TestStore().put(iron, 1);
        ProcessingEngine engine = new ProcessingEngine(store);
        assertTrue(engine.start(recipe, 1));

        // Rule 5: while the Inscriber is pressing nothing may be inserted.
        tile.setSmash(true);
        engine.tick(Arrays.<MachineTarget>asList(target));
        assertEquals(ProcessingEngine.Status.WAITING_BUSY, engine.status());
        assertNull(inv.getStackInSlot(2), "no ingredient inserted while smashing");
        assertEquals(1L, store.count(key(iron)));

        tile.setSmash(false);
        engine.tick(Arrays.<MachineTarget>asList(target));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status());
        assertNotNull(inv.getStackInSlot(2), "the iron block goes to the middle input slot (slot 2)");
        assertEquals(1, target.countTool(pressKey), "the press already in slot 0 is not sent again");
        assertEquals(0L, store.count(key(press)), "no second press was needed or inserted");

        // Simulate the Inscriber finishing: slot 2 consumed, result in slot 3 (a press itself).
        inv.setInventorySlotContents(2, null);
        inv.setInventorySlotContents(3, stack(press, 1));
        engine.tick(Arrays.<MachineTarget>asList(target));
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(1L, store.count(key(press)), "the result comes from slot 3, only one press was credited");
        assertEquals(1, target.countTool(pressKey), "the press in slot 0 is never pulled as the result");
        assertEquals(1, inv.getStackInSlot(0)
            .stackSize);
        assertNull(inv.getStackInSlot(3), "the output slot is empty after the step");
        assertEquals(0L, store.count(key(iron)));
    }

    @Test
    void realInscriberTopAndBottomToolsAreNotConsumed() throws Exception {
        TileInscriber tile = inscriber();
        Ae2InscriberTarget target = Ae2InscriberTarget.wrap(tile, "inscriber");
        Item top = tool("top_press");
        Item bottom = tool("bottom_press");
        Item input = item("silicon");
        Item output = item("printed_circuit");
        TaughtRecipe recipe = new TaughtRecipe(
            "circuit",
            Ae2InscriberTarget.MACHINE_TYPE,
            key(output),
            1,
            Arrays.asList(
                new RecipeIngredient(key(input), 1, false),
                new RecipeIngredient(key(top), 1, true),
                new RecipeIngredient(key(bottom), 1, true)));
        TestStore store = new TestStore().put(top, 1)
            .put(bottom, 1)
            .put(input, 1);
        ProcessingEngine engine = new ProcessingEngine(store);
        assertTrue(engine.start(recipe, 1));
        engine.tick(Arrays.<MachineTarget>asList(target));
        IInventory inv = tile.getInternalInventory();
        assertNotNull(inv.getStackInSlot(0), "top tool in slot 0");
        assertNotNull(inv.getStackInSlot(1), "bottom tool in slot 1");
        assertNotNull(inv.getStackInSlot(2), "input in slot 2");
        assertEquals(0L, store.count(key(top)));
        assertEquals(0L, store.count(key(bottom)));
        inv.setInventorySlotContents(2, null);
        inv.setInventorySlotContents(3, stack(output, 1));
        engine.tick(Arrays.<MachineTarget>asList(target));
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(1L, store.count(key(output)));
        assertEquals(1, target.countTool(key(top)), "top press stays in the machine");
        assertEquals(1, target.countTool(key(bottom)), "bottom press stays in the machine");
    }

    @Test
    void realInscriberRecipeCarriesTopAndBottomPressesAsTools() {
        Item top = tool("top_press");
        Item bottom = tool("bottom_press");
        Item input = item("silicon");
        Item output = item("printed_silicon");
        InscriberRecipe recipe = new InscriberRecipe(
            Arrays.<ItemStack>asList(stack(input, 1)),
            stack(output, 1),
            stack(top, 1),
            stack(bottom, 1),
            InscriberProcessType.Inscribe);
        TaughtRecipe taught = Ae2InscriberRecipes.convert(recipe, "ae2:1");
        assertNotNull(taught);
        assertEquals(Ae2InscriberTarget.MACHINE_TYPE, taught.machineType());
        assertEquals(key(output), taught.output());
        assertEquals(1, taught.outputCount());
        assertEquals(1, taught.consumedPerRun(key(input)));
        assertEquals(0L, taught.consumedPerRun(key(top)));
        assertEquals(0L, taught.consumedPerRun(key(bottom)));
        List<ItemKey> tools = taught.toolKeys();
        assertTrue(tools.contains(key(top)));
        assertTrue(tools.contains(key(bottom)));
        assertFalse(tools.contains(key(input)));

        InscriberRecipe plain = new InscriberRecipe(
            Arrays.<ItemStack>asList(stack(input, 1)),
            stack(output, 1),
            null,
            null,
            InscriberProcessType.Press);
        TaughtRecipe simple = Ae2InscriberRecipes.convert(plain, "ae2:2");
        assertNotNull(simple);
        assertEquals(1, simple.consumedPerRun(key(input)));
        assertTrue(simple.toolKeys()
            .isEmpty());
    }
}
