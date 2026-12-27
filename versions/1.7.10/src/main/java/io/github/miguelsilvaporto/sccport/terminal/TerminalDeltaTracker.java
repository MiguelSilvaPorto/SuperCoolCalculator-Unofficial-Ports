package io.github.miguelsilvaporto.sccport.terminal;

import java.util.Collection;
import java.util.Collections;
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

    private Map<ItemKey, Long> sent = new LinkedHashMap<ItemKey, Long>();
    private int version;
    private boolean started;

    public boolean isStarted() {
        return started;
    }

    public Map<ItemKey, Long> snapshot() {
        return new LinkedHashMap<ItemKey, Long>(sent);
    }

    public boolean matches(Map<ItemKey, Long> current) {
        return started && positive(current).equals(sent);
    }

    public Update next(Map<ItemKey, Long> current, boolean forceFull) {
        Map<ItemKey, Long> next = positive(current);
        if (!started || forceFull) {
            started = true;
            int previous = version;
            version++;
            sent = new LinkedHashMap<ItemKey, Long>(next);
            return new Update(Kind.FULL, previous, version, new LinkedHashMap<ItemKey, Long>(next));
        }
        Map<ItemKey, Long> changes = new LinkedHashMap<ItemKey, Long>();
        for (Map.Entry<ItemKey, Long> entry : sent.entrySet()) {
            ItemKey key = entry.getKey();
            Long now = next.get(key);
            if (now == null) {
                changes.put(key, Long.valueOf(0L));
            } else if (!now.equals(entry.getValue())) {
                changes.put(key, now);
            }
        }
        for (Map.Entry<ItemKey, Long> entry : next.entrySet()) {
            if (!sent.containsKey(entry.getKey())) {
                changes.put(entry.getKey(), entry.getValue());
            }
        }
        if (changes.isEmpty()) {
            return new Update(Kind.NONE, version, version, Collections.<ItemKey, Long>emptyMap());
        }
        int previous = version;
        version++;
        sent = new LinkedHashMap<ItemKey, Long>(next);
        return new Update(Kind.DELTA, previous, version, changes);
    }

    /** Forgets entries that could not be encoded, so they are never treated as delivered. */
    public void exclude(Collection<ItemKey> keys) {
        if (keys == null) {
            return;
        }
        for (ItemKey key : keys) {
            sent.remove(key);
        }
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
