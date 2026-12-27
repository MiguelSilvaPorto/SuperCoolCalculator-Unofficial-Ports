/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Wireless terminal crafting grid storage adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/WirelessCraftingTerminalMenu.java (grid stored on the item).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wireless;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import io.github.miguelsilvaporto.sccport.terminal.CraftingGridAccess;
import io.github.miguelsilvaporto.sccport.terminal.CraftingGridState;

/** Crafting grid stored in the NBT of the linked Wireless Crafting Terminal item. */
public final class WirelessCraftingGridAccess implements CraftingGridAccess {

    public static final String TAG_GRID_STATE = "GridState";

    private final EntityPlayer player;
    private final int x;
    private final int y;
    private final int z;
    private ItemStack bound;
    private CraftingGridState state;

    public WirelessCraftingGridAccess(EntityPlayer player, int x, int y, int z) {
        this.player = player;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    private boolean bind() {
        ItemStack stack = WirelessAccess.findValidTerminalStack(player, x, y, z, true);
        if (stack == null) {
            bound = null;
            state = null;
            return false;
        }
        if (stack != bound || state == null) {
            bound = stack;
            state = readGrid(stack);
        }
        return true;
    }

    private static CraftingGridState readGrid(ItemStack stack) {
        CraftingGridState read = new CraftingGridState();
        if (stack != null && stack.hasTagCompound()
            && stack.getTagCompound()
                .hasKey(TAG_GRID_STATE, 10)) {
            read.readFromNBT(
                stack.getTagCompound()
                    .getCompoundTag(TAG_GRID_STATE));
        }
        return read;
    }

    private static void writeGrid(ItemStack stack, CraftingGridState grid) {
        if (stack == null || grid == null) {
            return;
        }
        NBTTagCompound tag = stack.hasTagCompound() ? (NBTTagCompound) stack.getTagCompound()
            .copy() : new NBTTagCompound();
        NBTTagCompound gridTag = new NBTTagCompound();
        grid.writeToNBT(gridTag);
        tag.setTag(TAG_GRID_STATE, gridTag);
        stack.setTagCompound(tag);
    }

    @Override
    public CraftingGridState gridState() {
        return bind() ? state : null;
    }

    @Override
    public boolean playerCanUse(EntityPlayer player) {
        return player == this.player && bind();
    }

    @Override
    public void gridChanged() {
        if (bound == null || state == null) {
            return;
        }
        writeGrid(bound, state);
        if (player != null && player.inventory != null) {
            player.inventory.markDirty();
            if (player instanceof EntityPlayerMP && ((EntityPlayerMP) player).playerNetServerHandler != null) {
                ((EntityPlayerMP) player).updateHeldItem();
            }
        }
    }
}
