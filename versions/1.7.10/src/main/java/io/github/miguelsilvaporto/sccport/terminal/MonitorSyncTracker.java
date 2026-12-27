/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Throttled change-only sync of monitor screens; the original syncs only when a displayed value
 * changed (StorageMonitorBlockEntity.serverTick / CalculatorMonitorBlockEntity.sample).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.nbt.NBTTagCompound;

/**
 * Server side gate for one monitor: remembers the last display snapshot actually seen by this
 * monitor, marks dirty only when that snapshot changed, and allows at most one send every
 * {@link #MIN_INTERVAL_TICKS} ticks. A dirty snapshot is kept when nobody can see the monitor.
 */
public final class MonitorSyncTracker {

    /** At most 4 updates a second (5 ticks), well below a few per second. */
    public static final int MIN_INTERVAL_TICKS = 5;

    private NBTTagCompound last;
    private boolean dirty;
    private long lastSentTick = Long.MIN_VALUE;

    public boolean note(NBTTagCompound snapshot) {
        NBTTagCompound copy = snapshot == null ? null : (NBTTagCompound) snapshot.copy();
        if (copy == null ? last == null : copy.equals(last)) {
            return false;
        }
        last = copy;
        dirty = true;
        return true;
    }

    public boolean isDirty() {
        return dirty;
    }

    /** True only when something changed, the tick gap passed and there is someone to see it. */
    public boolean canSend(long nowTick, boolean anyoneVisible) {
        if (!dirty || !anyoneVisible) {
            return false;
        }
        return lastSentTick == Long.MIN_VALUE || nowTick - lastSentTick >= MIN_INTERVAL_TICKS;
    }

    public void sent(long nowTick) {
        dirty = false;
        lastSentTick = nowTick;
    }

    public void reset() {
        last = null;
        dirty = false;
        lastSentTick = Long.MIN_VALUE;
    }
}
