/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Tick-throttled structure survey cache for the ghost preview and the crosshair hint.
 * Adapted from the preview rules of Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.structure;

import java.util.HashMap;
import java.util.Map;

/**
 * Reuses one survey per core position for ten game ticks. The renderer and the HUD call it
 * only after the held-item check, so nothing is scanned while no relevant part is held.
 */
public final class StructureScanCache {

    /** Two scans per second while the player holds a part near the core. */
    public static final int SCAN_INTERVAL_TICKS = 10;

    private final Map<Long, Entry> entries = new HashMap<Long, Entry>();

    public StructureSurvey survey(StructureView view, long now, int x, int y, int z, StructureKind kind, int size) {
        if (kind == null) {
            return null;
        }
        int normalized = kind.normalizedSize(size);
        long posKey = pack(x, y, z);
        Entry entry = entries.get(Long.valueOf(posKey));
        if (entry == null || entry.kind != kind
            || entry.size != normalized
            || now < entry.tick
            || now - entry.tick >= SCAN_INTERVAL_TICKS) {
            StructureSurvey survey = kind.survey(view, x, y, z, normalized, 0);
            if (entry == null) {
                entry = new Entry();
                entries.put(Long.valueOf(posKey), entry);
            }
            entry.kind = kind;
            entry.size = normalized;
            entry.tick = now;
            entry.survey = survey;
        }
        return entry.survey;
    }

    public void clear() {
        entries.clear();
    }

    private static long pack(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | ((long) y & 0xFFFL);
    }

    private static final class Entry {

        StructureKind kind;
        int size;
        long tick;
        StructureSurvey survey;
    }
}
