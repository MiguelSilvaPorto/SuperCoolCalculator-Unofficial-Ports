/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Sort modes adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file client/screen/SortMode.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Client-side search and sorting of terminal entries. */
public final class TerminalSearch {

    public enum SortMode {

        COUNT("amount"),
        NAME("name"),
        MOD("mod"),
        ID("id"),
        RECENT("recent");

        private final String key;

        SortMode(String key) {
            this.key = key;
        }

        public String key() {
            return key;
        }

        public String labelKey() {
            return "scc.sort." + key;
        }

        public SortMode next() {
            SortMode[] values = values();
            return values[(ordinal() + 1) % values.length];
        }

        /** Returns the mode for a saved key, or null when it is unknown. */
        public static SortMode byKey(String key) {
            if (key == null) {
                return null;
            }
            for (SortMode mode : values()) {
                if (mode.key.equals(key)) {
                    return mode;
                }
            }
            return null;
        }
    }

    private static final Pattern ACCENTS = Pattern.compile("\\p{M}+");

    private TerminalSearch() {}

    public static String modIdOf(Item item) {
        if (item == null) {
            return "";
        }
        String registryName = Item.itemRegistry.getNameForObject(item);
        if (registryName == null || registryName.isEmpty()) {
            return "";
        }
        int colon = registryName.indexOf(':');
        return colon > 0 ? registryName.substring(0, colon) : registryName;
    }

    /** Folded names of the mods, as players know them: TConstruct is "tinkers' construct tinkersconstruct". */
    static final Map<String, String> MOD_NAMES = new java.util.concurrent.ConcurrentHashMap<String, String>();

    private static String modName(String modId) {
        if (modId == null || modId.isEmpty()) {
            return "";
        }
        String known = MOD_NAMES.get(modId);
        if (known != null) {
            return known;
        }
        String name = "";
        try {
            for (Map.Entry<String, cpw.mods.fml.common.ModContainer> mod : cpw.mods.fml.common.Loader.instance()
                .getIndexedModList()
                .entrySet()) {
                if (mod.getKey()
                    .equalsIgnoreCase(modId)) {
                    name = mod.getValue()
                        .getName();
                    break;
                }
            }
        } catch (Throwable ignored) {
            // No mod list while starting and in tests: the id alone has to do.
            return "";
        }
        known = searchable(name);
        MOD_NAMES.put(modId, known);
        return known;
    }

    /** A name with its spaces and signs, and once more without them. */
    static String searchable(String name) {
        String folded = fold(name);
        return folded + ' ' + folded.replaceAll("[^a-z0-9]", "");
    }

