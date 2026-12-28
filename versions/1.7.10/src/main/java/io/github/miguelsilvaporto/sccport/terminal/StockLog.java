package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Iterator;
import java.util.Map;
import java.util.WeakHashMap;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/**
 * The changes of one network's stock in the order they were seen. The stock is compared once for
 * all open terminals of the network, and only when its version changed; each terminal then reads
 * the kinds that changed since its last visit. Used on the server thread only.
 */
public final class StockLog {

    /** Older changes are forgotten; who missed them compares everything once. */
    static final int REMEMBERED = 65536;
    /** At most about one part in twenty of the time goes into comparing. */
    private static final long NANOS_PER_TICK_OF_PAUSE = 2_500_000L;

    private static final Map<NetworkView, StockLog> LOGS = new WeakHashMap<NetworkView, StockLog>();

    private final TerminalDeltaTracker tracker = new TerminalDeltaTracker();
    private final ArrayDeque<ItemKey> changes = new ArrayDeque<ItemKey>();
    private long end;
    private long seenVersion;
    private long lookedAt = Long.MIN_VALUE;
    private long pauseUntil = Long.MIN_VALUE;
    private int comparisons;

    static StockLog of(NetworkView network) {
        StockLog log = LOGS.get(network);
        if (log == null) {
            log = new StockLog();
            LOGS.put(network, log);
        }
        return log;
    }

    public static void clear() {
        LOGS.clear();
    }

    /**
     * Looks at the stock again, at most once in a tick no matter how many terminals ask. False when
     * the last look was so expensive that the next one has to wait a little.
     */
    boolean look(NetworkView network, long tick, boolean touched) {
        long version = network.version();
        // Only a change this window's click caused may skip the wait: machines and pipes change
        // the version nearly every tick, and comparing the whole list then would never pause.
        boolean changed = tracker.isStarted() && version != seenVersion;
        boolean clicked = touched && changed;
        if (lookedAt == tick && !clicked) {
            return true;
        }
        if (!clicked && tracker.isStarted() && tick < pauseUntil && tick > lookedAt) {
            return false;
        }
        if (tracker.isStarted() && !changed) {
            // Nothing changed and the network reads its storages on its own; a poll costs no read.
            lookedAt = tick;
            return !network.isDiscovering();
        }
        lookedAt = tick;
        if (network.isDiscovering()) {
            return false;
        }
        Map<ItemKey, Long> stock = network.list();
        long afterList = network.version();
        if (afterList != version) {
            version = afterList;
        }
        look(stock, version, tick);
        return true;
    }

    void look(Map<ItemKey, Long> stock, long version, long tick) {
        if (tracker.isStarted() && version == seenVersion) {
            return;
        }
        long start = System.nanoTime();
        comparisons++;
        seenVersion = version;
        TerminalDeltaTracker.Update update = tracker.next(stock, false);
        if (update.getKind() == TerminalDeltaTracker.Kind.DELTA) {
            for (ItemKey key : update.getEntries()
                .keySet()) {
                changes.addLast(key);
                end++;
            }
            while (changes.size() > REMEMBERED) {
                changes.removeFirst();
            }
        }
        pauseUntil = tick + (System.nanoTime() - start) / NANOS_PER_TICK_OF_PAUSE;
    }

    /** Tick from which the next look is allowed again after an expensive comparison. */
    long resumeTick() {
        return pauseUntil;
    }

    boolean paused(long tick) {
        return tick < pauseUntil;
    }

    /** Rises when the stock was seen to change; stays the same while nothing happens. */
    long version() {
        return seenVersion;
    }

    /** Position after the newest change. */
    long end() {
        return end;
    }

    /** Adds the kinds changed since a position. False when they are not remembered anymore. */
    boolean changedSince(long position, Collection<ItemKey> target) {
        long first = end - changes.size();
        if (position < first || position > end) {
            return false;
        }
        Iterator<ItemKey> newest = changes.descendingIterator();
        for (long i = position; i < end; i++) {
            target.add(newest.next());
        }
        return true;
    }

    long count(ItemKey key) {
        return tracker.count(key);
    }

    /** All kinds in stock, not to be changed or kept. */
    Map<ItemKey, Long> stock() {
        return tracker.known();
    }

    /** Visible for tests: how many times the whole stock was compared. */
    int comparisons() {
        return comparisons;
    }
}
