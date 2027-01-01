/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Lets a client screen that draws items without vanilla slots tell the calculator which item is
 * under the mouse. Port addition on top of Super Cool Calculator 1.7.3.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client;

import net.minecraft.item.ItemStack;

/** A client screen that can report the item drawn under the mouse at the given window pixels. */
public interface ItemUnderMouse {

    /** Returns a copy of the item under the mouse, or null when the cursor is over no item. */
    ItemStack itemUnderMouse(int mouseX, int mouseY);
}
