/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Container of the Keep-in-inventory window: only the player inventory, adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), network/RestockMenu.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;

import io.github.miguelsilvaporto.sccport.container.SccContainer;
import io.github.miguelsilvaporto.sccport.wireless.WirelessAccess;

/** Player inventory of the restock window at the original coordinates. */
public class ContainerRestock extends SccContainer {

    public static final int INV_Y = 132;
    public static final int HOTBAR_Y = INV_Y + 58;
    public static final int WIDTH = 178;
    public static final int HEIGHT = INV_Y + 58 + 24;

    public ContainerRestock(InventoryPlayer inventory) {
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlotToContainer(new Slot(inventory, column + row * 9 + 9, 8 + column * 18, INV_Y + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlotToContainer(new Slot(inventory, column, 8 + column * 18, HOTBAR_Y));
        }
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        if (player == null || player.worldObj == null) {
            return false;
        }
        if (player.worldObj.isRemote) {
            return true;
        }
        return WirelessAccess.findAny(player) != null;
    }
}
