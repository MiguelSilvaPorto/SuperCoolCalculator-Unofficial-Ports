/*
 * Part of Super Cool Calculator (Unofficial Port).
 * In-world storage of the Constellation Pedestal while the window is open or the chunk unloads,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/ConstellationPedestalMenu.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import java.util.Arrays;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;

/** Seven slots: the Orbit Formation and up to six ring satellite projections. */
public class TileEntityConstellationPedestal extends TileEntity implements IInventory {

    public static final int SIZE = 7;

    private final ItemStack[] items = new ItemStack[SIZE];
    private boolean broken;

    public void markBroken() {
        broken = true;
    }

    public boolean isBroken() {
        return broken;
    }

    @Override
    public int getSizeInventory() {
        return SIZE;
    }

    @Override
    public ItemStack getStackInSlot(int index) {
        return index >= 0 && index < SIZE ? items[index] : null;
    }

    @Override
    public ItemStack decrStackSize(int index, int count) {
        if (index < 0 || index >= SIZE || items[index] == null || count <= 0) {
            return null;
        }
        ItemStack stack = items[index];
        if (count >= stack.stackSize) {
            ItemStack result = stack;
            items[index] = null;
            markDirty();
            return result;
        }
        ItemStack result = stack.splitStack(count);
        if (stack.stackSize <= 0) {
            items[index] = null;
        }
        markDirty();
        return result;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int index) {
        if (index < 0 || index >= SIZE || items[index] == null) {
            return null;
        }
        ItemStack stack = items[index];
        items[index] = null;
        markDirty();
        return stack;
    }

    @Override
    public void setInventorySlotContents(int index, ItemStack stack) {
        if (index < 0 || index >= SIZE) {
            return;
        }
        if (stack != null && stack.stackSize > getInventoryStackLimit()) {
            stack.stackSize = getInventoryStackLimit();
        }
        items[index] = stack;
        markDirty();
    }

    @Override
    public String getInventoryName() {
        return "container.constellation_pedestal";
    }

    @Override
    public boolean hasCustomInventoryName() {
        return false;
    }

    @Override
    public int getInventoryStackLimit() {
        return 1;
    }

    @Override
    public void markDirty() {
        super.markDirty();
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        if (player == null || worldObj == null || broken) {
            return false;
        }
        return player.getDistanceSq(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D) <= 64.0D;
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}

    @Override
    public boolean isItemValidForSlot(int index, ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        if (index == 0) {
            return stack.getItem() instanceof OrbitFormationItem;
        }
        return index >= 1 && index < SIZE && stack.getItem() instanceof OrbitSatelliteItem;
    }

    public void clear() {
        Arrays.fill(items, null);
        markDirty();
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < SIZE; i++) {
            if (items[i] == null || items[i].getItem() == null) {
                continue;
            }
            NBTTagCompound entry = new NBTTagCompound();
            entry.setByte("Slot", (byte) i);
            items[i].writeToNBT(entry);
            list.appendTag(entry);
        }
        tag.setTag("Items", list);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        Arrays.fill(items, null);
        NBTTagList list = tag.getTagList("Items", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound entry = list.getCompoundTagAt(i);
            int slot = entry.getByte("Slot") & 255;
            if (slot < 0 || slot >= SIZE) {
                continue;
            }
            ItemStack stack = ItemStack.loadItemStackFromNBT(entry);
            if (stack != null && stack.getItem() != null) {
                if (stack.stackSize > getInventoryStackLimit()) {
                    stack.stackSize = getInventoryStackLimit();
                }
                items[slot] = stack;
            }
        }
    }

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
