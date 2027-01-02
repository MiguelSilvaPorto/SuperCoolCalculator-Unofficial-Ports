/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Craft tree answer model adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX) CraftTree
 * and CraftTreePanel: node kinds, amounts, runs, recipe, machine, parts and fixed markers.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Immutable craft tree answer for one order request. */
public final class OrderTreeData {

    public enum Kind {
        TREE,
        NOT_READY,
        BUSY,
        FAILED
    }

    public enum NodeKind {
        TARGET,
        CRAFT,
        STORAGE,
        MISSING
    }

    public static final class Node {

        private final ItemKey item;
        private final FluidKey fluid;
        private final long amount;
        private final NodeKind kind;
        private final String recipeId;
        private final String machineType;
        private final long runs;
        private final int recipeCount;
        private final boolean tool;
        private final boolean fixedRecipe;
        private final boolean fixedIngredient;
        private final boolean fixedAny;
        private final String ingredientKey;
        private final int acceptedCount;
        private final boolean repeat;
        private final int part;
        private final int parts;
        private final List<Node> children;
        private final int omittedChildren;

        public Node(ItemKey item, long amount, NodeKind kind, String recipeId, String machineType, long runs,
            boolean tool, boolean fixedRecipe, boolean fixedIngredient, boolean fixedAny, String ingredientKey,
            int acceptedCount, boolean repeat, int part, int parts, List<Node> children, int omittedChildren) {
            this(
                item,
                amount,
                kind,
                recipeId,
                machineType,
                runs,
                recipeId == null ? 0 : 1,
                tool,
                fixedRecipe,
                fixedIngredient,
                fixedAny,
                ingredientKey,
                acceptedCount,
                repeat,
                part,
                parts,
                children,
                omittedChildren);
        }

        public Node(ItemKey item, long amount, NodeKind kind, String recipeId, String machineType, long runs,
            int recipeCount, boolean tool, boolean fixedRecipe, boolean fixedIngredient, boolean fixedAny,
            String ingredientKey, int acceptedCount, boolean repeat, int part, int parts, List<Node> children,
            int omittedChildren) {
            this(
                item,
                null,
                amount,
                kind,
                recipeId,
                machineType,
                runs,
                recipeCount,
                tool,
                fixedRecipe,
                fixedIngredient,
                fixedAny,
                ingredientKey,
                acceptedCount,
                repeat,
                part,
                parts,
                children,
                omittedChildren);
        }

        public Node(ItemKey item, FluidKey fluid, long amount, NodeKind kind, String recipeId, String machineType,
            long runs, int recipeCount, boolean tool, boolean fixedRecipe, boolean fixedIngredient, boolean fixedAny,
            String ingredientKey, int acceptedCount, boolean repeat, int part, int parts, List<Node> children,
            int omittedChildren) {
            this.item = item;
            this.fluid = fluid;
            this.amount = Math.max(0L, amount);
            this.kind = kind == null ? NodeKind.MISSING : kind;
            this.recipeId = recipeId;
            this.machineType = machineType;
            this.runs = Math.max(0L, runs);
            this.recipeCount = Math.max(0, recipeCount);
            this.tool = tool;
            this.fixedRecipe = fixedRecipe;
            this.fixedIngredient = fixedIngredient;
            this.fixedAny = fixedAny;
            this.ingredientKey = ingredientKey;
            this.acceptedCount = Math.max(0, acceptedCount);
            this.repeat = repeat;
            this.part = Math.max(0, part);
            this.parts = Math.max(0, parts);
            this.children = children == null ? Collections.<Node>emptyList()
                : Collections.unmodifiableList(new ArrayList<Node>(children));
            this.omittedChildren = Math.max(0, omittedChildren);
        }

        public ItemKey getItem() {
            return item;
        }

        public FluidKey getFluid() {
            return fluid;
        }

        public boolean isFluid() {
            return fluid != null;
        }

        public long getAmount() {
            return amount;
        }

        public NodeKind getKind() {
            return kind;
        }

        public String getRecipeId() {
            return recipeId;
        }

        /** Why it is missing, a text of {@link io.github.miguelsilvaporto.sccport.craft.MissingReason}, or null. */
        public String getWhyMissing() {
            return kind == NodeKind.MISSING && recipeId == null ? machineType : null;
        }

        public String getMachineType() {
            return machineType;
        }

        public long getRuns() {
            return runs;
        }

        public int getRecipeCount() {
            return recipeCount;
        }

        public boolean isTool() {
            return tool;
        }

        public boolean isFixedRecipe() {
            return fixedRecipe;
        }

        public boolean isFixedIngredient() {
            return fixedIngredient;
        }

        public boolean isFixedAny() {
            return fixedAny;
        }

        public String getIngredientKey() {
            return ingredientKey;
        }

        public int getAcceptedCount() {
            return acceptedCount;
        }

        public boolean isRepeat() {
            return repeat;
        }

        public int getPart() {
            return part;
        }

        public int getParts() {
            return parts;
        }

        public List<Node> getChildren() {
            return children;
        }

        public int getOmittedChildren() {
            return omittedChildren;
        }

