package io.github.miguelsilvaporto.sccport.forge;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;

/**
 * Two-slot storage of the Star Anvil (gear and addon). Keeping the slots on the block entity
 * instead of a temporary menu container is the 1.7.10 port's safe equivalent of the original
 * {@code SimpleContainer}: closing the window or breaking the block can never duplicate or drop
 * an item twice.
 */
public class TileEntityStarAnvil extends TileEntity implements IInventory {

    private final ItemStack[] slots = new ItemStack[2];

    @Override
    public int getSizeInventory() {
        return slots.length;
    }

    @Override
    public ItemStack getStackInSlot(int index) {
        return index >= 0 && index < slots.length ? slots[index] : null;
    }

    @Override
    public ItemStack decrStackSize(int index, int amount) {
        if (index < 0 || index >= slots.length || slots[index] == null || amount <= 0) {
            return null;
        }
        ItemStack stack = slots[index];
        int take = Math.min(amount, stack.stackSize);
        ItemStack result = stack.copy();
        result.stackSize = take;
        stack.stackSize -= take;
        if (stack.stackSize <= 0) {
            slots[index] = null;
        }
        markDirty();
        return result;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int index) {
        if (index < 0 || index >= slots.length) {
            return null;
        }
        ItemStack stack = slots[index];
        slots[index] = null;
        if (stack != null) {
            markDirty();
        }
        return stack;
    }

    @Override
    public void setInventorySlotContents(int index, ItemStack stack) {
        if (index < 0 || index >= slots.length) {
            return;
        }
        slots[index] = stack == null || stack.stackSize <= 0 ? null : stack;
        markDirty();
    }

    @Override
    public String getInventoryName() {
        return "container.star_anvil";
    }

    @Override
    public boolean hasCustomInventoryName() {
        return false;
    }

    @Override
    public int getInventoryStackLimit() {
        return 64;
    }

    @Override
    public boolean isItemValidForSlot(int index, ItemStack stack) {
        if (index == 0) {
            return StellarGearAccess.isGear(stack) || StellarPocketAccess.isPocket(stack);
        }
        if (index == 1) {
            return AnvilLogic.isAddon(stack) || AnvilLogic.isPocketAddon(getStackInSlot(0), stack);
        }
        return false;
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        if (worldObj == null || player == null) {
            return false;
        }
        if (worldObj.getTileEntity(xCoord, yCoord, zCoord) != this) {
            return false;
        }
        return player.getDistanceSq(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D) <= 64.0D;
    }

    /** True when both slots are empty (used by tests and hopper checks). */
    public boolean isEmpty() {
        return slots[0] == null && slots[1] == null;
    }

    /**
     * Empties the slots and returns the stored stacks once. Block break calls this exactly once
     * per tile entity; a second call returns nothing.
     */
    public List<ItemStack> drain() {
        List<ItemStack> result = new ArrayList<ItemStack>(2);
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] != null) {
                result.add(slots[i]);
                slots[i] = null;
            }
        }
        if (!result.isEmpty()) {
            markDirty();
        }
        return result;
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}

    @Override
    public boolean canUpdate() {
        return false;
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        writeState(tag);
    }

    public void writeState(NBTTagCompound tag) {
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] == null) {
                continue;
            }
            NBTTagCompound stackTag = new NBTTagCompound();
            stackTag.setByte("Slot", (byte) i);
            slots[i].writeToNBT(stackTag);
            list.appendTag(stackTag);
        }
        tag.setTag("Items", list);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        readState(tag);
    }

    public void readState(NBTTagCompound tag) {
        slots[0] = null;
        slots[1] = null;
        NBTTagList list = tag.getTagList("Items", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound stackTag = list.getCompoundTagAt(i);
            int slot = stackTag.getByte("Slot") & 255;
            if (slot < slots.length) {
                slots[slot] = ItemStack.loadItemStackFromNBT(stackTag);
            }
        }
    }

    /** Small indirection so this class does not import the whole gear API just for one check. */
    private static final class StellarGearAccess {

        private StellarGearAccess() {}

        static boolean isGear(ItemStack stack) {
            return io.github.miguelsilvaporto.sccport.gear.StellarGear.isGear(stack);
        }
    }

    private static final class StellarPocketAccess {

        private StellarPocketAccess() {}

        static boolean isPocket(ItemStack stack) {
            return io.github.miguelsilvaporto.sccport.tools.StellarPocket.isPocket(stack);
        }
    }

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
