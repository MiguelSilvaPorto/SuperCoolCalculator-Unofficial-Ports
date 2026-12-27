/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Fluid-only machine adapter for tanks/distilleries that have no item inventory (report 221).
 */
package io.github.miguelsilvaporto.sccport.processing;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * {@link InventoryMachineTarget} for a tile entity that only offers an {@code IFluidHandler}:
 * item slots stay empty and all fluid methods use the side the calculator touches.
 */
public final class FluidOnlyMachineTarget extends InventoryMachineTarget {

    private static final IInventory EMPTY = new EmptyInventory();

    public FluidOnlyMachineTarget(Object host, String id, String machineType, ForgeDirection side) {
        super(host, id, machineType, EMPTY, new int[0], new int[0], new int[0], side);
        strictSlots(false);
    }

    private static final class EmptyInventory implements IInventory {

        @Override
        public int getSizeInventory() {
            return 0;
        }

        @Override
        public ItemStack getStackInSlot(int index) {
            return null;
        }

        @Override
        public ItemStack decrStackSize(int index, int count) {
            return null;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int index) {
            return null;
        }

        @Override
        public void setInventorySlotContents(int index, ItemStack stack) {}

        @Override
        public String getInventoryName() {
            return "scc_fluid_only";
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }

        @Override
        public int getInventoryStackLimit() {
            return 0;
        }

        @Override
        public void markDirty() {}

        @Override
        public boolean isUseableByPlayer(EntityPlayer player) {
            return false;
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int index, ItemStack stack) {
            return false;
        }
    }
}
