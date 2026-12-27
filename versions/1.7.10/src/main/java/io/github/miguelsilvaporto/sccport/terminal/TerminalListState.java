package io.github.miguelsilvaporto.sccport.terminal;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Client side mirror of the terminal list, updated by full lists and deltas. */
public final class TerminalListState {

    public enum ApplyResult {
        APPLIED,
        GAP
    }

    private final Map<ItemKey, Long> items = new LinkedHashMap<ItemKey, Long>();
    private final Map<ItemKey, Long> readOnly = Collections.unmodifiableMap(items);
    private int version;
    private boolean synced;

    public boolean isSynced() {
        return synced;
    }

    /** The living list itself, to look at only. */
    public Map<ItemKey, Long> items() {
        return readOnly;
    }

    public Map<ItemKey, Long> snapshot() {
        return new LinkedHashMap<ItemKey, Long>(items);
    }

    public ApplyResult applyFull(int fullVersion, Map<ItemKey, Long> full) {
        items.clear();
        if (full != null) {
            for (Map.Entry<ItemKey, Long> entry : full.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null
                    && entry.getValue()
                        .longValue() > 0L) {
                    items.put(entry.getKey(), entry.getValue());
                }
            }
        }
        version = fullVersion;
        synced = true;
        return ApplyResult.APPLIED;
    }

    public ApplyResult applyDelta(int baseVersion, int newVersion, Map<ItemKey, Long> changes) {
        if (!synced || baseVersion != version) {
            return ApplyResult.GAP;
        }
        if (changes != null) {
            for (Map.Entry<ItemKey, Long> entry : changes.entrySet()) {
                ItemKey key = entry.getKey();
                Long count = entry.getValue();
                if (key == null) {
                    continue;
                }
                if (count == null || count.longValue() <= 0L) {
                    items.remove(key);
                } else {
                    items.put(key, count);
                }
            }
        }
        version = newVersion;
        return ApplyResult.APPLIED;
    }

}
