/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Empty container for the Network Tool report window.
 */
package io.github.miguelsilvaporto.sccport.parts;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;

public class NetworkToolMenu extends Container {

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return player != null;
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        return null;
    }
}
