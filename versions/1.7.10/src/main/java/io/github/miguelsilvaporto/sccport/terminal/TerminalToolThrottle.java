/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Per-player rate limit of the server-side terminal tools (network check and machine overview),
 * adapted from the game-time throttles of Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/NetCheck.java and network/MachineOverview.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/** Keeps any number of cheap diagnostic requests from running every tick. */
public final class TerminalToolThrottle {

    private static final int MAX_PLAYERS = 256;

    private final long[] intervals;

    private static final class Entry {

        final long[] last;

        Entry(int slots) {
            last = new long[slots];
            for (int i = 0; i < slots; i++) {
                last[i] = Long.MIN_VALUE;
            }
        }
    }

    private final Map<UUID, Entry> players = new HashMap<UUID, Entry>();

    public TerminalToolThrottle(long... intervals) {
        this.intervals = intervals == null ? new long[0] : intervals.clone();
    }

    /** True when this player's request of {@code slot} is allowed; the first request always is. */
    public synchronized boolean allow(UUID player, int slot, long gameTime) {
        if (player == null || slot < 0 || slot >= intervals.length) {
            return false;
        }
        Entry entry = players.get(player);
        if (entry == null) {
            entry = new Entry(intervals.length);
            if (players.size() >= MAX_PLAYERS) {
                prune(gameTime);
            }
            players.put(player, entry);
        }
        long last = entry.last[slot];
        if (last != Long.MIN_VALUE && gameTime >= last && gameTime - last < intervals[slot]) {
            return false;
        }
        entry.last[slot] = gameTime;
        return true;
    }

    /** Drops players whose last request is older than five minutes of game time. */
    public synchronized void prune(long gameTime) {
        long keep = gameTime - 6000L;
        Iterator<Map.Entry<UUID, Entry>> iterator = players.entrySet()
            .iterator();
        while (iterator.hasNext()) {
            Entry entry = iterator.next()
                .getValue();
            boolean old = true;
            for (long value : entry.last) {
                if (value == Long.MIN_VALUE || value > keep) {
                    old = false;
                    break;
                }
            }
            if (old) {
                iterator.remove();
            }
        }
    }

    public synchronized void clear() {
        players.clear();
    }

    public synchronized int size() {
        return players.size();
    }
}
