package io.github.miguelsilvaporto.sccport.container;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;

/** Hands items to a player so that he also sees them. */
public final class PlayerItems {

    private PlayerItems() {}

    /**
     * Puts the stack into the inventory and drops what does not fit. While a player uses an item on a block, 1.7.10
     * compares his inventory afterwards without telling his game about other slots than the held one, so a new item
     * would stay invisible; it is sent here, before that comparison.
     */
    public static void give(EntityPlayer player, ItemStack stack) {
        if (player == null || stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return;
        }
        if (!player.inventory.addItemStackToInventory(stack) && stack.stackSize > 0) {
            player.dropPlayerItemWithRandomChoice(stack, false);
        }
        player.inventory.markDirty();
        if (player instanceof EntityPlayerMP && player.inventoryContainer != null) {
            player.inventoryContainer.detectAndSendChanges();
        }
    }
}
