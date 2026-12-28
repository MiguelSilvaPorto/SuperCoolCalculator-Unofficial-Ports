package io.github.miguelsilvaporto.sccport.container;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.PlayerCapabilities;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.world.WorldServer;

/** Hands items to a player so that he also sees them. */
public final class PlayerItems {

    private PlayerItems() {}

    /**
     * Puts the stack into the inventory and drops what does not fit. While a player uses an item on a block, 1.7.10
     * compares his inventory afterwards without telling his game about other slots than the held one, so a new item
     * would stay invisible; it is sent here, before that comparison.
     */
    public static boolean give(EntityPlayer player, ItemStack stack) {
        return give(player, stack, true);
    }

    /**
     * Puts the stack into the inventory. What does not fit is dropped unless {@code dropRest} is
     * false; then the rest stays in the stack for the caller to put back in the world or hold.
     * Returns false when something remains instead of being placed or dropped.
     */
    public static boolean give(EntityPlayer player, ItemStack stack, boolean dropRest) {
        if (player == null || player.inventory == null
            || stack == null
            || stack.getItem() == null
            || stack.stackSize <= 0) {
            return false;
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
        boolean done = stack.stackSize <= 0;
        if (!done && dropRest) {
            done = drop(player, stack);
            if (done) {
                stack.stackSize = 0;
            }
        }
        changed(player);
        return done;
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

    private static boolean drop(EntityPlayer player, ItemStack stack) {
        if (player.worldObj == null || player.worldObj.isRemote) {
            return false;
        }
        if (player.worldObj instanceof WorldServer) {
            try {
                EntityItem dropped = player.dropPlayerItemWithRandomChoice(stack.copy(), false);
                if (dropped != null) {
                    return true;
                }
            } catch (Throwable ignored) {
                // A fake or half-built world has no event hooks; drop it directly below.
            }
        }
        try {
            EntityItem entity = new EntityItem(
                player.worldObj,
                player.posX,
                player.posY + 0.5D,
                player.posZ,
                stack.copy());
            return player.worldObj.spawnEntityInWorld(entity);
        } catch (Throwable ignored) {
            return false;
        }
    }
}
