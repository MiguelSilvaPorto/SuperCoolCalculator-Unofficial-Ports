/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Count flash adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/Flash.java and client/StorageMonitorRenderer.java (700 ms, 0.85 strength).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

/** Linear white flash after a displayed number changes. */
public final class MonitorFlash {

    public static final long DURATION_MS = 700L;
    public static final float STRENGTH = 0.85F;

    private long last = Long.MIN_VALUE;
    private long at;

    public float note(long value, long durationMs) {
        return note(value, durationMs, System.currentTimeMillis());
    }

    /** Same as {@link #note(long, long)} with an explicit clock, for tests and deterministic draws. */
    public float note(long value, long durationMs, long now) {
        if (value != last) {
            if (last != Long.MIN_VALUE) {
                at = now;
            }
            last = value;
        }
        if (at == 0L) {
            return 0.0F;
        }
        long elapsed = now - at;
        if (elapsed < 0L || elapsed >= durationMs) {
            return 0.0F;
        }
        return 1.0F - (float) elapsed / (float) durationMs;
    }

    public void reset() {
        last = Long.MIN_VALUE;
        at = 0L;
    }
}
