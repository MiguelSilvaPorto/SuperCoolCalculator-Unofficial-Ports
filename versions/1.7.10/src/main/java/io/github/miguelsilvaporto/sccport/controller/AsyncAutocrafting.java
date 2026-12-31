package io.github.miguelsilvaporto.sccport.controller;

import java.util.Map;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Optional asynchronous autocrafting seam. Implementations plan on an {@code OrderWorker} and
 * execute the resulting plan on the server thread when the worker's completion is drained.
 */
public interface AsyncAutocrafting extends Autocrafting {

    /**
     * Starts one background plan-and-order for up to {@code amount} of {@code item}. Returns true
     * only when a new job was queued; false when no planner is ready, the request is invalid, an
     * order for the item is already in flight, or no recipe exists.
     */
    boolean requestOrder(ItemKey item, long amount, Map<ItemKey, Long> stock);

    /**
     * Returns and clears the planning failure of the latest completed background order for
     * {@code item}, or null when the latest order succeeded, is pending, or failed while executing.
     */
    CraftProbe takePlanFailure(ItemKey item);
}
