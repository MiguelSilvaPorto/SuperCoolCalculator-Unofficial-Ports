/*
 * Logic and values ported from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt for the original files.
 */
package io.github.miguelsilvaporto.sccport.transfer;

/**
 * Idle pacing of the Transfer Calculator. These are the numbers from
 * {@code TransferCalculatorBlockEntity.serverTick()}: an idle calculator waits longer between
 * passes, up to 20 ticks, and a worked pass or a neighbour change resets the wait.
 */
public final class TransferPacing {

    public static final int IDLE_MAX_WAIT = 20;
    public static final int IDLE_RESTED = 4;
    public static final int MAX_IDLE_RUNS = 8;

    private TransferPacing() {}

    /** Mirrors {@code idleRuns = worked ? 0 : min(idleRuns + 1, 8)} in serverTick(). */
    public static int nextIdleRuns(int idleRuns, boolean worked) {
        if (worked) {
            return 0;
        }
        return Math.min(Math.max(0, idleRuns) + 1, MAX_IDLE_RUNS);
    }

    /**
     * Cooldown in ticks after a pass. A working pass uses the tier's base interval. An idle pass
     * uses {@code max(base, min(20, base << min(idleRuns, 5)))}. The base interval is already
     * larger than 20 for Basic and Red Dwarf, so only faster tiers slow down while idle.
     */
    public static int nextCooldown(TransferTier tier, boolean worked, int idleRuns) {
        int base = Math.max(1, tier.ticksPerOperation());
        if (worked) {
            return base;
        }
        int shifted = base << Math.min(Math.max(0, idleRuns), 5);
        return Math.max(base, Math.min(IDLE_MAX_WAIT, shifted));
    }

    /** Mirrors the idleRuns >= 4 check that resets the adaptive pace strikes. */
    public static boolean pacedRest(int idleRuns) {
        return idleRuns >= IDLE_RESTED;
    }

    /** Mirrors wake(): a neighbour change clears the idle count and makes the next tick run. */
    public static int wakeIdleRuns() {
        return 0;
    }
}
