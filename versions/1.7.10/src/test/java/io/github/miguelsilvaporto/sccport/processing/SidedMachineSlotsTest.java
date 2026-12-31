package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityBrewingStand;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.TestStore;

/** Which slots of a machine a calculator may fill and empty, whichever face it touches. */
class SidedMachineSlotsTest {

    private static TestStore pull(TileEntity tile, String block, ForgeDirection side) {
        TestStore store = new TestStore();
        ProcessingEngine engine = new ProcessingEngine(store);
        ProcessingSettings settings = new ProcessingSettings();
        settings.setAutoPull(true);
        engine.applySettings(settings);
        for (int i = 0; i < 5; i++) {
            engine.tick(Collections.singletonList(MachineTargets.wrap(tile, "m", block, side)));
        }
        return store;
    }

    private static void fill(IInventory inventory, ItemStack... stacks) {
        for (int slot = 0; slot < stacks.length; slot++) {
            inventory.setInventorySlotContents(slot, stacks[slot]);
        }
    }

    @Test
    void nothingIsPulledOutOfABrewingStandFromAnySide() {
        final Item bottle = item("sided_bottle");
        final Item wart = item("sided_wart");
        for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
            TileEntityBrewingStand stand = new TileEntityBrewingStand() {

                @Override
                public boolean isItemValidForSlot(int slot, ItemStack stack) {
                    return stack.getItem() == (slot == 3 ? wart : bottle);
                }
            };
            fill(stand, stack(bottle, 1), stack(bottle, 1), stack(bottle, 1), stack(wart, 5));
            assertEquals(0L, pull(stand, "minecraft:brewing_stand", side).total(), "side " + side);
            for (int slot = 0; slot < 4; slot++) {
                assertNotNull(stand.getStackInSlot(slot), "side " + side + " slot " + slot);
            }
        }
    }

    @Test
    void onlyTheResultIsPulledOutOfAFurnace() {
        Item ore = item("sided_ore");
        Item coal = item("sided_coal");
        Item ingot = item("sided_ingot");
        for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
            TileEntityFurnace furnace = new TileEntityFurnace();
            fill(furnace, stack(ore, 4), stack(coal, 3), stack(ingot, 7));
            TestStore store = pull(furnace, "minecraft:furnace", side);
            assertEquals(7L, store.count(key(ingot)));
            assertEquals(7L, store.total());
            assertEquals(4, furnace.getStackInSlot(0).stackSize);
            assertEquals(3, furnace.getStackInSlot(1).stackSize);
        }
    }

    @Test
    void inputAboveAndOutputBelowAreFoundFromEverySide() {
        Item ore = item("above_ore");
        Item dust = item("above_dust");
        for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
            SidedTestMachine machine = new SidedTestMachine(
                SidedTestMachine.Slot.INPUT,
                SidedTestMachine.Slot.OUTPUT,
                SidedTestMachine.Slot.CLOSED).accept(ore);
            for (int face = 0; face < 6; face++) {
                machine.faces[face] = new int[0];
            }
            machine.faces[ForgeDirection.UP.ordinal()] = new int[] { 0 };
            machine.faces[ForgeDirection.DOWN.ordinal()] = new int[] { 1 };
            MachineTarget target = MachineTargets.wrap(machine, "m", "test:above", side);
            assertEquals(2, target.insertIngredient(key(ore), 2), "side " + side);
            assertEquals(2, machine.slots[0].stackSize);
            machine.slots[1] = stack(dust, 3);
            machine.slots[2] = stack(ore, 1);
            TestStore store = pull(machine, "test:above", side);
            assertEquals(3L, store.count(key(dust)), "side " + side);
            assertEquals(3L, store.total(), "what lies in the input stays, side " + side);
            machine.faces[ForgeDirection.NORTH.ordinal()] = new int[] { 2 };
            target = MachineTargets.wrap(machine, "m", "test:above", side);
            assertEquals(
                Integer.valueOf(2),
                target.storedItemContents()
                    .get(key(ore)),
                "the closed slot is no foreign item in the way");
            assertEquals(2, target.takeIngredient(key(ore), 3));
            assertEquals(1, machine.slots[2].stackSize, "and nothing is ever taken from it");
        }
    }

    @Test
    void anExceptionOnAnEmptySlotDoesNotMakeTheOutputAnInput() {
        Item ore = item("throwing_ore");
        Item dust = item("throwing_dust");
        SidedTestMachine machine = new SidedTestMachine(SidedTestMachine.Slot.OUTPUT, SidedTestMachine.Slot.INPUT)
            .accept(ore);
        machine.throwsOnNull = true;
        MachineTarget target = MachineTargets.wrap(machine, "m", "test:throwing", ForgeDirection.NORTH);
        assertEquals(5, target.insertIngredient(key(ore), 5));
        assertNull(machine.slots[0], "nothing goes into the output");
        assertEquals(5, machine.slots[1].stackSize);
        machine.slots[0] = stack(dust, 2);
        assertEquals(
            Integer.valueOf(2),
            target.outputContents()
                .get(key(dust)),
            "the slot was empty when the machine was first seen");
        assertEquals(
            1,
            target.outputContents()
                .size());
        assertEquals(
            1,
            target.inputContents()
                .size());

        machine.throwsAlways = true;
        assertTrue(
            target.outputContents()
                .isEmpty(),
            "unknown is no output");
        assertEquals(0L, pull(machine, "test:throwing", ForgeDirection.NORTH).total());
        machine.slots[1] = null;
        assertEquals(0, target.countIngredient(key(dust)), "and no input");
    }
}
