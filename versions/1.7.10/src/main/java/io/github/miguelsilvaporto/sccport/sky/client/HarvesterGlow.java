package io.github.miguelsilvaporto.sccport.sky.client;

import io.github.miguelsilvaporto.sccport.sky.SkyObject;

/** Client-side memory of which sky objects a harvester beam touched in the last 30 ticks. */
public final class HarvesterGlow {

    private static final long LIT_TICKS = 30L;
    private static final long[] LAST_SEEN = new long[SkyObject.values().length];

    private HarvesterGlow() {}

    public static void note(int beams, long gameTime) {
        for (SkyObject object : SkyObject.values()) {
            if ((beams & 1 << object.ordinal()) != 0) {
                LAST_SEEN[object.ordinal()] = gameTime == 0L ? 1L : gameTime;
            }
        }
    }

    public static boolean lit(SkyObject object, long gameTime) {
        if (object == null) {
            return false;
        }
        long seen = LAST_SEEN[object.ordinal()];
        if (seen <= 0L) {
            return false;
        }
        long delta = gameTime - seen;
        return delta >= 0L && delta <= LIT_TICKS;
    }

    public static void clear() {
        for (int i = 0; i < LAST_SEEN.length; i++) {
            LAST_SEEN[i] = 0L;
        }
    }
}
