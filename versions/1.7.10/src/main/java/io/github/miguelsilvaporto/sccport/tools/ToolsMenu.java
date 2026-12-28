/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Empty client container used by the scanner window so it can reuse SccContainerScreen chrome.
 */
package io.github.miguelsilvaporto.sccport.tools;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.container.SccContainer;

/** A container with no slots; the scanner window is read-only. */
public final class ToolsMenu extends SccContainer {

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return true;
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        return null;
    }
}
