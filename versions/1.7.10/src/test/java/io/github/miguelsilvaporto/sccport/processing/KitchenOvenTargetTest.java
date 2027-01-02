package io.github.miguelsilvaporto.sccport.processing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

class KitchenOvenTargetTest {

    /** Slots as in the real oven: food 0-2, fuel 3, results 4-6 and nine places to cook. */
    public static final class Oven extends InventoryBasic {

        private boolean burning;

        Oven() {
            super("oven", false, 16);
        }

        public boolean isBurning() {
            return burning;
        }
    }

    @Test
    void itIsBusyWhileSomethingCooksAndSaysWhenItHasNoFuel() {
        Oven oven = new Oven();
        MachineTarget target = KitchenOvenTarget.wrap(oven, "test");
        assertFalse(target.running());
        assertNull(target.stallReason(null));
        oven.setInventorySlotContents(0, new ItemStack(new Item(), 1));
        assertFalse(target.running(), "without fire nothing is used up yet");
        assertEquals("scc.machine.status.nofuel", target.stallReason(null));
        oven.burning = true;
        assertTrue(target.running());
        assertNull(target.stallReason(null));
        oven.setInventorySlotContents(0, null);
        assertFalse(target.running(), "a fire with nothing on it is no work");
        oven.setInventorySlotContents(9, new ItemStack(new Item(), 1));
        assertTrue(target.running());
        assertNull(KitchenOvenTarget.wrap(new InventoryBasic("other", false, 9), "test"), "unknown slots");
    }
}
