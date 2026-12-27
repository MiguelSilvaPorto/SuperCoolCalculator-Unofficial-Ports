/*
 * Logic and values ported from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt for the original files.
 */
package io.github.miguelsilvaporto.sccport.iface;

/** What one {@link InterfaceEngine#step} call moved and how many network slots it read. */
public final class InterfaceStepResult {

    private final int refilled;
    private final int returned;
    private final int slotReads;
    private final boolean error;

    InterfaceStepResult(int refilled, int returned, int slotReads, boolean error) {
        this.refilled = refilled;
        this.returned = returned;
        this.slotReads = slotReads;
        this.error = error;
    }

    /** Items pulled from the network into template buffers. */
    public int getRefilled() {
        return refilled;
    }

    /** Items given back from buffers because they were excess or no longer wanted. */
    public int getReturned() {
        return returned;
    }

    /** Real {@code getStackInSlot} calls made on the network during this call. */
    public int getSlotReads() {
        return slotReads;
    }

    /** True when a write failed and the call was rolled back. */
    public boolean hasError() {
        return error;
    }

    public boolean worked() {
        return refilled > 0 || returned > 0;
    }

    public int moved() {
        return refilled + returned;
    }
}
