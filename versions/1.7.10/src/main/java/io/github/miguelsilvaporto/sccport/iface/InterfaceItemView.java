/*
 * Logic and values ported from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt for the original files.
 */
package io.github.miguelsilvaporto.sccport.iface;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;

/**
 * The nine buffer slots as an ordinary 1.7.10 inventory for pipes, hoppers and machines.
 * It only ever offers real buffered items (never a template icon and never more than is in the
 * buffer or one normal stack), and every insert is routed straight into the network.
 */
public final class InterfaceItemView implements ISidedInventory {

    private final InterfaceEngine engine;

    InterfaceItemView(InterfaceEngine engine) {
        this.engine = engine;
    }

    @Override
    public int getSizeInventory() {
        return InterfaceEngine.SLOTS;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return engine.viewStack(slot);
    }

    @Override
    public ItemStack decrStackSize(int slot, int count) {
        return engine.viewTake(slot, count);
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        return engine.viewStack(slot);
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        engine.viewSet(slot, stack);
    }

    @Override
    public String getInventoryName() {
        return "container.scc_interface";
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
    public void markDirty() {}

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        return true;
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        return engine.viewCanInsert(slot, stack);
    }

    @Override
    public int[] getAccessibleSlotsFromSide(int side) {
        return engine.accessibleSlots(side);
    }

    @Override
    public boolean canInsertItem(int slot, ItemStack stack, int side) {
        return engine.viewCanInsert(slot, stack);
    }

    @Override
    public boolean canExtractItem(int slot, ItemStack stack, int side) {
        return engine.viewCanExtract(slot);
    }
}
