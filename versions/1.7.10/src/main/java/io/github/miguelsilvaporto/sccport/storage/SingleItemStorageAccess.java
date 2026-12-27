package io.github.miguelsilvaporto.sccport.storage;

import net.minecraft.item.ItemStack;

/** Minimal operations needed from a single-item bulk storage (barrel, deep storage, GT chest). */
interface SingleItemStorageAccess {

    /** Prototype copy of the stored item, or null when empty. */
    ItemStack getPrototype();

    long getCount();

    /** Maximum total count for the given item. */
    long getCapacity(ItemStack stack);

    /** Called before inserting; defaults to allowing the storage to decide by capacity. */
    default boolean canInsert(ItemStack stack) {
        return true;
    }

    /** Writes the item type and exact count. Must not be called when simulating. */
    void setStoredItem(ItemStack prototype, long count);

    default boolean isVoid() {
        return false;
    }

    default boolean isCreative() {
        return false;
    }

    void markDirty();

    Object getIdentity();
}