        public boolean expandable() {
            return !children.isEmpty();
        }

        public boolean isFixed() {
            return fixedRecipe || fixedIngredient || fixedAny;
        }

        public Node withChildren(List<Node> nextChildren, int nextOmitted) {
            return new Node(
                item,
                fluid,
                amount,
                kind,
                recipeId,
                machineType,
                runs,
                recipeCount,
                tool,
                fixedRecipe,
                fixedIngredient,
                fixedAny,
                ingredientKey,
                acceptedCount,
                repeat,
                part,
                parts,
                nextChildren,
                nextOmitted);
        }

        public Node withRecipeCount(int count) {
            return new Node(
                item,
                fluid,
                amount,
                kind,
                recipeId,
                machineType,
                runs,
                count,
                tool,
                fixedRecipe,
                fixedIngredient,
                fixedAny,
                ingredientKey,
                acceptedCount,
                repeat,
                part,
                parts,
                children,
                omittedChildren);
        }
    }

    private final int nonce;
    private final ItemKey target;
    private final int amount;
    private final Kind kind;
    private final String reasonKey;
    private final String noteKey;
    private final Node root;
    private final int nodeCount;
    private final boolean truncated;

    private OrderTreeData(int nonce, ItemKey target, int amount, Kind kind, String reasonKey, String noteKey, Node root,
        int nodeCount, boolean truncated) {
        this.nonce = nonce;
        this.target = target;
        this.amount = Math.max(0, amount);
        this.kind = kind == null ? Kind.TREE : kind;
        this.reasonKey = reasonKey;
        this.noteKey = noteKey;
        this.root = root;
        int counted = nodeCount >= 0 ? nodeCount : count(root);
        this.nodeCount = counted;
        this.truncated = truncated;
    }

    public static OrderTreeData tree(int nonce, ItemKey target, int amount, Node root, String noteKey) {
        return new OrderTreeData(nonce, target, amount, Kind.TREE, null, noteKey, root, -1, false);
    }

    public static OrderTreeData notReady(int nonce, ItemKey target, int amount, String reasonKey) {
        return new OrderTreeData(nonce, target, amount, Kind.NOT_READY, reasonKey, null, null, 0, false);
    }

    public static OrderTreeData busy(int nonce, ItemKey target, int amount) {
        return new OrderTreeData(nonce, target, amount, Kind.BUSY, OrderKeys.REASON_BUSY, null, null, 0, false);
    }

    public static OrderTreeData failed(int nonce, ItemKey target, int amount, String reasonKey) {
        return new OrderTreeData(nonce, target, amount, Kind.FAILED, reasonKey, null, null, 0, false);
    }

    static OrderTreeData decoded(int nonce, ItemKey target, int amount, Kind kind, String reasonKey, String noteKey,
        Node root, int nodeCount, boolean truncated) {
        return new OrderTreeData(nonce, target, amount, kind, reasonKey, noteKey, root, nodeCount, truncated);
    }

    public int getNonce() {
        return nonce;
    }

    public ItemKey getTarget() {
        return target;
    }

    public int getAmount() {
        return amount;
    }

    public Kind getKind() {
        return kind;
    }

    public String getReasonKey() {
        return reasonKey;
    }

    public String getNoteKey() {
        return noteKey;
    }

    public Node getRoot() {
        return root;
    }

    public int getNodeCount() {
        return nodeCount;
    }

    public boolean isTruncated() {
        return truncated;
    }

    public boolean hasFixedChoiceOnPath() {
        return containsFixed(root);
    }

    private static boolean containsFixed(Node node) {
        if (node == null) {
            return false;
        }
        if (node.isFixed()) {
            return true;
        }
        for (Node child : node.getChildren()) {
            if (containsFixed(child)) {
                return true;
            }
        }
        return false;
    }

    /** Returns a copy with at most {@code limit} nodes in depth-first order. */
    public OrderTreeData withNodeLimit(int limit) {
        if (root == null || limit < 1 || nodeCount <= limit) {
            return this;
        }
        int[] left = new int[] { Math.max(1, limit) };
        Node bounded = limitNode(root, left);
        return new OrderTreeData(nonce, target, amount, kind, reasonKey, noteKey, bounded, count(bounded), true);
    }

    private static Node limitNode(Node node, int[] left) {
        left[0]--;
        if (node.getChildren()
            .isEmpty()) {
            return node;
        }
        if (left[0] <= 0) {
            return node.withChildren(
                Collections.<Node>emptyList(),
                node.getChildren()
                    .size() + node.getOmittedChildren());
        }
        List<Node> kept = new ArrayList<Node>();
        int omitted = node.getOmittedChildren();
        for (Node child : node.getChildren()) {
            if (left[0] <= 0) {
                omitted++;
                continue;
            }
            kept.add(limitNode(child, left));
        }
        return node.withChildren(kept, omitted);
    }

    private static int count(Node node) {
        if (node == null) {
            return 0;
        }
        int total = 1;
        for (Node child : node.getChildren()) {
            total += count(child);
        }
        return total;
    }
}
