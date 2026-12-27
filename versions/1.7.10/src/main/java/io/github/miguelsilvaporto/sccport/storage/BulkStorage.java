package io.github.miguelsilvaporto.sccport.storage;

import net.minecraft.item.ItemStack;

/**
 * A storage whose slots may hold more than one stack. All operations use exact counts instead of
 * treating one {@code ItemStack} as the unit of storage.
 */
public interface BulkStorage {

    /** Number of logical slots. */
    int getSlotCount();

    /** A copy of the item prototype stored in a slot, or null when the slot has no item type. */
    ItemStack getPrototype(int slot);

    /** Exact amount shown for a slot. */
    long getCount(int slot);

    /** Whether the slot already has an item type (even when it is temporarily empty). */
    default boolean isOccupied(int slot) {
        return getPrototype(slot) != null;
    }

    /** Whether this read wrapper leaves the slot out (already counted elsewhere or hidden). */
    default boolean isSlotHidden(int slot) {
        return false;
    }

    boolean canInsert(int slot, ItemStack stack);

    /** Maximum total amount the slot can hold of the given item. */
    long getCapacity(int slot, ItemStack stack);

    /**
     * Total capacity of the whole storage when it is not the sum of its logical slots (for example
     * a vault with a virtual overflow slot, or unlimited storage). Returns {@code -1} to sum slots.
     */
    default long totalCapacity() {
        return -1L;
    }

    /** Inserts up to {@code amount}; returns the accepted amount. Must not change anything when simulating. */
    long insert(int slot, ItemStack stack, long amount, boolean simulate);

    /** Extracts up to {@code amount} matching the prototype; returns the removed amount. */
    long extract(int slot, ItemStack prototype, long amount, boolean simulate);

    /** Slots worth trying when inserting an item, in preferred order. */
    default Iterable<Integer> slotsForInsert(ItemStack stack) {
        return new SlotRange(getSlotCount());
    }

    /** Slots worth trying when extracting an item, in preferred order. */
    default Iterable<Integer> slotsForExtract(ItemStack prototype) {
        return new SlotRange(getSlotCount());
    }

    boolean isVoid(int slot);

    boolean isCreative(int slot);

    /**
     * Tells the owner to save. Not named like the method of IInventory: only that one is renamed in the built mod, and
     * a
     * class with both would lose this one.
     */
    void contentChanged();

    /** Identity of the underlying storage used to count shared storages once. */
    default Object getStorageIdentity() {
        return this;
    }
}
