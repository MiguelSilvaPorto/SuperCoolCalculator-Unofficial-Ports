/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Searchable item chooser used by the Rules and Recipes tabs (the original uses ItemPickerScreen).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.controller.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.controller.ControllerTabsLayout;
import io.github.miguelsilvaporto.sccport.order.client.CraftableClient;

/** Pure state, search and hit testing of the item chooser overlay. */
@SideOnly(Side.CLIENT)
public final class ControllerItemPickerModel {

    public static final int WIDTH = 212;
    public static final int HEIGHT = 202;
    private static final int HEADER = 16;
    private static final int SEARCH_H = 14;
    private static final int GRID_TOP = 36;
    private static final int FOOT = 14;
    private static final int COLS = 10;

    private boolean open;
    private String search = "";
    private boolean craftableOnly;
    private int scroll;
    private int left;
    private int top;
    private List<ItemStack> results = Collections.emptyList();
    private boolean dirty = true;
    private String tip;

    public boolean isOpen() {
        return open;
    }

    public String getSearch() {
        return search;
    }

    public boolean isCraftableOnly() {
        return craftableOnly;
    }

    public int getScroll() {
        return scroll;
    }

    public int left() {
        return left;
    }

    public int top() {
        return top;
    }

    public String getTip() {
        return tip;
    }

    public void setTip(String tip) {
        this.tip = tip;
    }

    public void open(int screenWidth, int screenHeight) {
        open = true;
        search = "";
        craftableOnly = false;
        scroll = 0;
        dirty = true;
        left = Math.max(0, (screenWidth - WIDTH) / 2);
        top = Math.max(0, (screenHeight - HEIGHT) / 2);
        tip = null;
    }

    public void close() {
        open = false;
        tip = null;
    }

    public void recenter(int screenWidth, int screenHeight) {
        left = Math.max(0, (screenWidth - WIDTH) / 2);
        top = Math.max(0, (screenHeight - HEIGHT) / 2);
    }

    public int[] closeButton() {
        return new int[] { left + WIDTH - 15, top + 3, 12, 12 };
    }

    public int[] craftableButton() {
        return new int[] {
            left + ControllerTabsLayout.pickerCraftableX(), top + 19,
            ControllerTabsLayout.PICKER_CRAFTABLE_W, SEARCH_H
        };
    }

    public int[] searchField() {
        return new int[] {
            left + ControllerTabsLayout.PICKER_SEARCH_X, top + 19,
            ControllerTabsLayout.pickerSearchWidth(), SEARCH_H
        };
    }

    public int gridX() {
        return left + 7;
    }

    public int gridY() {
        return top + GRID_TOP;
    }

    public int gridW() {
        return WIDTH - 20;
    }

    public int gridH() {
        return HEIGHT - GRID_TOP - FOOT - 2;
    }

    public int visibleRows() {
        return Math.max(1, gridH() / 18);
    }

    public List<ItemStack> results() {
        if (dirty) {
            rebuild();
        }
        return results;
    }

    public int totalCount() {
        return results().size();
    }

    private void rebuild() {
        dirty = false;
        List<ItemStack> list = new ArrayList<ItemStack>();
        String query = search.trim()
            .toLowerCase(Locale.ROOT);
        try {
            if (Item.itemRegistry != null) {
                for (Object each : Item.itemRegistry) {
                    if (!(each instanceof Item)) {
                        continue;
                    }
                    Item item = (Item) each;
                    ItemStack stack = new ItemStack(item, 1, 0);
                    String name;
                    try {
                        name = stack.getDisplayName();
                    } catch (Throwable ignored) {
                        continue;
                    }
                    if (name == null || name.isEmpty()) {
                        continue;
                    }
                    if (!matches(query, name, item)) {
                        continue;
                    }
                    if (craftableOnly) {
                        boolean craftable = false;
                        try {
                            craftable = CraftableClient.isCraftable(stack);
                        } catch (Throwable ignored) {
                            craftable = false;
                        }
                        if (!craftable) {
                            continue;
                        }
                    }
                    list.add(stack);
                }
            }
        } catch (Throwable ignored) {
            // registry unavailable
        }
        list.sort(new Comparator<ItemStack>() {

            @Override
            public int compare(ItemStack first, ItemStack second) {
                String a = first.getDisplayName();
                String b = second.getDisplayName();
                int byName = String.CASE_INSENSITIVE_ORDER.compare(a, b);
                return byName != 0 ? byName : a.compareTo(b);
            }
        });
        if (list.size() > 4000) {
            list = new ArrayList<ItemStack>(list.subList(0, 4000));
        }
        results = list;
        clampScroll();
    }

