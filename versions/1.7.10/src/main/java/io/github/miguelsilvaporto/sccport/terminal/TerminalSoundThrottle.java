/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Sound throttling adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file network/SccSounds.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.Map;
import java.util.WeakHashMap;

/** Allows a sound to a player at most once every {@link #GAP_TICKS} game ticks. */
public final class TerminalSoundThrottle {

    public static final int GAP_TICKS = 5;

    private final Map<Object, Long> lastPlayed = new WeakHashMap<Object, Long>();

    public synchronized boolean allows(Object player, long nowTicks) {
        if (player == null) {
            return false;
        }
        Long previous = lastPlayed.get(player);
        if (previous != null && nowTicks - previous.longValue() < GAP_TICKS) {
            return false;
        }
        lastPlayed.put(player, Long.valueOf(nowTicks));
        return true;
    }

    public synchronized void clear() {
        lastPlayed.clear();
    }
}
