package io.github.miguelsilvaporto.sccport.terminal;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * What one open terminal has been told and what it still has to be told. The first list and every
 * difference go out the same way: in parts that are limited by size and time, so the window can be
 * used from the first part on and no packet and no tick grows with the network.
 */
public final class TerminalFeed {

    /** Bytes of one part before it is packed. */
    static final int PART_BYTES = 64 * 1024;

    /** One packet for the player. */
    public static final class Part {

        private final boolean first;
        private final boolean loading;
        private final int baseVersion;
        private final int version;
        private final TerminalItemCodec.EncodeResult encoded;

        private Part(boolean first, boolean loading, int baseVersion, int version,
            TerminalItemCodec.EncodeResult encoded) {
            this.first = first;
            this.loading = loading;
            this.baseVersion = baseVersion;
            this.version = version;
            this.encoded = encoded;
        }

        /** True when the client has to forget what it knew before. */
        public boolean first() {
            return first;
        }

        /** True while the first list is under way: these kinds did not change, they are only new here. */
        public boolean loading() {
            return loading;
        }

        public int baseVersion() {
            return baseVersion;
        }

        public int version() {
            return version;
        }

        public TerminalItemCodec.EncodeResult encoded() {
            return encoded;
        }
    }

    private final TerminalItemCodec.ItemNameResolver resolver;
    private final Map<ItemKey, Long> told = new HashMap<ItemKey, Long>();
    private final Set<ItemKey> open = new LinkedHashSet<ItemKey>();
    private final Set<ItemKey> loadingKeys = new HashSet<ItemKey>();
    private final Set<ItemKey> unencodable = new HashSet<ItemKey>();
    private StockLog log;
    private long position;
    private int version;
    private boolean restart = true;

    public TerminalFeed() {
        this(TerminalItemCodec.REGISTRY);
    }

    TerminalFeed(TerminalItemCodec.ItemNameResolver resolver) {
        this.resolver = resolver;
    }

    /** Sends everything again from the beginning. */
    public void restart() {
        restart = true;
        log = null;
    }

    /** Takes over what changed in the log since the last call. */
    void follow(StockLog source) {
        if (restart) {
            told.clear();
            open.clear();
            open.addAll(
                source.stock()
                    .keySet());
            loadingKeys.clear();
            loadingKeys.addAll(open);
        } else if (source != log || !source.changedSince(position, open)) {
            // Another network, for example after a cable was placed: compare once.
            for (ItemKey key : told.keySet()) {
                if (source.count(key) <= 0L) {
                    open.add(key);
                }
            }
            for (Map.Entry<ItemKey, Long> entry : source.stock()
                .entrySet()) {
                if (!entry.getValue()
                    .equals(told.get(entry.getKey()))) {
                    open.add(entry.getKey());
                }
            }
        }
        log = source;
        position = source.end();
    }

    /** True when there is something to send. */
    public boolean hasOpen() {
        return log != null && (restart || !open.isEmpty());
    }

    /**
     * The next part, or null when nothing is left to tell. {@code always} makes an empty one when
     * the head of the window has news.
     */
    Part next(long deadlineNanos, boolean always) {
        if (log == null) {
            return null;
        }
        boolean loading = restart || !loadingKeys.isEmpty();
        TerminalItemCodec.Writer writer = new TerminalItemCodec.Writer(resolver, !restart);
        Iterator<ItemKey> keys = open.iterator();
        int looked = 0;
        while (keys.hasNext() && writer.size() < PART_BYTES) {
            if ((++looked & 15) == 0 && System.nanoTime() >= deadlineNanos) {
                break;
            }
            ItemKey key = keys.next();
            keys.remove();
            loadingKeys.remove(key);
            long now = log.count(key);
            Long before = told.get(key);
            if (now == (before == null ? 0L : before.longValue()) || unencodable.contains(key)) {
                continue;
            }
            if (writer.add(key, now)) {
                if (now <= 0L) {
                    told.remove(key);
                } else {
                    told.put(key, Long.valueOf(now));
                }
            } else {
                unencodable.add(key);
            }
        }
        TerminalItemCodec.EncodeResult encoded = writer.finish();
        if (!restart && encoded.getIncluded()
            .isEmpty()
            && encoded.getFailures()
                .isEmpty()
            && !always) {
            return null;
        }
        boolean first = restart;
        restart = false;
        int base = version;
        version++;
        return new Part(first, first || loading, base, version, encoded);
    }
}
