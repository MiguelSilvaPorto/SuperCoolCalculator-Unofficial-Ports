package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

class ShiftDoubleClickTest {

    private final Item sand = new Item().setHasSubtypes(true);

    /** From play: a hall full of sandstone had to go into the network one stack at a time. */
    @Test
    void theSecondClickMeansAllOfThatKind() {
        ShiftDoubleClick clicks = new ShiftDoubleClick();
        assertNull(clicks.click(4, new ItemStack(sand, 64, 1), 1000L));
        // The first click has emptied the slot already.
        ItemStack all = clicks.click(4, null, 1150L);
        assertTrue(ShiftDoubleClick.same(all, new ItemStack(sand, 12, 1)));
        assertFalse(ShiftDoubleClick.same(all, new ItemStack(sand, 12, 2)), "another variant stays");
        assertFalse(ShiftDoubleClick.same(all, null));
        assertNull(clicks.click(4, new ItemStack(sand, 1, 1), 1200L), "a third click starts anew");
    }

    @Test
    void slowClicksAndOtherSlotsStaySingle() {
        ShiftDoubleClick clicks = new ShiftDoubleClick();
        assertNull(clicks.click(4, new ItemStack(sand, 64), 1000L));
        assertNull(clicks.click(5, new ItemStack(sand, 64), 1100L));
        assertNull(clicks.click(5, new ItemStack(sand, 64), 1900L));
        assertNull(clicks.click(6, null, 2000L));
        assertNull(clicks.click(6, null, 2100L));
    }
}
