package io.github.miguelsilvaporto.sccport.terminal;

import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Server side diffing of terminal snapshots. It produces a full list on open/resync and only
 * added, changed and removed entries afterwards.
 */
public final class TerminalDeltaTracker {

    public enum Kind {
        NONE,
        FULL,
        DELTA
    }

    public static final class Update {

        private final Kind kind;
        private final int baseVersion;
        private final int version;
        private final Map<ItemKey, Long> entries;

        private Update(Kind kind, int baseVersion, int version, Map<ItemKey, Long> entries) {
            this.kind = kind;
            this.baseVersion = baseVersion;
            this.version = version;
            this.entries = entries;
        }

        public Kind getKind() {
            return kind;
        }

        public int getBaseVersion() {
            return baseVersion;
        }

        public int getVersion() {
            return version;
        }

        /** Positive counts for a full update; changes with 0 meaning removed for a delta. */
        public Map<ItemKey, Long> getEntries() {
            return entries;
        }
    }

    private final Map<ItemKey, Long> sent = new LinkedHashMap<ItemKey, Long>();
    private final Map<ItemKey, Long> readOnly = Collections.unmodifiableMap(sent);
    private int version;
    private boolean started;

    public boolean isStarted() {
        return started;
    }

    /** The stock of the last comparison, not to be changed. */
    Map<ItemKey, Long> known() {
        return readOnly;
    }

    long count(ItemKey key) {
        Long count = sent.get(key);
        return count == null ? 0L : count.longValue();
    }

    public boolean matches(Map<ItemKey, Long> current) {
        return started && positive(current).equals(sent);
    }

    /** Compares in place: without a change nothing is copied. */
    public Update next(Map<ItemKey, Long> current, boolean forceFull) {
        if (!started || forceFull) {
            started = true;
            sent.clear();
            sent.putAll(positive(current));
            int previous = version++;
            return new Update(Kind.FULL, previous, version, new LinkedHashMap<ItemKey, Long>(sent));
        }
        Map<ItemKey, Long> changes = new LinkedHashMap<ItemKey, Long>();
        int present = 0;
        if (current != null) {
            for (Map.Entry<ItemKey, Long> entry : current.entrySet()) {
                ItemKey key = entry.getKey();
                Long now = entry.getValue();
                if (key == null || now == null || now.longValue() <= 0L) {
                    continue;
                }
                present++;
                if (!now.equals(sent.get(key))) {
                    changes.put(key, now);
                }
            }
        }
        sent.putAll(changes);
        if (sent.size() > present) {
            Iterator<ItemKey> known = sent.keySet()
                .iterator();
            while (known.hasNext()) {
                ItemKey key = known.next();
                Long now = current == null ? null : current.get(key);
                if (now == null || now.longValue() <= 0L) {
                    changes.put(key, Long.valueOf(0L));
                    known.remove();
                }
            }
        }
        if (changes.isEmpty()) {
            return new Update(Kind.NONE, version, version, Collections.<ItemKey, Long>emptyMap());
        }
        int previous = version++;
        return new Update(Kind.DELTA, previous, version, changes);
    }

    private static Map<ItemKey, Long> positive(Map<ItemKey, Long> source) {
        Map<ItemKey, Long> result = new LinkedHashMap<ItemKey, Long>();
        if (source == null) {
            return result;
        }
        for (Map.Entry<ItemKey, Long> entry : source.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null
                && entry.getValue()
                    .longValue() > 0L) {
                result.put(entry.getKey(), entry.getValue());
            }
        }
        return result;
    }
}
