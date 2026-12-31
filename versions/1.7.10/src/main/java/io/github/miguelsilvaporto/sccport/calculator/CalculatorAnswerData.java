/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Answer model of the cost calculator adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX)
 * calc/CalcResult.java, CalcNode.java and client/screen/CalculatorScreen.java: base resources,
 * build steps, leftovers, recipe cycles and the server-built craft tree.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.calculator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.order.OrderTreeData;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Immutable answer of one cost calculator request. */
public final class CalculatorAnswerData {

    public enum Kind {
        RESULT,
        NOT_READY,
        BUSY,
        FAILED
    }

    /** One base resource or leftover item with its amount. */
    public static final class Entry {

        private final ItemKey item;
        private final long amount;

        public Entry(ItemKey item, long amount) {
            this.item = item;
            this.amount = Math.max(0L, amount);
        }

        public ItemKey getItem() {
            return item;
        }

        public long getAmount() {
            return amount;
        }
    }

    /** One base fluid with its amount in mB. */
    public static final class FluidEntry {

        private final FluidKey fluid;
        private final long amount;

        public FluidEntry(FluidKey fluid, long amount) {
            this.fluid = fluid;
            this.amount = Math.max(0L, amount);
        }

        public FluidKey getFluid() {
            return fluid;
        }

        public long getAmount() {
            return amount;
        }
    }

    /** One build step: how often the recipe runs and how much it makes. */
    public static final class Step {

        private final ItemKey item;
        private final long produced;
        private final long needed;
        private final long crafts;
        private final String recipeId;
        private final String machineType;
        private final int depth;

        public Step(ItemKey item, long produced, long needed, long crafts, String recipeId, String machineType,
            int depth) {
            this.item = item;
            this.produced = Math.max(0L, produced);
            this.needed = Math.max(0L, needed);
            this.crafts = Math.max(0L, crafts);
            this.recipeId = recipeId;
            this.machineType = machineType;
            this.depth = Math.max(0, depth);
        }

        public ItemKey getItem() {
            return item;
        }

        public long getProduced() {
            return produced;
        }

        public long getNeeded() {
            return needed;
        }

        public long getCrafts() {
            return crafts;
        }

        public String getRecipeId() {
            return recipeId;
        }

        public String getMachineType() {
            return machineType;
        }

        public int getDepth() {
            return depth;
        }
    }

    private final int nonce;
    private final ItemKey target;
    private final long amount;
    private final Kind kind;
    private final String reasonKey;
    private final List<Entry> baseResources;
    private final List<FluidEntry> baseFluids;
    private final List<Entry> leftovers;
    private final List<Step> steps;
    private final OrderTreeData.Node root;
    private final boolean truncated;
    private final int omittedBase;
    private final int omittedFluids;
    private final int omittedLeftovers;
    private final int omittedSteps;
    private final int omittedTree;
    private final int nodeCount;

    private CalculatorAnswerData(int nonce, ItemKey target, long amount, Kind kind, String reasonKey,
        List<Entry> baseResources, List<FluidEntry> baseFluids, List<Entry> leftovers, List<Step> steps,
        OrderTreeData.Node root, boolean truncated, int omittedBase, int omittedFluids, int omittedLeftovers,
        int omittedSteps, int omittedTree) {
        this.nonce = nonce;
        this.target = target;
        this.amount = Math.max(0L, amount);
        this.kind = kind == null ? Kind.FAILED : kind;
        this.reasonKey = reasonKey;
        this.baseResources = immutableEntries(baseResources);
        this.baseFluids = immutableFluids(baseFluids);
        this.leftovers = immutableEntries(leftovers);
        this.steps = steps == null ? Collections.<Step>emptyList()
            : Collections.unmodifiableList(new ArrayList<Step>(steps));
        this.root = root;
        this.truncated = truncated;
        this.omittedBase = Math.max(0, omittedBase);
        this.omittedFluids = Math.max(0, omittedFluids);
        this.omittedLeftovers = Math.max(0, omittedLeftovers);
        this.omittedSteps = Math.max(0, omittedSteps);
        this.omittedTree = Math.max(0, omittedTree);
        this.nodeCount = countNodes(root);
    }

    private static List<Entry> immutableEntries(List<Entry> list) {
        if (list == null || list.isEmpty()) {
            return Collections.emptyList();
        }
        return Collections.unmodifiableList(new ArrayList<Entry>(list));
    }

    private static List<FluidEntry> immutableFluids(List<FluidEntry> list) {
        if (list == null || list.isEmpty()) {
            return Collections.emptyList();
        }
        return Collections.unmodifiableList(new ArrayList<FluidEntry>(list));
    }

    public static CalculatorAnswerData result(int nonce, ItemKey target, long amount, List<Entry> baseResources,
        List<FluidEntry> baseFluids, List<Entry> leftovers, List<Step> steps, OrderTreeData.Node root,
        boolean truncated) {
        return new CalculatorAnswerData(
            nonce,
            target,
            amount,
            Kind.RESULT,
            null,
            baseResources,
            baseFluids,
            leftovers,
            steps,
            root,
            truncated,
            0,
            0,
            0,
            0,
            0);
    }

    public static CalculatorAnswerData notReady(int nonce, ItemKey target, long amount, String reasonKey) {
        return new CalculatorAnswerData(
            nonce,
            target,
            amount,
            Kind.NOT_READY,
            reasonKey,
            null,
            null,
            null,
            null,
            null,
            false,
            0,
            0,
            0,
            0,
            0);
    }

