package io.github.miguelsilvaporto.sccport.container;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.PlayerCapabilities;
import net.minecraft.inventory.Container;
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
        if (player == null || stack == null
            || stack.getItem() == null
            || stack.stackSize <= 0
            || player.inventory == null) {
            return;
        }
        PlayerCapabilities capabilities = player.capabilities;
        if (capabilities == null) {
            capabilities = new PlayerCapabilities();
            player.capabilities = capabilities;
        }
        boolean creative = capabilities.isCreativeMode;
        if (creative) {
            // 1.7.10 silently swallows a stack that does not fit in a creative inventory.
            capabilities.isCreativeMode = false;
        }
        try {
            player.inventory.addItemStackToInventory(stack);
        } finally {
            if (creative) {
                capabilities.isCreativeMode = true;
            }
        }
        // addItemStackToInventory returns true after a partial insert as well: check what is left.
        if (stack.stackSize > 0) {
            player.dropPlayerItemWithRandomChoice(stack, false);
        }
        changed(player);
    }

    /**
     * Sends the slots that changed during a use. While a player uses an item or block, 1.7.10 compares the inventory
     * afterwards with {@code isChangingQuantityOnly} set, so changes to other slots are recorded as sent and never
     * reach the player; telling the open window here, during the use, sends them once. When the open window is not the
     * inventory, that window is the one whose slots must be refreshed.
     */
    public static void changed(EntityPlayer player) {
        if (player == null || player.inventory == null) {
            return;
        }
        player.inventory.markDirty();
        if (!(player instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP server = (EntityPlayerMP) player;
        Container open = server.openContainer;
        if (open != null) {
            open.detectAndSendChanges();
        } else if (server.inventoryContainer != null) {
            server.inventoryContainer.detectAndSendChanges();
        }
    }
}
