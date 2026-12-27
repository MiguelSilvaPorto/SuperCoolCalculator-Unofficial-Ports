/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Storage Monitor watched item state adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/StorageMonitorBlockEntity.java (the watched key and drawer rules).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/** Watched item of a Storage Monitor; the network itself is only read live through the view. */
public final class StorageMonitorState {

    private ItemStack watched;

    public StorageMonitorState() {}

    public StorageMonitorState(ItemStack watched) {
        setWatched(watched);
    }

    public ItemStack watched() {
        if (watched == null || watched.getItem() == null || watched.stackSize <= 0) {
            return null;
        }
        ItemStack copy = watched.copy();
        copy.stackSize = 1;
        return copy;
    }

    public boolean hasWatched() {
        return watched != null && watched.getItem() != null;
    }

    public void setWatched(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            watched = null;
            return;
        }
        ItemStack copy = stack.copy();
        copy.stackSize = 1;
        watched = copy;
    }

    public void clear() {
        watched = null;
    }

    public void writeToNBT(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        if (watched != null && watched.getItem() != null) {
            NBTTagCompound stackTag = new NBTTagCompound();
            watched.writeToNBT(stackTag);
            tag.setTag("Watched", stackTag);
        }
    }

    public void readFromNBT(NBTTagCompound tag) {
        watched = null;
        if (tag == null || !tag.hasKey("Watched", 10)) {
            return;
        }
        try {
            ItemStack loaded = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("Watched"));
            if (loaded != null && loaded.getItem() != null && loaded.stackSize > 0) {
                loaded.stackSize = 1;
                watched = loaded;
            }
        } catch (RuntimeException ignored) {
            watched = null;
        }
    }
}
