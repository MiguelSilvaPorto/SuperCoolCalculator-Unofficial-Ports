/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client-side craft tree view model adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX)
 * CraftTreePanel: rows, collapse/expand, scroll, focus and the ingredient option menu.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.order.OrderIngredientData;
import io.github.miguelsilvaporto.sccport.order.OrderTreeData;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Pure state and hit-testing geometry of the craft tree panel; tests drive it without a screen. */
@SideOnly(Side.CLIENT)
public final class OrderTreeModel {

    public static final int WIDTH = 320;
    public static final int HEIGHT = 218;
    public static final int HEADER = 16;
    public static final int TOP = 22;
    public static final int FOOTER = 20;
    public static final int ROW_H = 18;
    public static final int INDENT = 10;
    public static final int VISIBLE_ROWS = 9;
    public static final int LIST_X_INSET = 4;
    public static final int LIST_WIDTH = 312;
    public static final int LIST_HEIGHT = 176;
    public static final int OPTION_W = 220;
    public static final int OPTION_ROW = 18;
    public static final int OPTION_VISIBLE = 8;
    public static final int SWAP = 12;

    public static final class Row {

        private final OrderTreeData.Node node;
        private final int depth;
        private final String path;
        private final boolean last;
        private final boolean[] rails;
        private final OrderTreeData.Node parent;

        Row(OrderTreeData.Node node, int depth, String path, boolean last, boolean[] rails, OrderTreeData.Node parent) {
            this.node = node;
            this.depth = depth;
            this.path = path;
            this.last = last;
            this.rails = rails;
            this.parent = parent;
        }

        public OrderTreeData.Node node() {
            return node;
        }

        public int depth() {
            return depth;
        }

        public String path() {
            return path;
        }

        public boolean last() {
            return last;
        }

        public boolean[] rails() {
            return rails;
        }

        public OrderTreeData.Node parent() {
            return parent;
        }
    }

    public static final class OptionEntry {

        public static final int AUTO = 0;
        public static final int ANY = 1;
        public static final int ITEM = 2;

        private final int kind;
        private final ItemKey item;
        private final long have;

        private OptionEntry(int kind, ItemKey item, long have) {
            this.kind = kind;
            this.item = item;
            this.have = have;
        }

        public int getKind() {
            return kind;
        }

        public ItemKey getItem() {
            return item;
        }

        public long getHave() {
            return have;
        }
    }

    private static final class OptionMenu {

        final String ingredientKey;
        final ItemKey requestItem;
        final ItemKey plannedItem;
        final ItemKey fixedItem;
        final boolean fixedAny;
        final int acceptedCount;
        final double anchorX;
        final double anchorY;
        List<OrderIngredientData.Option> options = Collections.emptyList();
        int scroll;
        boolean loading = true;

        OptionMenu(String ingredientKey, ItemKey requestItem, ItemKey plannedItem, ItemKey fixedItem, boolean fixedAny,
            int acceptedCount, double anchorX, double anchorY) {
            this.ingredientKey = ingredientKey;
            this.requestItem = requestItem;
            this.plannedItem = plannedItem;
            this.fixedItem = fixedItem;
            this.fixedAny = fixedAny;
            this.acceptedCount = acceptedCount;
            this.anchorX = anchorX;
            this.anchorY = anchorY;
        }
    }

    private boolean open;
    private boolean loading;
    private ItemKey target;
    private int amount;
    private OrderTreeData.Node root;
    private String noteKey;
    private String reasonKey;
    private int x;
    private int y;
    private int scroll;
    private final Set<String> collapsed = new HashSet<String>();
    private final List<Row> rows = new ArrayList<Row>();
    private OptionMenu options;
    private ItemKey focusItem;
    private long focusSince;

    public boolean isOpen() {
        return open;
    }

    public boolean isLoading() {
        return loading;
    }

    public int left() {
        return x;
    }

    public int top() {
        return y;
    }

    public void moveTo(int newX, int newY) {
        x = newX;
        y = newY;
    }

    public ItemKey getTarget() {
        return target;
    }

    public int getAmount() {
        return amount;
    }

    public OrderTreeData.Node getRoot() {
        return root;
    }

    public String getNoteKey() {
        return noteKey;
    }

