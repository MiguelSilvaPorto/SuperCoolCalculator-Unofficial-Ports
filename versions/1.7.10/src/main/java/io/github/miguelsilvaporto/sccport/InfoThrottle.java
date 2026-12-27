package io.github.miguelsilvaporto.sccport;

/**
 * Lets a server send connector window numbers when the game tick is due: at most once per ten
 * ticks (twice a second) while a window is open. The first call always sends.
 */
public final class InfoThrottle {

    public static final long INTERVAL_TICKS = 10L;
    private long last = Long.MIN_VALUE;

    public boolean due(long gameTime) {
        if (last == Long.MIN_VALUE || gameTime < last || gameTime - last >= INTERVAL_TICKS) {
            last = gameTime;
            return true;
        }
        return false;
    }

    public void reset() {
        last = Long.MIN_VALUE;
    }
}
