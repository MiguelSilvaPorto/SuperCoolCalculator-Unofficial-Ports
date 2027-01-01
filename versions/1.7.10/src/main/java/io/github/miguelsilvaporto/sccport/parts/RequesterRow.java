/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Requester row values and limits adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/RequesterBlockEntity.java (Row, INTERVALS, BATCHES).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** One of the six Requester rows. */
public final class RequesterRow {

    public static final int DEFAULT_INTERVAL = 3;
    public static final long DEFAULT_AMOUNT = 64L;
    public static final long MAX_AMOUNT = 999999999L;

    public ItemKey item;
    public FluidKey fluid;
    public long amount = DEFAULT_AMOUNT;
    public int interval = DEFAULT_INTERVAL;
    public int batch;
    public boolean enabled;
    public String state = "off";
    public long have;
    public long nextAt;
    public int period;
    public int fails;
    public int jobFails;
    public String gap = "";
    public String lastFail = "";
    public long jobId;
    transient boolean inFlight;
    transient int waiting;
    transient int requestId;

    public int intervalSeconds() {
        return TileEntityRequester.INTERVALS[Math.max(0, Math.min(TileEntityRequester.INTERVALS.length - 1, interval))];
    }

    public int batchSize() {
        return Math.max(0, Math.min(9999, batch));
    }

    public long maxAmount() {
        return MAX_AMOUNT;
    }

    public long batchUnits() {
        return batchSize();
    }

    /** Rounds a missing amount up to the row's batch size and never above one order. */
    public long roundedMissing(long missing) {
        if (missing <= 0L) {
            return 0L;
        }
        long unit = batchUnits();
        if (unit > 0L) {
            missing = ((missing + unit - 1L) / unit) * unit;
        }
        return Math.min(missing, RequesterOrders.MAX_ORDER);
    }

    public int nextBatch(int direction) {
        int current = batchSize();
        if (direction >= 0) {
            for (int value : TileEntityRequester.BATCHES) {
                if (value > current) {
                    return value;
                }
            }
            return 0;
        }
        int result = 0;
        for (int value : TileEntityRequester.BATCHES) {
            if (value < current) {
                result = value;
            }
        }
        if (current <= 0) {
            result = TileEntityRequester.BATCHES[TileEntityRequester.BATCHES.length - 1];
        }
        return result;
    }

    public void clearGap() {
        gap = "";
        fails = 0;
    }

    public void clearJobFails() {
        jobFails = 0;
        lastFail = "";
    }

    void resetOrderState() {
        jobId = 0L;
        inFlight = false;
        waiting = 0;
        nextAt = 0L;
        period = 0;
        requestId++;
    }
}
