/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Search and sorting rules adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * files client/screen/SortMode.java, TerminalCategory.java and NetworkTerminalScreen.java,
 * translated to fluid entries.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.fluid;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.miguelsilvaporto.sccport.terminal.TerminalCategory;
import io.github.miguelsilvaporto.sccport.terminal.TerminalSearch;

/** Search, category, sorting and filter view functions for fluid rows. */
public final class TerminalFluidSearch {

    public interface NameSource {

        String nameOf(TerminalFluidKey key);

        String modIdOf(TerminalFluidKey key);
    }

    public static final NameSource DEFAULT_NAMES = new NameSource() {

        @Override
        public String nameOf(TerminalFluidKey key) {
            return TerminalFluidNames.nameOf(key);
        }

        @Override
        public String modIdOf(TerminalFluidKey key) {
            return TerminalFluidNames.modIdOf(key);
        }
    };

    private TerminalFluidSearch() {}

    /** Category rule: every fluid belongs to ALL and FLUIDS; no fluid belongs to other categories. */
    public static boolean matchesCategory(TerminalCategory category, TerminalFluidKey key) {
        if (key == null || key.getFluid() == null) {
            return false;
        }
        TerminalCategory selected = category == null ? TerminalCategory.ALL : category;
        return selected == TerminalCategory.ALL || selected == TerminalCategory.FLUIDS;
    }

    public static TerminalFluidEntry entryOf(TerminalFluidKey key, long amount) {
        return entryOf(key, amount, DEFAULT_NAMES);
    }

    public static TerminalFluidEntry entryOf(TerminalFluidKey key, long amount, NameSource names) {
        NameSource chosen = names == null ? DEFAULT_NAMES : names;
        return new TerminalFluidEntry(key, amount, chosen.nameOf(key), chosen.modIdOf(key));
    }

    public static List<TerminalFluidEntry> entries(Map<TerminalFluidKey, Long> totals) {
        return entries(totals, DEFAULT_NAMES);
    }

    public static List<TerminalFluidEntry> entries(Map<TerminalFluidKey, Long> totals, NameSource names) {
        List<TerminalFluidEntry> result = new ArrayList<TerminalFluidEntry>();
        if (totals == null) {
            return result;
        }
        for (Map.Entry<TerminalFluidKey, Long> entry : totals.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            long amount = entry.getValue()
                .longValue();
            if (amount > 0L) {
                result.add(entryOf(entry.getKey(), amount, names));
            }
        }
        return result;
    }

    public static List<TerminalFluidEntry> filter(List<TerminalFluidEntry> entries, String query) {
        List<TerminalFluidEntry> result = new ArrayList<TerminalFluidEntry>();
        if (entries == null) {
            return result;
        }
        for (TerminalFluidEntry entry : entries) {
            if (entry != null && TerminalSearch.matches(entry.getName(), entry.getModId(), query)) {
                result.add(entry);
            }
        }
        return result;
    }

    public static List<TerminalFluidEntry> filter(List<TerminalFluidEntry> entries, String query,
        TerminalCategory category) {
        List<TerminalFluidEntry> result = new ArrayList<TerminalFluidEntry>();
        if (entries == null) {
            return result;
        }
        for (TerminalFluidEntry entry : entries) {
            if (entry != null && matchesCategory(category, entry.getKey())
                && TerminalSearch.matches(entry.getName(), entry.getModId(), query)) {
                result.add(entry);
            }
        }
        return result;
    }

    public static List<TerminalFluidEntry> sort(List<TerminalFluidEntry> entries, final TerminalSearch.SortMode mode) {
        return sort(entries, mode, (TerminalFluidRecency) null);
    }