    public String getReasonKey() {
        return reasonKey;
    }

    public int getScroll() {
        return scroll;
    }

    public List<Row> getRows() {
        return rows;
    }

    public int visibleRowCount() {
        return Math.max(0, Math.min(VISIBLE_ROWS, rows.size() - scroll));
    }

    public Row visibleRow(int slot) {
        if (slot < 0 || slot >= visibleRowCount()) {
            return null;
        }
        return rows.get(scroll + slot);
    }

    /** Opens in loading state until the server answers with the tree. */
    public void openLoading(ItemKey target, int amount, int left, int top, ItemKey focus) {
        this.open = true;
        this.loading = true;
        this.target = target;
        this.amount = Math.max(1, amount);
        this.root = null;
        this.noteKey = null;
        this.reasonKey = null;
        this.x = left;
        this.y = top;
        this.scroll = 0;
        this.collapsed.clear();
        this.rows.clear();
        this.options = null;
        this.focusItem = focus;
        this.focusSince = System.currentTimeMillis();
    }

    /** Applies a tree or error answer; returns false when this answer cannot be shown. */
    public boolean apply(OrderTreeData data, long now) {
        if (!open || data == null) {
            return false;
        }
        loading = false;
        if (data.getKind() == OrderTreeData.Kind.TREE && data.getRoot() != null) {
            boolean first = root == null;
            root = data.getRoot();
            target = data.getTarget() == null ? target : data.getTarget();
            amount = data.getAmount() > 0 ? data.getAmount() : amount;
            noteKey = data.getNoteKey();
            reasonKey = null;
            if (first) {
                collapsed.clear();
            }
            rebuild();
            ItemKey wanted = focusItem;
            if (wanted != null) {
                focus(wanted, now);
            } else {
                clampScroll();
            }
            return true;
        }
        root = null;
        rows.clear();
        noteKey = null;
        reasonKey = data.getReasonKey();
        return true;
    }

    public void close() {
        open = false;
        loading = false;
        root = null;
        rows.clear();
        collapsed.clear();
        options = null;
        target = null;
        focusItem = null;
        scroll = 0;
        noteKey = null;
        reasonKey = null;
    }

    public boolean contains(double mouseX, double mouseY) {
        return open && mouseX >= x && mouseX < x + WIDTH && mouseY >= y && mouseY < y + HEIGHT;
    }

    public boolean keyPressed(int keyCode) {
        if (!open) {
            return false;
        }
        if (keyCode == 1) {
            if (options != null) {
                options = null;
            } else {
                close();
            }
            return true;
        }
        return true;
    }

    public void mouseScrolled(double wheel) {
        if (!open || wheel == 0.0D) {
            return;
        }
        if (options != null) {
            int count = optionEntryCount();
            int max = Math.max(0, count - OPTION_VISIBLE);
            options.scroll = Math.max(0, Math.min(max, options.scroll - (int) Math.signum(wheel)));
            return;
        }
        int max = Math.max(0, rows.size() - VISIBLE_ROWS);
        scroll = Math.max(0, Math.min(max, scroll - (int) Math.signum(wheel) * 3));
    }

    private void rebuild() {
        rows.clear();
        if (root != null) {
            walk(root, 0, "0", true, new boolean[0], null);
        }
        if (options != null && findRow(options.ingredientKey) == null) {
            options = null;
        }
    }

    private void walk(OrderTreeData.Node node, int depth, String path, boolean last, boolean[] rails,
        OrderTreeData.Node parent) {
        rows.add(new Row(node, depth, path, last, rails, parent));
        if (node.getChildren()
            .isEmpty() || collapsed.contains(path)) {
            return;
        }
        boolean[] childRails = new boolean[depth + 1];
        System.arraycopy(rails, 0, childRails, 0, rails.length);
        childRails[depth] = !last;
        List<OrderTreeData.Node> children = node.getChildren();
        for (int i = 0; i < children.size(); i++) {
            walk(children.get(i), depth + 1, path + "." + i, i == children.size() - 1, childRails, node);
        }
    }

    private Row findRow(String ingredientKey) {
        for (Row row : rows) {
            if (ingredientKey != null && ingredientKey.equals(
                row.node()
                    .getIngredientKey())) {
                return row;
            }
        }
        return null;
    }

