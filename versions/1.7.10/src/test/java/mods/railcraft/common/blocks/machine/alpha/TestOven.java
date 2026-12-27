package mods.railcraft.common.blocks.machine.alpha;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

/** Minimal headless multiblock inventory used by Railcraft target tests. */
public abstract class TestOven extends TileEntity implements IInventory {

    public final ItemStack[] slots;
    public boolean structureValid = true;
    public boolean master = true;
    public boolean cooking;
    public int cookTime;

    protected TestOven(int size) {
        this.slots = new ItemStack[size];
    }

    public boolean isStructureValid() {
        return structureValid;
    }

    public boolean isMaster() {
        return master;
    }

    public boolean isCooking() {
        return cooking;
    }

    public int getCookTime() {
        return cookTime;
    }

    @Override
    public int getSizeInventory() {
        return slots.length;
    }

    @Override
    public ItemStack getStackInSlot(int index) {
        return index < 0 || index >= slots.length ? null : slots[index];
    }

    @Override
    public ItemStack decrStackSize(int index, int count) {
        ItemStack current = getStackInSlot(index);
        if (current == null || count <= 0) {
            return null;
        }
        if (current.stackSize <= count) {
            slots[index] = null;
            return current;
        }
        ItemStack taken = current.splitStack(count);
        if (current.stackSize <= 0) {
            slots[index] = null;
        }
        return taken;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int index) {
        return null;
    }

    @Override
    public void setInventorySlotContents(int index, ItemStack stack) {
        if (index >= 0 && index < slots.length) {
            slots[index] = stack;
        }
    }

    @Override
    public String getInventoryName() {
        return "test_railcraft_oven";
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
    public boolean isItemValidForSlot(int index, ItemStack stack) {
        return index >= 0 && index < slots.length;
    }
}
