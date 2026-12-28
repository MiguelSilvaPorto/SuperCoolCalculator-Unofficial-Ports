package gregtech.test;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

/** A GregTech block without recipes: one block id for all of them, told apart by the meta tile id. */
public class FakeMetaTile extends TileEntity implements IInventory {

    private final InventoryBasic inside = new InventoryBasic("", false, 4);
    private final int id;

    public FakeMetaTile(int id) {
        this.id = id;
    }

    public int getMetaTileID() {
        return id;
    }

    @Override
    public int getSizeInventory() {
        return inside.getSizeInventory();
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return inside.getStackInSlot(slot);
    }

    @Override
    public ItemStack decrStackSize(int slot, int count) {
        return inside.decrStackSize(slot, count);
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        return null;
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        inside.setInventorySlotContents(slot, stack);
    }

    @Override
    public String getInventoryName() {
        return "fake_meta_tile";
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
    public boolean isUseableByPlayer(EntityPlayer player) {
        return true;
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        return true;
    }
}