    /** Highlights and scrolls to the item; used when opening from a missing material line. */
    public boolean focus(ItemKey item, long now) {
        if (root == null || item == null) {
            return false;
        }
        for (int i = 0; i < rows.size(); i++) {
            if (item.equals(
                rows.get(i)
                    .node()
                    .getItem())) {
                focusItem = item;
                focusSince = now;
                scroll = Math.max(0, Math.min(Math.max(0, rows.size() - VISIBLE_ROWS), i - 2));
                return true;
            }
        }
        focusItem = null;
        return false;
    }

    /**
     * Where another item can be chosen instead of the one in focus: its own row, or the nearest row above it that
     * takes several kinds. For a missing birch log that is the row of the planks. Null when nothing else fits.
     */
    public Row choiceRow() {
        int at = -1;
        for (int i = 0; i < rows.size() && at < 0; i++) {
            if (focusItem != null && focusItem.equals(
                rows.get(i)
                    .node()
                    .getItem())) {
                at = i;
            }
        }
        int depth = Integer.MAX_VALUE;
        for (int i = at; i >= 0; i--) {
            Row row = rows.get(i);
            if (row.depth() < depth) {
                depth = row.depth();
                if (hasVariants(row)) {
                    return row;
                }
            }
        }
        return null;
    }

    public ItemKey getFocusItem() {
        return focusItem;
    }

    public long getFocusSince() {
        return focusSince;
    }

    public boolean hasSwap(Row row) {
        if (row == null) {
            return false;
        }
        OrderTreeData.Node node = row.node();
        return node.getKind() != OrderTreeData.NodeKind.STORAGE && node.getRecipeCount() > 1;
    }

    public boolean hasVariants(Row row) {
        return row != null && row.node()
            .getIngredientKey() != null
            && row.node()
                .getAcceptedCount() >= 2;
    }

    public int swapX() {
        return x + WIDTH - 14 - SWAP;
    }

    public int variantX(Row row) {
        return hasSwap(row) ? swapX() - SWAP - 3 : swapX();
    }

    public boolean onSwap(Row row, int rowY, double mouseX, double mouseY) {
        if (!hasSwap(row)) {
            return false;
        }
        int bx = swapX();
        int by = rowY + 3;
        return mouseX >= bx && mouseX < bx + SWAP && mouseY >= by && mouseY < by + SWAP;
    }

    public boolean onVariant(Row row, int rowY, double mouseX, double mouseY) {
        if (!hasVariants(row)) {
            return false;
        }
        int bx = variantX(row);
        int by = rowY + 3;
        return mouseX >= bx && mouseX < bx + SWAP && mouseY >= by && mouseY < by + SWAP;
    }

    public Row rowAt(double mouseX, double mouseY) {
        if (!open || root == null) {
            return null;
        }
        int listTop = y + TOP;
        if (mouseX < x + 6 || mouseX >= x + WIDTH - 10
            || mouseY < listTop
            || mouseY >= listTop + VISIBLE_ROWS * ROW_H) {
            return null;
        }
        int index = (int) ((mouseY - listTop) / ROW_H) + scroll;
        return index >= 0 && index < rows.size() ? rows.get(index) : null;
    }

    public int rowY(Row row) {
        int index = rows.indexOf(row);
        return y + TOP + (index - scroll) * ROW_H;
    }

    public boolean isCollapsed(String path) {
        return path != null && collapsed.contains(path);
    }

    public void toggleCollapse(Row row) {
        if (row == null || row.node()
            .getChildren()
            .isEmpty()) {
            return;
        }
        if (!collapsed.remove(row.path())) {
            collapsed.add(row.path());
        }
        rebuild();
        clampScroll();
    }

    private void clampScroll() {
        scroll = Math.max(0, Math.min(Math.max(0, rows.size() - VISIBLE_ROWS), scroll));
    }

    // ---------------------------------------------------------------------------------------
    // Ingredient option menu
    // ---------------------------------------------------------------------------------------

    public boolean optionMenuOpen() {
        return options != null;
    }

    public String optionIngredientKey() {
        return options == null ? null : options.ingredientKey;
    }

    public ItemKey optionRequestItem() {
        return options == null ? null : options.requestItem;
    }

    public boolean optionLoading() {
        return options != null && options.loading;
    }

