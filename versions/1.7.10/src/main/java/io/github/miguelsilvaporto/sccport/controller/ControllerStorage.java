package io.github.miguelsilvaporto.sccport.controller;

import java.util.Map;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Narrow storage seam for the controller engine: free (unreserved) counts, a snapshot of free
 * stock for planning, taking upgrade stones and giving one back. The live adapter delegates to
 * {@link io.github.miguelsilvaporto.sccport.storage.NetworkView}.
 */
public interface ControllerStorage {

    /** Free stock by item (what the network can use without stealing from an order). */
    Map<ItemKey, Long> snapshot();

    /** Free count of one item, never negative. */
    long count(ItemKey key);

    /**
     * Takes exactly {@code amount} of the item if that many are free. Returns true only when all
     * of them were taken.
     */
    boolean take(ItemKey key, long amount);

    /**
     * Puts {@code amount} back into network storage. Returns true when all fitted. A failed give
     * back is remembered by the run so it is never silently swallowed.
     */
    boolean give(ItemKey key, long amount);
}
