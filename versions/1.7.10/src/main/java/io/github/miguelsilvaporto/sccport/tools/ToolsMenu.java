/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Empty client container used by the scanner window so it can reuse SccContainerScreen chrome.
 */
package io.github.miguelsilvaporto.sccport.tools;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;

/** A container with no slots; the scanner window is read-only. */
public final class ToolsMenu extends Container {

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return true;
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        return null;
    }
}
