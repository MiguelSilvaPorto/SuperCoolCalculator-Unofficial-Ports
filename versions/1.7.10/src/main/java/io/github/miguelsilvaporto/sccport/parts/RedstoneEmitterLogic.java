/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Redstone emitter thresholds adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/RedstoneEmitterBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

/** Pure rules of the Calculated Redstone Emitter. */
public final class RedstoneEmitterLogic {

    public static final int MODE_AT_LEAST = 0;
    public static final int MODE_AT_MOST = 1;
    public static final int INTERVAL = 10;
    public static final long MAX_AMOUNT = 999999L;
    public static final int DEFAULT_AMOUNT = 64;

    private RedstoneEmitterLogic() {}

    public static long clampAmount(long amount) {
        return Math.max(0L, Math.min(MAX_AMOUNT, amount));
    }

    public static int normalizeMode(int mode) {
        return mode == MODE_AT_MOST ? MODE_AT_MOST : MODE_AT_LEAST;
    }

    /** At least: signal once stock reaches the amount. At most: signal once it drops to it. */
    public static boolean shouldSignal(boolean hasItem, int mode, long have, long amount) {
        if (!hasItem) {
            return false;
        }
        return normalizeMode(mode) == MODE_AT_LEAST ? have >= amount : have <= amount;
    }
}
