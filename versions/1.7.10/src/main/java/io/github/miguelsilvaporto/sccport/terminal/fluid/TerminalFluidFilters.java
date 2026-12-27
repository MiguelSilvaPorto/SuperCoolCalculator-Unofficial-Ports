/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Filter rules adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file client/screen/TerminalFilters.java, translated to fluid entries.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.fluid;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.miguelsilvaporto.sccport.terminal.TerminalFilters;

/** Mod counts and mod filtering for fluid rows, with the same rules as the item filters. */
public final class TerminalFluidFilters {

    private TerminalFluidFilters() {}

    public static List<TerminalFilters.ModCount> modCounts(Iterable<TerminalFluidEntry> entries, String selectedMod) {
        Map<String, Integer> counts = new LinkedHashMap<String, Integer>();
        if (entries != null) {
            for (TerminalFluidEntry entry : entries) {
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
        if (selectedMod != null && !selectedMod.isEmpty() && !counts.containsKey(selectedMod)) {
            counts.put(selectedMod, Integer.valueOf(0));
        }
        List<TerminalFilters.ModCount> result = new ArrayList<TerminalFilters.ModCount>(counts.size());
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            result.add(
                new TerminalFilters.ModCount(
                    entry.getKey(),
                    entry.getValue()
                        .intValue()));
        }
        result.sort(new Comparator<TerminalFilters.ModCount>() {

            @Override
            public int compare(TerminalFilters.ModCount first, TerminalFilters.ModCount second) {
                int byRows = Integer.compare(second.getRows(), first.getRows());
                if (byRows != 0) {
                    return byRows;
                }
                return first.getId()
                    .toLowerCase(Locale.ROOT)
                    .compareTo(
                        second.getId()
                            .toLowerCase(Locale.ROOT));
            }
        });
        return result;
    }

    public static List<TerminalFluidEntry> applyMod(List<TerminalFluidEntry> entries, String modId) {
        if (entries == null) {
            return new ArrayList<TerminalFluidEntry>();
        }
        if (modId == null || modId.isEmpty()) {
            return entries;
        }
        List<TerminalFluidEntry> result = new ArrayList<TerminalFluidEntry>(entries.size());
        for (TerminalFluidEntry entry : entries) {
            if (entry != null && modId.equals(entry.getModId())) {
                result.add(entry);
            }
        }
        return result;
    }

    public static boolean any(String modId) {
        return TerminalFilters.any(modId);
    }
}