    private static boolean matches(String query, String name, Item item) {
        if (query.isEmpty()) {
            return true;
        }
        if (name.toLowerCase(Locale.ROOT)
            .contains(query)) {
            return true;
        }
        try {
            String id = Item.itemRegistry.getNameForObject(item);
            if (id != null && id.toLowerCase(Locale.ROOT)
                .contains(query)) {
                return true;
            }
        } catch (Throwable ignored) {
            // ignore ids
        }
        return false;
    }

    public void typeChar(char typed) {
        if (!open) {
            return;
        }
        if (typed >= 32 && typed != 127 && search.length() < 80) {
            search += typed;
            dirty = true;
            scroll = 0;
        }
    }

    public void backspace() {
        if (!open || search.isEmpty()) {
            return;
        }
        search = search.substring(0, search.length() - 1);
        dirty = true;
        scroll = 0;
    }

    public void clearSearch() {
        if (!search.isEmpty()) {
            search = "";
            dirty = true;
            scroll = 0;
        }
    }

    public void toggleCraftable() {
        craftableOnly = !craftableOnly;
        dirty = true;
        scroll = 0;
    }

    public void scrollRows(int delta) {
        int totalRows = (results().size() + COLS - 1) / COLS;
        int max = Math.max(0, totalRows - visibleRows());
        scroll = Math.max(0, Math.min(max, scroll + delta));
    }

    private void clampScroll() {
        int totalRows = (results.size() + COLS - 1) / COLS;
        int max = Math.max(0, totalRows - visibleRows());
        scroll = Math.max(0, Math.min(max, scroll));
    }

    public boolean overPanel(double mouseX, double mouseY) {
        return open && mouseX >= left && mouseX < left + WIDTH && mouseY >= top && mouseY < top + HEIGHT;
    }

    public boolean overSearch(double mouseX, double mouseY) {
        int[] rect = searchField();
        return in(mouseX, mouseY, rect);
    }

    public boolean overCraftable(double mouseX, double mouseY) {
        return in(mouseX, mouseY, craftableButton());
    }

    public boolean overClose(double mouseX, double mouseY) {
        return in(mouseX, mouseY, closeButton());
    }

    /** Returns the clicked stack, null when clicking outside/background, or sets closed on close. */
    public ItemStack click(double mouseX, double mouseY, boolean rightButton) {
        if (!open) {
            return null;
        }
        if (overClose(mouseX, mouseY) || !overPanel(mouseX, mouseY)) {
            close();
            return null;
        }
        if (rightButton) {
            if (overSearch(mouseX, mouseY)) {
                clearSearch();
            }
            return null;
        }
        if (overSearch(mouseX, mouseY)) {
            return null;
        }
        if (overCraftable(mouseX, mouseY)) {
            toggleCraftable();
            return null;
        }
        if (mouseX >= gridX() && mouseX < gridX() + gridW() && mouseY >= gridY() && mouseY < gridY() + gridH()) {
            int col = (int) ((mouseX - gridX()) / 18.0D);
            int row = (int) ((mouseY - gridY()) / 18.0D);
            if (col >= 0 && col < COLS && row >= 0) {
                int index = (scroll + row) * COLS + col;
                List<ItemStack> current = results();
                if (index >= 0 && index < current.size()) {
                    ItemStack picked = current.get(index)
                        .copy();
                    close();
                    return picked;
                }
            }
        }
        return null;
    }

    public ItemStack hovered(double mouseX, double mouseY) {
        if (!open || mouseX < gridX()
            || mouseX >= gridX() + gridW()
            || mouseY < gridY()
            || mouseY >= gridY() + gridH()) {
            return null;
        }
        int col = (int) ((mouseX - gridX()) / 18.0D);
        int row = (int) ((mouseY - gridY()) / 18.0D);
        int index = (scroll + row) * COLS + col;
        List<ItemStack> current = results();
        return index >= 0 && index < current.size() ? current.get(index) : null;
    }

    public static boolean in(double x, double y, int[] rect) {
        return x >= rect[0] && x < rect[0] + rect[2] && y >= rect[1] && y < rect[1] + rect[3];
    }

    public static int columns() {
        return COLS;
    }

    public static int gridTopOffset() {
        return GRID_TOP;
    }

    public static int headerHeight() {
        return HEADER;
    }
}
