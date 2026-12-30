package io.github.miguelsilvaporto.sccport.terminal;

/** Lets a limited number of requests through in one tick and drops the others. */
public final class RequestLimit {

    /** More than a sweep over all slots needs, also when a slow line delivers two ticks at once. */
    public static final int PER_TICK = 40;

    private long tick = Long.MIN_VALUE;
    private int used;

    public boolean allow(long now) {
        if (now != tick) {
            tick = now;
            used = 0;
        }
        if (used >= PER_TICK) {
            return false;
        }
        used++;
        return true;
    }
}