    public static List<TerminalFluidEntry> sort(List<TerminalFluidEntry> entries, final TerminalSearch.SortMode mode,
        final TerminalFluidRecency recency) {
        List<TerminalFluidEntry> result = new ArrayList<TerminalFluidEntry>(
            entries == null ? Collections.<TerminalFluidEntry>emptyList() : entries);
        final TerminalSearch.SortMode selected = mode == null ? TerminalSearch.SortMode.COUNT : mode;
        Collections.sort(result, new Comparator<TerminalFluidEntry>() {

            @Override
            public int compare(TerminalFluidEntry first, TerminalFluidEntry second) {
                if (selected == TerminalSearch.SortMode.COUNT) {
                    int byAmount = Long.compare(second.getAmount(), first.getAmount());
                    if (byAmount != 0) {
                        return byAmount;
                    }
                    int byName = compareNames(first, second);
                    if (byName != 0) {
                        return byName;
                    }
                } else if (selected == TerminalSearch.SortMode.NAME) {
                    int byName = compareNames(first, second);
                    if (byName != 0) {
                        return byName;
                    }
                    int byAmount = Long.compare(second.getAmount(), first.getAmount());
                    if (byAmount != 0) {
                        return byAmount;
                    }
                } else if (selected == TerminalSearch.SortMode.MOD) {
                    int byMod = compareModIds(first, second);
                    if (byMod != 0) {
                        return byMod;
                    }
                    int byName = compareNames(first, second);
                    if (byName != 0) {
                        return byName;
                    }
                    int byAmount = Long.compare(second.getAmount(), first.getAmount());
                    if (byAmount != 0) {
                        return byAmount;
                    }
                } else if (selected == TerminalSearch.SortMode.ID) {
                    int byId = first.getKey()
                        .getName()
                        .compareTo(
                            second.getKey()
                                .getName());
                    if (byId != 0) {
                        return byId;
                    }
                    int byTag = first.getKey()
                        .sortKey()
                        .compareTo(
                            second.getKey()
                                .sortKey());
                    if (byTag != 0) {
                        return byTag;
                    }
                    int byAmount = Long.compare(second.getAmount(), first.getAmount());
                    if (byAmount != 0) {
                        return byAmount;
                    }
                } else if (selected == TerminalSearch.SortMode.RECENT) {
                    long recentFirst = recency == null ? 0L : recency.of(first.getKey());
                    long recentSecond = recency == null ? 0L : recency.of(second.getKey());
                    int byRecent = Long.compare(recentSecond, recentFirst);
                    if (byRecent != 0) {
                        return byRecent;
                    }
                    int byAmount = Long.compare(second.getAmount(), first.getAmount());
                    if (byAmount != 0) {
                        return byAmount;
                    }
                    int byName = compareNames(first, second);
                    if (byName != 0) {
                        return byName;
                    }
                } else {
                    int byName = compareNames(first, second);
                    if (byName != 0) {
                        return byName;
                    }
                    int byAmount = Long.compare(second.getAmount(), first.getAmount());
                    if (byAmount != 0) {
                        return byAmount;
                    }
                }
                return first.getKey()
                    .sortKey()
                    .compareTo(
                        second.getKey()
                            .sortKey());
            }
        });
        return result;
    }

    private static int compareModIds(TerminalFluidEntry first, TerminalFluidEntry second) {
        String firstMod = first.getModId() == null ? "" : first.getModId();
        String secondMod = second.getModId() == null ? "" : second.getModId();
        int ignoredCase = firstMod.compareToIgnoreCase(secondMod);
        if (ignoredCase != 0) {
            return ignoredCase;
        }
        return firstMod.compareTo(secondMod);
    }

    private static int compareNames(TerminalFluidEntry first, TerminalFluidEntry second) {
        String firstName = first.getName() == null ? "" : first.getName();
        String secondName = second.getName() == null ? "" : second.getName();
        int ignoredCase = firstName.compareToIgnoreCase(secondName);
        if (ignoredCase != 0) {
            return ignoredCase;
        }
        return firstName.compareTo(secondName);
    }

    public static List<TerminalFluidEntry> view(Map<TerminalFluidKey, Long> totals, String query,
        TerminalSearch.SortMode mode) {
        return sort(filter(entries(totals), query), mode);
    }

    public static List<TerminalFluidEntry> view(Map<TerminalFluidKey, Long> totals, String query,
        TerminalSearch.SortMode mode, TerminalCategory category, String modId, TerminalFluidRecency recency) {
        return view(totals, query, mode, category, modId, recency, DEFAULT_NAMES);
    }

    public static List<TerminalFluidEntry> view(Map<TerminalFluidKey, Long> totals, String query,
        TerminalSearch.SortMode mode, TerminalCategory category, String modId, TerminalFluidRecency recency,
        NameSource names) {
        List<TerminalFluidEntry> filtered = filter(entries(totals, names), query, category);
        return sort(TerminalFluidFilters.applyMod(filtered, modId), mode, recency);
    }

    /** Stable id text of a fluid row: registry name, optionally with the NBT tag. */
    public static String idOf(TerminalFluidKey key) {
        if (key == null || key.getFluid() == null) {
            return "";
        }
        String name = key.getName();
        return name == null ? "" : name.toLowerCase(Locale.ROOT);
    }
}
