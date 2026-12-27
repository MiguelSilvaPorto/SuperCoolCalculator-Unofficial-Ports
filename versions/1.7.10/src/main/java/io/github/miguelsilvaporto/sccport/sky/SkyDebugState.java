package io.github.miguelsilvaporto.sccport.sky;

/** Client-only freezes the animation clock of the sky for comparisons and screenshots. */
public final class SkyDebugState {

    public static final long ANIMATION_PERIOD = 240000L;

    private static volatile boolean frozen;
    private static volatile long frozenAnimationTime;

    private SkyDebugState() {}

    public static void freezeAnimationTime(long ticks) {
        frozenAnimationTime = ticks;
        frozen = true;
    }

    public static void clearFreeze() {
        frozen = false;
        frozenAnimationTime = 0L;
    }

    public static boolean isFrozen() {
        return frozen;
    }

    public static long getFrozenAnimationTime() {
        return frozenAnimationTime;
    }

    /** Animation clock in ticks: the frozen value when set, otherwise gameTime % 240000 + partialTick. */
    public static double animationTime(long totalWorldTime, float partialTick) {
        if (frozen) {
            return (double) frozenAnimationTime;
        }
        return (double) (totalWorldTime % ANIMATION_PERIOD) + partialTick;
    }
}
