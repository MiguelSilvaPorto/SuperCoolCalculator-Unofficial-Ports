/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Flash duration and strength taken from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file client/StorageMonitorRenderer.java (count flash, 700 ms and 0.85 strength).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.HashMap;
import java.util.Map;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Short white flash played on a terminal slot whenever its stored amount changes. The 700 ms
 * duration mirrors the count flash of the original 1.7.3 storage monitor.
 */
public final class TerminalFlashes {

    public static final long FLASH_MS = 700L;
    public static final float STRENGTH = 0.85F;

    private final Map<ItemKey, Long> flashAt = new HashMap<ItemKey, Long>();

    /** Marks every key whose count differs between two synced full lists. */
    public void recordFull(Map<ItemKey, Long> before, Map<ItemKey, Long> after, long now) {
        if (before == null || after == null) {
            return;
        }
        for (Map.Entry<ItemKey, Long> entry : after.entrySet()) {
            ItemKey key = entry.getKey();
            if (key == null) {
                continue;
            }
            Long oldCount = before.get(key);
            Long newCount = entry.getValue();
            if (oldCount == null ? newCount != null : !oldCount.equals(newCount)) {
                flashAt.put(key, Long.valueOf(now));
            }
        }
        for (ItemKey key : before.keySet()) {
            if (key != null && !after.containsKey(key)) {
                flashAt.put(key, Long.valueOf(now));
            }
        }
    }

    /** Marks every key in a delta; a zero count means the item was removed. */
    public void recordChanges(Map<ItemKey, Long> changes, long now) {
        if (changes == null) {
            return;
        }
        for (ItemKey key : changes.keySet()) {
            if (key != null) {
                flashAt.put(key, Long.valueOf(now));
            }
        }
    }

    /** Linear fade from 1 at the change to 0 after 700 ms. */
    public float intensity(ItemKey key, long now) {
        if (key == null) {
            return 0.0F;
        }
        Long at = flashAt.get(key);
        if (at == null) {
            return 0.0F;
        }
        long elapsed = now - at.longValue();
        if (elapsed < 0L) {
            return 1.0F;
        }
        if (elapsed >= FLASH_MS) {
            flashAt.remove(key);
            return 0.0F;
        }
        return 1.0F - (float) elapsed / (float) FLASH_MS;
    }

    public void clear() {
        flashAt.clear();
    }
}