    /** Small letters without accents, so that "agua" finds "\u00C1gua". */
    public static String fold(String text) {
        return text == null ? ""
            : ACCENTS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD))
                .replaceAll("")
                .toLowerCase(Locale.ROOT);
    }

    /** The words of a search, prepared once for all lines. */
    static final class Query {

        private final List<String> names = new ArrayList<String>();
        private final List<String> mods = new ArrayList<String>();

        Query(String text) {
            String trimmed = text == null ? "" : text.trim();
            if (trimmed.isEmpty()) {
                return;
            }
            for (String word : trimmed.split("\\s+")) {
                String folded = fold(word);
                if (folded.startsWith("@")) {
                    mods.add(folded.substring(1));
                } else {
                    names.add(folded);
                }
            }
        }

        boolean matches(String foldedName, String modId) {
            if (!mods.isEmpty()) {
                String lower = (modId == null ? "" : modId).toLowerCase(Locale.ROOT);
                String shown = modName(modId);
                for (String mod : mods) {
                    if (!lower.contains(mod) && !shown.contains(mod)) {
                        return false;
                    }
                }
            }
            for (String name : names) {
                if (!foldedName.contains(name)) {
                    return false;
                }
            }
            return true;
        }

        /** A line whose name is not known yet is found later, when it is. */
        boolean matches(TerminalEntry entry) {
            if (names.isEmpty()) {
                return matches("", entry.getModId());
            }
            return entry.isNamed() && matches(entry.foldedName(), entry.getModId());
        }
    }

    public static boolean matches(String name, String modId, String query) {
        return query == null || new Query(query).matches(fold(name), modId);
    }

    public static boolean matches(ItemStack stack, String query) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        return matches(stack.getDisplayName(), modIdOf(stack.getItem()), query);
    }

    public static TerminalEntry entryOf(ItemKey key, long count) {
        return new TerminalEntry(key, count, null, modIdOf(key.getItem()));
    }

    public static List<TerminalEntry> entries(Map<ItemKey, Long> totals) {
        List<TerminalEntry> result = new ArrayList<TerminalEntry>();
        if (totals == null) {
            return result;
        }
        for (Map.Entry<ItemKey, Long> entry : totals.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            result.add(
                entryOf(
                    entry.getKey(),
                    entry.getValue()
                        .longValue()));
        }
        return result;
    }

    public static List<TerminalEntry> filter(List<TerminalEntry> entries, String query) {
        Query words = new Query(query);
        List<TerminalEntry> result = new ArrayList<TerminalEntry>();
        if (entries == null) {
            return result;
        }
        for (TerminalEntry entry : entries) {
            if (entry != null && words.matches(fold(entry.getName()), entry.getModId())) {
                result.add(entry);
            }
        }
        return result;
    }

    public static List<TerminalEntry> filter(List<TerminalEntry> entries, String query, TerminalCategory category) {
        TerminalCategory selected = category == null ? TerminalCategory.ALL : category;
        if (selected == TerminalCategory.ALL) {
            return filter(entries, query);
        }
        Query words = new Query(query);
        List<TerminalEntry> result = new ArrayList<TerminalEntry>();
        if (entries == null) {
            return result;
        }
        for (TerminalEntry entry : entries) {
            if (entry != null && selected.matches(entry.getKey())
                && words.matches(fold(entry.getName()), entry.getModId())) {
                result.add(entry);
            }
        }
        return result;
    }

    public static List<TerminalEntry> sort(List<TerminalEntry> entries, final SortMode mode) {
        return sort(entries, mode, null);
    }

    public static List<TerminalEntry> sort(List<TerminalEntry> entries, final SortMode mode,
        final TerminalRecency recency) {
        List<TerminalEntry> result = new ArrayList<TerminalEntry>(
            entries == null ? Collections.<TerminalEntry>emptyList() : entries);
        Collections.sort(result, order(mode, recency, true));
        return result;
    }

    /** The order of a mode for a list that is kept sorted: it only looks at what never changes in a line. */
    static Comparator<TerminalEntry> order(SortMode mode) {
        return order(mode, null, false);
    }

    private static Comparator<TerminalEntry> order(SortMode mode, final TerminalRecency recency,
        final boolean askNames) {
        final SortMode selected = mode == null ? SortMode.COUNT : mode;
        return new Comparator<TerminalEntry>() {

            @Override
            public int compare(TerminalEntry a, TerminalEntry b) {
                if (selected == SortMode.COUNT) {
                    int byCount = Long.compare(b.getCount(), a.getCount());
                    if (byCount != 0) {
                        return byCount;
                    }
                    int byName = compareNames(a, b, askNames);
                    if (byName != 0) {
                        return byName;
                    }
                } else if (selected == SortMode.MOD) {
                    int byMod = compareModIds(a, b);
                    if (byMod != 0) {
                        return byMod;
                    }
                    int byName = compareNames(a, b, askNames);
                    if (byName != 0) {
                        return byName;
                    }
                    int byCount = Long.compare(b.getCount(), a.getCount());
                    if (byCount != 0) {
                        return byCount;
                    }
                } else if (selected == SortMode.ID) {
                    int byItem = Integer.compare(
                        Item.getIdFromItem(
                            a.getKey()
                                .getItem()),
                        Item.getIdFromItem(
                            b.getKey()
                                .getItem()));
                    if (byItem != 0) {
                        return byItem;
                    }
                    int byName = compareNames(a, b, askNames);
                    if (byName != 0) {
                        return byName;
                    }
                    int byCount = Long.compare(b.getCount(), a.getCount());
                    if (byCount != 0) {
                        return byCount;
                    }
                } else if (selected == SortMode.RECENT) {
                    long recentA = recency == null ? a.recent() : recency.of(a.getKey());
                    long recentB = recency == null ? b.recent() : recency.of(b.getKey());
                    int byRecent = Long.compare(recentB, recentA);
                    if (byRecent != 0) {
                        return byRecent;
                    }
                    int byCount = Long.compare(b.getCount(), a.getCount());
                    if (byCount != 0) {
                        return byCount;
                    }
                    int byName = compareNames(a, b, askNames);
                    if (byName != 0) {
                        return byName;
                    }
                } else {
                    int byName = compareNames(a, b, askNames);
                    if (byName != 0) {
                        return byName;
                    }
                    int byCount = Long.compare(b.getCount(), a.getCount());
                    if (byCount != 0) {
                        return byCount;
                    }
                }
                int byItem = Integer.compare(
                    Item.getIdFromItem(
                        a.getKey()
                            .getItem()),
                    Item.getIdFromItem(
                        b.getKey()
                            .getItem()));
                if (byItem != 0) {
                    return byItem;
                }
                return Integer.compare(
                    a.getKey()
                        .getDamage(),
                    b.getKey()
                        .getDamage());
            }
        };
    }

    private static int compareModIds(TerminalEntry a, TerminalEntry b) {
        String modA = a.getModId() == null ? "" : a.getModId();
        String modB = b.getModId() == null ? "" : b.getModId();
        int ignoredCase = modA.compareToIgnoreCase(modB);
        if (ignoredCase != 0) {
            return ignoredCase;
        }
        return modA.compareTo(modB);
    }

    private static int compareNames(TerminalEntry a, TerminalEntry b, boolean ask) {
        String first = ask ? a.getName() : a.sortName();
        String second = ask ? b.getName() : b.sortName();
        if (first.isEmpty() != second.isEmpty()) {
            // Names that are still being asked for come last.
            return first.isEmpty() ? 1 : -1;
        }
        int ignoredCase = first.compareToIgnoreCase(second);
        return ignoredCase != 0 ? ignoredCase : first.compareTo(second);
    }

    public static List<TerminalEntry> view(Map<ItemKey, Long> totals, String query, SortMode mode) {
        return sort(filter(entries(totals), query), mode);
    }

    public static List<TerminalEntry> view(Map<ItemKey, Long> totals, String query, SortMode mode,
        TerminalCategory category, String modId, TerminalRecency recency) {
        return sort(TerminalFilters.applyMod(filter(entries(totals), query, category), modId), mode, recency);
    }
}