    /** Opens the option menu for a row; the panel asks the server for its accepted items. */
    public boolean openOptions(Row row, double clickX, double clickY) {
        if (row == null || row.node()
            .getIngredientKey() == null) {
            return false;
        }
        OrderTreeData.Node node = row.node();
        OrderTreeData.Node parent = row.parent();
        ItemKey requestItem = parent != null ? parent.getItem() : node.getItem();
        String fixedItem = null;
        options = new OptionMenu(
            node.getIngredientKey(),
            requestItem,
            node.getItem(),
            node.isFixedIngredient() && !node.isFixedAny() ? node.getItem() : null,
            node.isFixedAny(),
            node.getAcceptedCount(),
            clickX,
            clickY);
        return true;
    }

    public void closeOptions() {
        options = null;
    }

    /** Applies accepted options from the server; returns true when they belong to the open menu. */
    public boolean applyOptions(OrderIngredientData data) {
        if (options == null || data == null
            || data.getIngredientKey() == null
            || !options.ingredientKey.equals(data.getIngredientKey())) {
            return false;
        }
        options.loading = false;
        options.options = data.getKind() == OrderIngredientData.Kind.OPTIONS ? data.getOptions()
            : Collections.<OrderIngredientData.Option>emptyList();
        int max = Math.max(0, optionEntryCount() - OPTION_VISIBLE);
        options.scroll = Math.max(0, Math.min(max, options.scroll));
        return true;
    }

    public int optionEntryCount() {
        if (options == null) {
            return 0;
        }
        return 1 + (options.acceptedCount >= 2 ? 1 : 0) + options.options.size();
    }

    public int optionShown() {
        return Math.min(OPTION_VISIBLE, optionEntryCount());
    }

    public int optionHeight() {
        return optionShown() * OPTION_ROW + 4;
    }

    public int optionLeft() {
        if (options == null) {
            return x;
        }
        return (int) Math.max(x + 4, Math.min(options.anchorX, x + WIDTH - OPTION_W - 4));
    }

    public int optionTop() {
        if (options == null) {
            return y;
        }
        return (int) Math.max(y + 2, Math.min(options.anchorY, y + HEIGHT - optionHeight() - 4));
    }

    public int optionScroll() {
        return options == null ? 0 : options.scroll;
    }

    public OptionEntry optionEntry(int visibleSlot) {
        if (options == null) {
            return null;
        }
        int index = options.scroll + visibleSlot;
        if (index < 0 || index >= optionEntryCount()) {
            return null;
        }
        if (index == 0) {
            return new OptionEntry(OptionEntry.AUTO, null, 0L);
        }
        if (options.acceptedCount >= 2) {
            index--;
            if (index == 0) {
                return new OptionEntry(OptionEntry.ANY, null, 0L);
            }
            index--;
        }
        if (index < 0 || index >= options.options.size()) {
            return null;
        }
        OrderIngredientData.Option option = options.options.get(index);
        return new OptionEntry(OptionEntry.ITEM, option.getItem(), option.getHave());
    }

    public ItemKey optionPlannedItem() {
        return options == null ? null : options.plannedItem;
    }

    public ItemKey optionFixedItem() {
        return options == null || options.fixedAny ? null : options.fixedItem;
    }

    public boolean optionFixedAny() {
        return options != null && options.fixedAny;
    }

    public int optionAcceptedCount() {
        return options == null ? 0 : options.acceptedCount;
    }

    /**
     * Handles a click on the option menu. Returns null when the click was consumed without
     * choosing, otherwise the chosen entry (AUTO clears, ANY allows all, ITEM fixes one).
     */
    public OptionEntry clickOptions(double mouseX, double mouseY) {
        if (options == null) {
            return null;
        }
        int left = optionLeft();
        int top = optionTop();
        int height = optionHeight();
        boolean inside = mouseX >= left && mouseX < left + OPTION_W && mouseY >= top && mouseY < top + height;
        if (!inside) {
            options = null;
            return null;
        }
        int row = (int) Math.floor((mouseY - top - 2.0D) / OPTION_ROW);
        if (row < 0 || row >= optionShown()) {
            return null;
        }
        OptionEntry entry = optionEntry(row);
        options = null;
        return entry;
    }
}
