/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Search, filter and grid geometry of the item picker, adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX) client/screen/ItemPickerScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.calculator;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalSearch;

/** Pure filtering and grid geometry of the item picker window. */
public final class ItemPickerModel {

    public static final int CELL = 18;
    public static final int MAX_QUERY = 64;

    public interface Entry {

        ItemKey getKey();

        String getName();

        String getRegistryName();
    }

    /** Entry built from a registered item; broken or air items give null. */
    public static final class RegistryEntry implements Entry {

        private final ItemKey key;
        private final String name;
        private final String registry;
        private final String search;

        RegistryEntry(ItemKey key, String name, String registry) {
            this.key = key;
            this.name = name == null ? "" : name;
            this.registry = registry == null ? "" : registry;
            String mod = "";
            int colon = this.registry.indexOf(':');
            if (colon > 0) {
                mod = this.registry.substring(0, colon);
            }
            this.search = TerminalSearch.fold(this.name + " " + this.registry + " @" + mod);
        }

        @Override
        public ItemKey getKey() {
            return key;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public String getRegistryName() {
            return registry;
        }

        public String getSearchText() {
            return search;
        }
    }

    private ItemPickerModel() {}

    public static RegistryEntry registryEntry(Item item, String registryName) {
        if (item == null) {
            return null;
        }
        try {
            ItemStack stack = new ItemStack(item, 1, 0);
            ItemKey key = ItemKey.of(stack);
            if (key == null) {
                return null;
            }
            String registry = registryName == null ? "" : registryName;
            String name = stack.getDisplayName();
            if (name == null || name.isEmpty()) {
                name = registry;
            }
            return new RegistryEntry(key, name, registry);
        } catch (Throwable ignored) {
            // A broken foreign item must not break the picker.
            return null;
        }
    }

    /**
     * Filters by plain words (all must appear in name or registry name) and {@code @mod} tokens;
     * optionally only items the predicate marks craftable.
     */
    public static List<Entry> filter(List<? extends Entry> all, String query, boolean onlyCraftable,
        Predicate<ItemKey> craftable) {
        List<Entry> result = new ArrayList<Entry>();
        if (all == null) {
            return result;
        }
        String trimmed = query == null ? "" : fold(query.trim());
        String[] tokens = trimmed.isEmpty() ? new String[0] : trimmed.split("\\s+");
        for (Entry entry : all) {
            if (entry == null) {
                continue;
            }
            if (onlyCraftable && (craftable == null || !craftable.test(entry.getKey()))) {
                continue;
            }
            String name = fold(entry.getName());
            String registry = fold(entry.getRegistryName());
            String modId = registry;
            int colon = registry.indexOf(':');
            if (colon >= 0) {
                modId = registry.substring(0, colon);
            }
            boolean matches = true;
            for (String token : tokens) {
                if (token.isEmpty()) {
                    continue;
                }
                if (token.charAt(0) == '@') {
                    String mod = token.substring(1);
                    if (!modId.contains(mod)) {
                        matches = false;
                        break;
                    }
                } else if (!name.contains(token) && !registry.contains(token)) {
                    matches = false;
                    break;
                }
            }
            if (matches) {
                result.add(entry);
            }
        }
        return result;
    }

    /** Folds letters and accents like the terminal search. */
    public static String fold(String text) {
        return TerminalSearch.fold(text);
    }

    /** Columns that fit in a grid of the given pixel width, as in the original ItemPickerScreen. */
    public static int columns(int gridWidth) {
        return Math.max(1, (Math.max(0, gridWidth) - 4) / CELL);
    }

    public static int rows(int count, int columns) {
        if (count <= 0 || columns <= 0) {
            return 0;
        }
        return (count + columns - 1) / columns;
    }

    /** Clamps the pixel scroll offset (rows are 18 px high, plus 4 px bottom padding). */
    public static int clampScroll(int scroll, int count, int columns, int gridHeight) {
        int max = Math.max(0, rows(count, columns) * CELL + 4 - Math.max(0, gridHeight));
        return Math.max(0, Math.min(max, scroll));
    }

    /** Index of the item under the mouse in the scrolled grid, or -1. */
    public static int slotAt(int mouseX, int mouseY, int gridX, int gridY, int gridW, int gridH, int columns,
        int scroll, int count) {
        if (count <= 0 || columns <= 0
            || mouseX < gridX
            || mouseX >= gridX + gridW
            || mouseY < gridY
            || mouseY >= gridY + gridH) {
            return -1;
        }
        int col = (mouseX - gridX - 2) / CELL;
        int row = (mouseY - gridY - 2 + scroll) / CELL;
        if (col < 0 || col >= columns || row < 0) {
            return -1;
        }
        int index = row * columns + col;
        return index >= 0 && index < count ? index : -1;
    }

    public static int gridWidth(int panelW) {
        return Math.max(0, panelW - 12);
    }
}