    public static CalculatorAnswerData busy(int nonce, ItemKey target, long amount) {
        return new CalculatorAnswerData(
            nonce,
            target,
            amount,
            Kind.BUSY,
            "scc_order.reason.busy",
            null,
            null,
            null,
            null,
            null,
            false,
            0,
            0,
            0,
            0,
            0);
    }

    public static CalculatorAnswerData failed(int nonce, ItemKey target, long amount, String reasonKey) {
        return new CalculatorAnswerData(
            nonce,
            target,
            amount,
            Kind.FAILED,
            reasonKey == null ? "scc.msg.error" : reasonKey,
            null,
            null,
            null,
            null,
            null,
            false,
            0,
            0,
            0,
            0,
            0);
    }

    static CalculatorAnswerData decoded(int nonce, ItemKey target, long amount, Kind kind, String reasonKey,
        List<Entry> baseResources, List<FluidEntry> baseFluids, List<Entry> leftovers, List<Step> steps,
        OrderTreeData.Node root, boolean truncated, int omittedBase, int omittedFluids, int omittedLeftovers,
        int omittedSteps, int omittedTree) {
        return new CalculatorAnswerData(
            nonce,
            target,
            amount,
            kind,
            reasonKey,
            baseResources,
            baseFluids,
            leftovers,
            steps,
            root,
            truncated,
            omittedBase,
            omittedFluids,
            omittedLeftovers,
            omittedSteps,
            omittedTree);
    }

    public int getNonce() {
        return nonce;
    }

    public ItemKey getTarget() {
        return target;
    }

    public long getAmount() {
        return amount;
    }

    public Kind getKind() {
        return kind;
    }

    public String getReasonKey() {
        return reasonKey;
    }

    public List<Entry> getBaseResources() {
        return baseResources;
    }

    public List<FluidEntry> getBaseFluids() {
        return baseFluids;
    }

    public List<Entry> getLeftovers() {
        return leftovers;
    }

    public List<Step> getSteps() {
        return steps;
    }

    public OrderTreeData.Node getRoot() {
        return root;
    }

    public boolean isTruncated() {
        return truncated;
    }

    public int getOmittedBase() {
        return omittedBase;
    }

    public int getOmittedFluids() {
        return omittedFluids;
    }

    public int getOmittedLeftovers() {
        return omittedLeftovers;
    }

    public int getOmittedSteps() {
        return omittedSteps;
    }

    public int getOmittedTree() {
        return omittedTree;
    }

    public int getNodeCount() {
        return nodeCount;
    }

    public static int countNodes(OrderTreeData.Node node) {
        if (node == null) {
            return 0;
        }
        int total = 1;
        for (OrderTreeData.Node child : node.getChildren()) {
            total += countNodes(child);
        }
        return total;
    }

    /** Copy cut to the given list limits and tree node budget; omitted counts are kept. */
    public CalculatorAnswerData withLimits(int maxBase, int maxFluids, int maxLeftovers, int maxSteps,
        int maxTreeNodes) {
        int baseKeep = Math.max(0, Math.min(baseResources.size(), maxBase));
        int fluidKeep = Math.max(0, Math.min(baseFluids.size(), maxFluids));
        int leftoverKeep = Math.max(0, Math.min(leftovers.size(), maxLeftovers));
        int stepKeep = Math.max(0, Math.min(steps.size(), maxSteps));
        int treeKeep = Math.max(0, Math.min(nodeCount, maxTreeNodes));
        OrderTreeData.Node limitedRoot = root;
        if (root != null && nodeCount > treeKeep) {
            limitedRoot = treeKeep <= 0 ? null : limitNode(root, new int[] { treeKeep }, 0);
        }
        int treeOmitted = omittedTree + (nodeCount - countNodes(limitedRoot));
        boolean cut = baseKeep < baseResources.size() || fluidKeep < baseFluids.size()
            || leftoverKeep < leftovers.size()
            || stepKeep < steps.size()
            || limitedRoot != root;
        return new CalculatorAnswerData(
            nonce,
            target,
            amount,
            kind,
            reasonKey,
            subList(baseResources, baseKeep),
            subList(baseFluids, fluidKeep),
            subList(leftovers, leftoverKeep),
            subList(steps, stepKeep),
            limitedRoot,
            truncated || cut,
            omittedBase + (baseResources.size() - baseKeep),
            omittedFluids + (baseFluids.size() - fluidKeep),
            omittedLeftovers + (leftovers.size() - leftoverKeep),
            omittedSteps + (steps.size() - stepKeep),
            treeOmitted);
    }

    private static <T> List<T> subList(List<T> list, int keep) {
        if (keep <= 0) {
            return Collections.emptyList();
        }
        if (keep >= list.size()) {
            return list;
        }
        return new ArrayList<T>(list.subList(0, keep));
    }

    private static OrderTreeData.Node limitNode(OrderTreeData.Node node, int[] left, int depth) {
        left[0]--;
        if (node.getChildren()
            .isEmpty()) {
            return node;
        }
        if (left[0] <= 0 || depth >= CalculatorLimits.MAX_TREE_DEPTH) {
            return node.withChildren(
                Collections.<OrderTreeData.Node>emptyList(),
                node.getChildren()
                    .size() + node.getOmittedChildren());
        }
        List<OrderTreeData.Node> kept = new ArrayList<OrderTreeData.Node>();
        int omitted = node.getOmittedChildren();
        for (OrderTreeData.Node child : node.getChildren()) {
            if (left[0] <= 0) {
                omitted++;
                continue;
            }
            kept.add(limitNode(child, left, depth + 1));
        }
        return node.withChildren(kept, omitted);
    }
}
