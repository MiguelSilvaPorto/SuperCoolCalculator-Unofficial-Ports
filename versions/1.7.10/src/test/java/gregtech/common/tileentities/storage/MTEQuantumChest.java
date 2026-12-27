package gregtech.common.tileentities.storage;

import net.minecraft.item.ItemStack;

import gregtech.crossmod.ae2.IMEAwareItemInventory;

/** Test fake for a GregTech quantum chest meta tile entity. */
public class MTEQuantumChest implements IMEAwareItemInventory {

    public ItemStack template;
    public int itemCount;
    public ItemStack extra;
    public int capacity = 100_000;
    public int dirtyCalls;
    public boolean voidOverflow;
    public boolean voidFull;
    public boolean locked;
    public boolean lockNext;
    public ItemStack lockedItem;

    @Override
    public ItemStack getItemStack() {
        return template;
    }

    @Override
    public void setItemStack(ItemStack stack) {
        template = stack;
    }

    @Override
    public int getItemCount() {
        return itemCount;
    }

    @Override
    public void setItemCount(int count) {
        itemCount = count;
    }

    @Override
    public int getItemCapacity() {
        return capacity;
    }

    @Override
    public ItemStack getExtraItemStack() {
        return extra;
    }

    @Override
    public void setExtraItemStack(ItemStack stack) {
        extra = stack;
    }

    public ItemStack getStoredItemType() {
        if (itemCount > 0) {
            return template;
        }
        return extra;
    }

    public long getTrueItemCount() {
        long count = itemCount;
        ItemStack stored = getStoredItemType();
        if (extra != null && stored != null && sameItem(stored, extra)) {
            count += extra.stackSize;
        }
        return count;
    }

    public boolean isVoidOverflow() {
        return voidOverflow;
    }

    public boolean isVoidFull() {
        return voidFull;
    }

    public boolean isLocked() {
        return locked || lockNext;
    }

    public ItemStack getLockedItem() {
        return lockedItem;
    }

    public void func_70296_d() {
        dirtyCalls++;
    }

    private static boolean sameItem(ItemStack first, ItemStack second) {
        if (first == null || second == null
            || first.getItem() != second.getItem()
            || first.getItemDamage() != second.getItemDamage()) {
            return false;
        }
        if (first.stackTagCompound == null) {
            return second.stackTagCompound == null;
        }
        return first.stackTagCompound.equals(second.stackTagCompound);
    }
}
