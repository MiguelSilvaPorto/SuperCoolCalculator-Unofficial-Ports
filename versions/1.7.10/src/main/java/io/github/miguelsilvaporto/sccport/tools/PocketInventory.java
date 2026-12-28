/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Slot box of the Stellar Pocket window, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * gear/PocketMenu.java. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tools;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

/**
 * The stacks of an open pocket window. A window click changes the stack a slot returns and only then says that the
 * slot changed, so the slots have to hold real stacks; {@code onChange} writes them back into the pocket item.
 */
public final class PocketInventory implements IInventory {

    private final ItemStack[] stacks;
    private final Runnable onChange;

    public PocketInventory(int size, Runnable onChange) {
        this.stacks = new ItemStack[size];
        this.onChange = onChange;
    }

    /** Fills the box without writing back. */
    void load(ItemStack[] contents) {
        for (int i = 0; i < stacks.length; i++) {
            stacks[i] = contents != null && i < contents.length ? contents[i] : null;
        }
    }

    ItemStack[] stacks() {
        return stacks;
    }

    @Override
    public int getSizeInventory() {
        return stacks.length;
    }

    @Override
    public ItemStack getStackInSlot(int index) {
        return index >= 0 && index < stacks.length ? stacks[index] : null;
    }

    @Override
    public ItemStack decrStackSize(int index, int amount) {
        ItemStack stack = getStackInSlot(index);
        if (stack == null || amount <= 0) {
            return null;
        }
        ItemStack taken;
        if (stack.stackSize <= amount) {
            taken = stack;
            stacks[index] = null;
        } else {
            taken = stack.splitStack(amount);
        }
        markDirty();
        return taken;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int index) {
        // The content belongs to the pocket; closing the window takes nothing out.
        return null;
    }

    @Override
    public void setInventorySlotContents(int index, ItemStack stack) {
        if (index < 0 || index >= stacks.length) {
            return;
        }
        stacks[index] = stack == null || stack.stackSize <= 0 ? null : stack;
        markDirty();
    }

    @Override
    public String getInventoryName() {
        return "item.stellar_pocket.name";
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
    public void markDirty() {
        if (onChange != null) {
            onChange.run();
        }
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        return true;
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}

    @Override
    public boolean isItemValidForSlot(int index, ItemStack stack) {
        return StellarPocket.fits(stack);
    }
}
