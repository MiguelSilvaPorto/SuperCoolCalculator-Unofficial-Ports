/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Filters adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file client/screen/TerminalFilters.java. Fluid and autocrafting filters are left out.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Client-side terminal filters and mod counts. */
public final class TerminalFilters {

    public static final class ModCount {

        private final String id;
        private final int rows;

        public ModCount(String id, int rows) {
            this.id = id == null ? "" : id;
            this.rows = rows;
        }

        public String getId() {
            return id;
        }

        public int getRows() {
            return rows;
        }
    }

    private TerminalFilters() {}

    public static boolean any(String modId) {
        return modId != null && !modId.isEmpty();
    }

    /**
     * Counts entries per mod namespace. The "All mods" row is not included; a selected mod that
     * is no longer present is kept with a count of zero, as in the original window.
     */
    public static List<ModCount> modCounts(Iterable<TerminalEntry> entries, String selectedMod) {
        Map<String, Integer> counts = new LinkedHashMap<String, Integer>();
        if (entries != null) {
            for (TerminalEntry entry : entries) {
                if (entry == null) {
                    continue;
                }
                String mod = entry.getModId();
                if (mod == null || mod.isEmpty()) {
                    continue;
                }
                Integer current = counts.get(mod);
                counts.put(mod, Integer.valueOf(current == null ? 1 : current.intValue() + 1));
            }
        }
        if (selectedMod != null && !selectedMod.isEmpty()) {
            if (!counts.containsKey(selectedMod)) {
                counts.put(selectedMod, Integer.valueOf(0));
            }
        }
        List<ModCount> result = new ArrayList<ModCount>(counts.size());
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            result.add(
                new ModCount(
                    entry.getKey(),
                    entry.getValue()
                        .intValue()));
        }
        result.sort(new Comparator<ModCount>() {

            @Override
            public int compare(ModCount a, ModCount b) {
                int byRows = Integer.compare(b.getRows(), a.getRows());
                if (byRows != 0) {
                    return byRows;
                }
                return a.getId()
                    .toLowerCase(Locale.ROOT)
                    .compareTo(
                        b.getId()
                            .toLowerCase(Locale.ROOT));
            }
        });
        return result;
    }

    public static List<TerminalEntry> applyMod(List<TerminalEntry> entries, String modId) {
        if (entries == null) {
            return new ArrayList<TerminalEntry>();
        }
        if (modId == null || modId.isEmpty()) {
            return entries;
        }
        List<TerminalEntry> result = new ArrayList<TerminalEntry>(entries.size());
        for (TerminalEntry entry : entries) {
            if (entry != null && modId.equals(entry.getModId())) {
                result.add(entry);
            }
        }
        return result;
    }
}
