/*
 * Part of Super Cool Calculator (Unofficial Port).
 * A furnace works only while there is something to cook, not while its fuel burns.
 */
package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityFurnace;

import org.junit.jupiter.api.Test;

class FurnaceRunningTest {

    @Test
    void anEmptyFurnaceWithFireIsNotWorking() {
        TileEntityFurnace furnace = new TileEntityFurnace();
        FurnaceMachineTarget target = new FurnaceMachineTarget(furnace, "furnace");
        assertFalse(target.running());

        furnace.furnaceBurnTime = 1600;
        assertFalse(target.running(), "only the fuel burns");

        furnace.setInventorySlotContents(0, new ItemStack(new Item(), 1));
        assertTrue(target.running(), "the next item is about to be cooked");

        furnace.furnaceBurnTime = 0;
        furnace.furnaceCookTime = 50;
        assertTrue(target.running());
    }

    @Test
    void aFurnaceWaitingWithoutFuelReportsAClearReason() {
        TileEntityFurnace furnace = new TileEntityFurnace();
        FurnaceMachineTarget target = new FurnaceMachineTarget(furnace, "furnace");
        assertNull(target.stallReason(null));
        furnace.setInventorySlotContents(0, new ItemStack(item("furnace_stall_input"), 1));
        assertTrue(
            target.stallReason(null)
                .toLowerCase()
                .contains("no fuel"));
        furnace.furnaceBurnTime = 100;
        assertNull(target.stallReason(null), "with fuel the furnace can work");
    }
}
