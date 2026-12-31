/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Rows, paths and collapse/expand state of the calculator's recipe tree, adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX) client/screen/CalculatorScreen.java (rows, COLLAPSED,
 * prefillCollapsed, collapseAll) and CraftTreePanel row geometry.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.calculator;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.miguelsilvaporto.sccport.order.OrderTreeData;

/** Pure tree view model used by the calculator's recipe-tree mode. */
public final class CraftTree {

    public static final class Row {

        private final OrderTreeData.Node node;
        private final int depth;
        private final String path;
        private final boolean last;
        private final boolean[] rails;
        private final OrderTreeData.Node parent;
        private final boolean expandable;
        private final boolean expanded;

        Row(OrderTreeData.Node node, int depth, String path, boolean last, boolean[] rails, OrderTreeData.Node parent,
            boolean expanded) {
            this.node = node;
            this.depth = depth;
            this.path = path;
            this.last = last;
            this.rails = rails;
            this.parent = parent;
            this.expandable = node != null && !node.getChildren()
                .isEmpty();
            this.expanded = this.expandable && expanded;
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

        public boolean expandable() {
            return expandable;
        }

        public boolean expanded() {
            return expanded;
        }
    }

    private OrderTreeData.Node root;
    private final Set<String> collapsed = new HashSet<String>();
    private final List<Row> rows = new ArrayList<Row>();

    /** Sets the tree, auto-collapsing nodes at the given depth and keeping earlier collapsed paths. */
    public void setRoot(OrderTreeData.Node root, int autoCollapseDepth) {
        this.root = root;
        if (root != null) {
            markAutoCollapsed(root, 0, "0", Math.max(0, autoCollapseDepth));
        }
        rebuild();
    }

    private void markAutoCollapsed(OrderTreeData.Node node, int depth, String path, int autoDepth) {
        if (node == null) {
            return;
        }
        List<OrderTreeData.Node> children = node.getChildren();
        if (!children.isEmpty()) {
            if (depth >= autoDepth) {
                collapsed.add(path);
            }
            for (int i = 0; i < children.size(); i++) {
                markAutoCollapsed(children.get(i), depth + 1, path + "." + i, autoDepth);
            }
        }
    }

    public void clear() {
        root = null;
        collapsed.clear();
        rows.clear();
    }

    public OrderTreeData.Node root() {
        return root;
    }

    public boolean isEmpty() {
        return root == null;
    }

    public List<Row> rows() {
        return Collections.unmodifiableList(rows);
    }

    public int size() {
        return rows.size();
    }

    public void expandAll() {
        collapsed.clear();
        rebuild();
    }

    public void collapseAll() {
        if (root != null) {
            markCollapsed(root, 0, "0", true);
        }
        rebuild();
    }

    private void markCollapsed(OrderTreeData.Node node, int depth, String path, boolean keepRootOpen) {
        if (node == null) {
            return;
        }
        List<OrderTreeData.Node> children = node.getChildren();
        if (!children.isEmpty()) {
            if (!keepRootOpen || depth > 0) {
                collapsed.add(path);
            }
            for (int i = 0; i < children.size(); i++) {
                markCollapsed(children.get(i), depth + 1, path + "." + i, keepRootOpen);
            }
        }
    }

    public void toggle(String path) {
        if (path == null) {
            return;
        }
        if (!collapsed.remove(path)) {
            collapsed.add(path);
        }
        rebuild();
    }

    public boolean isCollapsed(String path) {
        return path != null && collapsed.contains(path);
    }

    private void rebuild() {
        rows.clear();
        if (root != null) {
            walk(root, 0, "0", true, new boolean[0], null);
        }
    }

    private void walk(OrderTreeData.Node node, int depth, String path, boolean last, boolean[] rails,
        OrderTreeData.Node parent) {
        boolean expandable = !node.getChildren()
            .isEmpty();
        boolean expanded = expandable && !collapsed.contains(path);
        rows.add(new Row(node, depth, path, last, rails, parent, expanded));
        if (!expanded) {
            return;
        }
        List<OrderTreeData.Node> children = node.getChildren();
        boolean[] childRails = Arrays.copyOf(rails, depth + 1);
        childRails[depth] = !last;
        for (int i = 0; i < children.size(); i++) {
            walk(children.get(i), depth + 1, path + "." + i, i == children.size() - 1, childRails, node);
        }
    }
}
