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

    /** Exact amount in a slot even when a read wrapper hides it from the network right now. */
    default long getRawCount(int slot) {
        return getCount(slot);
    }

    /** The item in a slot even when a read wrapper hides it from the network right now. */
    default ItemStack getRawPrototype(int slot) {
        return getPrototype(slot);
    }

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

    // ---------------------------------------------------------------------------------------
    // Optional keyed access. A storage that keeps an index by ItemKey (a vault) answers these
    // without building an ItemStack for every kind and without copying NBT. The defaults say
    // "not supported"; callers fall back to the slot scan, which keeps every other storage and
    // every connector rule exactly as it was.
    // ---------------------------------------------------------------------------------------

    /** Receives every visible kind and its count from {@link #visitKeys(KeyVisitor)}. */
    interface KeyVisitor {

        /** Returns false to stop the walk. */
        boolean accept(ItemKey key, long count);
    }

    /** Whether the keyed methods below are implemented and agree with the slot view. */
    default boolean isKeyed() {
        return false;
    }

    /** Total visible, non-creative amount of one key. Only valid when {@link #isKeyed()}. */
    default long countKey(ItemKey key) {
        return 0L;
    }

    /** Whether some slot already holds this key. Only valid when {@link #isKeyed()}. */
    default boolean containsKey(ItemKey key) {
        return countKey(key) > 0L;
    }

    /** Inserts up to {@code amount} of a key; returns the accepted amount. */
    default long insertKey(ItemKey key, long amount, boolean simulate) {
        return 0L;
    }

    /** Extracts up to {@code amount} of a key; returns the removed amount. */
    default long extractKey(ItemKey key, long amount, boolean simulate) {
        return 0L;
    }

    /**
     * Visits every visible kind and count without building stacks. Returns false when the
     * storage has no keyed walk and the caller should use the slot scan.
     */
    default boolean visitKeys(KeyVisitor visitor) {
        return false;
    }

    /**
     * Changes whenever the stored contents change; keyed storages bump it on every real insert,
     * extract, load or clear so a cached snapshot can tell a change happened without rescanning.
     */
    default long contentVersion() {
        return 0L;
    }

    /**
     * Remaining total room for items of this key, or -1 when the keyed storage cannot answer.
     * Used to plan several inserts in one transfer call without rescanning the storage.
     */
    default long roomKey(ItemKey key) {
        return -1L;
    }
}
