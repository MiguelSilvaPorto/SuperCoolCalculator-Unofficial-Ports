package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Client-side search and sorting of terminal entries. */
public final class TerminalSearch {

    public enum SortMode {
        COUNT,
        NAME
    }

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

    public static boolean matches(String name, String modId, String query) {
        if (query == null) {
            return true;
        }
        String trimmed = query.trim();
        if (trimmed.isEmpty()) {
            return true;
        }
        String lowerName = (name == null ? "" : name).toLowerCase(Locale.ROOT);
        String lowerModId = (modId == null ? "" : modId).toLowerCase(Locale.ROOT);
        String[] words = trimmed.split("\\s+");
        for (String word : words) {
            String lowerWord = word.toLowerCase(Locale.ROOT);
            if (lowerWord.startsWith("@")) {
                if (!lowerModId.contains(lowerWord.substring(1))) {
                    return false;
                }
            } else if (!lowerName.contains(lowerWord)) {
                return false;
            }
        }
        return true;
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
        List<TerminalEntry> result = new ArrayList<TerminalEntry>();
        if (entries == null) {
            return result;
        }
        for (TerminalEntry entry : entries) {
            if (entry != null && matches(entry.getName(), entry.getModId(), query)) {
                result.add(entry);
            }
        }
        return result;
    }

    public static List<TerminalEntry> sort(List<TerminalEntry> entries, final SortMode mode) {
        List<TerminalEntry> result = new ArrayList<TerminalEntry>(
            entries == null ? Collections.<TerminalEntry>emptyList() : entries);
        final SortMode selected = mode == null ? SortMode.COUNT : mode;
        Collections.sort(result, new Comparator<TerminalEntry>() {

            @Override
            public int compare(TerminalEntry a, TerminalEntry b) {
                if (selected == SortMode.COUNT) {
                    int byCount = Long.compare(b.getCount(), a.getCount());
                    if (byCount != 0) {
                        return byCount;
                    }
                    int byName = compareNames(a, b);
                    if (byName != 0) {
                        return byName;
                    }
                } else {
                    int byName = compareNames(a, b);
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
        });
        return result;
    }

    private static int compareNames(TerminalEntry a, TerminalEntry b) {
        int ignoredCase = a.getName()
            .compareToIgnoreCase(b.getName());
        if (ignoredCase != 0) {
            return ignoredCase;
        }
        return a.getName()
            .compareTo(b.getName());
    }

    public static List<TerminalEntry> view(Map<ItemKey, Long> totals, String query, SortMode mode) {
        return sort(filter(entries(totals), query), mode);
    }
}
