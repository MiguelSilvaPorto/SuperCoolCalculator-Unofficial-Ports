/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Plan preview lists adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * files client/screen/OrderPreview.java and network/CraftPlanPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.PlanProblem;
import io.github.miguelsilvaporto.sccport.craft.ToolDetail;
import io.github.miguelsilvaporto.sccport.craft.ToolSummary;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Answer data of one plan request. Besides the possible flag and reason, it carries the preview
 * materials (stored/crafted/missing), what the plan takes from storage with the live stock amount,
 * the missing items and fluids, the ordered crafting steps with their run counts, the returned
 * tools and the fluids used. Every list is bounded independently; when a list is cut the omitted
 * count stays in the answer.
 */
public final class OrderPlanData {

    public enum Kind {
        PLAN,
        NOT_READY,
        BUSY,
        MAX_ANSWER
    }

    public static final int LIST_MATERIALS = 0;
    public static final int LIST_TAKEN = 1;
    public static final int LIST_MISSING_ITEMS = 2;
    public static final int LIST_MISSING_FLUIDS = 3;
    public static final int LIST_STEPS = 4;
    public static final int LIST_TOOLS = 5;
    public static final int LIST_FLUIDS_USED = 6;
    public static final int LIST_COUNT = 7;

    public static final class Material {

        private final ItemKey item;
        private final long stored;
        private final long crafted;
        private final long missing;

        public Material(ItemKey item, long stored, long crafted, long missing) {
            this.item = item;
            this.stored = stored;
            this.crafted = crafted;
            this.missing = missing;
        }

        public ItemKey getItem() {
            return item;
        }

        public long getStored() {
            return stored;
        }

        public long getCrafted() {
            return crafted;
        }

        public long getMissing() {
            return missing;
        }

        public long getTotal() {
            return stored + crafted + missing;
        }
    }

    public static final class Taken {

        private final ItemKey item;
        private final long amount;
        private final long inStock;

        public Taken(ItemKey item, long amount, long inStock) {
            this.item = item;
            this.amount = amount;
            this.inStock = inStock;
        }

        public ItemKey getItem() {
            return item;
        }

        public long getAmount() {
            return amount;
        }

        public long getInStock() {
            return inStock;
        }
    }

    public static final class ItemAmount {

        private final ItemKey item;
        private final long amount;
        private final String why;

        public ItemAmount(ItemKey item, long amount) {
            this(item, amount, "");
        }

        /** {@code why} is a text of {@link io.github.miguelsilvaporto.sccport.craft.MissingReason} or empty. */
        public ItemAmount(ItemKey item, long amount, String why) {
            this.item = item;
            this.amount = amount;
            this.why = why == null ? "" : why;
        }

        public String getWhy() {
            return why;
        }

        public ItemKey getItem() {
            return item;
        }

        public long getAmount() {
            return amount;
        }
    }

    public static final class FluidAmount {

        private final FluidKey fluid;
        private final long amount;

        public FluidAmount(FluidKey fluid, long amount) {
            this.fluid = fluid;
            this.amount = amount;
        }

        public FluidKey getFluid() {
            return fluid;
        }

        public long getAmount() {
            return amount;
        }
    }

    public static final class Step {

        private final ItemKey output;
        private final int outputCount;
        private final FluidKey outputFluid;
        private final long fluidAmount;
        private final long times;

        public Step(ItemKey output, int outputCount, long times) {
            this.output = output;
            this.outputCount = outputCount;
            this.outputFluid = null;
            this.fluidAmount = 0L;
            this.times = times;
        }

        public Step(FluidKey outputFluid, long fluidAmount, long times) {
            this.output = null;
            this.outputCount = 0;
            this.outputFluid = outputFluid;
            this.fluidAmount = fluidAmount;
            this.times = times;
        }

        public ItemKey getOutput() {
            return output;
        }

        public int getOutputCount() {
            return outputCount;
        }

        public FluidKey getOutputFluid() {
            return outputFluid;
        }

        public long getFluidAmount() {
            return fluidAmount;
        }

        public boolean isFluid() {
            return outputFluid != null;
        }

        public long getTimes() {
            return times;
        }
    }

    public static final class Tool {

        private final ItemKey template;
        private final String material;
        private final long usesNeeded;
        private final long toolsTaken;
        private final long toolsCrafted;
        private final long toolsBroken;
        private final long toolsReturned;
        private final List<ItemAmount> cost;

        public Tool(ItemKey template, long usesNeeded, long toolsTaken, long toolsCrafted, long toolsBroken,
            long toolsReturned) {
            this(
                template,
                null,
                usesNeeded,
                toolsTaken,
                toolsCrafted,
                toolsBroken,
                toolsReturned,
                Collections.<ItemAmount>emptyList());
        }

        public Tool(ItemKey template, String material, long usesNeeded, long toolsTaken, long toolsCrafted,
            long toolsBroken, long toolsReturned, List<ItemAmount> cost) {
            this.template = template;
            this.material = material;
            this.usesNeeded = usesNeeded;
            this.toolsTaken = toolsTaken;
            this.toolsCrafted = toolsCrafted;
            this.toolsBroken = toolsBroken;
            this.toolsReturned = toolsReturned;
            this.cost = immutable(cost);
        }

        public ItemKey getTemplate() {
            return template;
        }

        /** Material named by the tool, or null when it names none. */
        public String getMaterial() {
            return material;
        }

        public long getUsesNeeded() {
            return usesNeeded;
        }

        public long getToolsTaken() {
            return toolsTaken;
        }

        public long getToolsCrafted() {
            return toolsCrafted;
        }

        public long getToolsBroken() {
            return toolsBroken;
        }

        public long getToolsReturned() {
            return toolsReturned;
        }

        /** Materials consumed to make the crafted copies of this tool. */
        public List<ItemAmount> getCost() {
            return cost;
        }

        /** True when this tool is only taken from storage and used, never crafted. */
        public boolean isUsedOnly() {
            return toolsTaken > 0L && toolsCrafted == 0L;
        }
    }

    private final int nonce;
    private final ItemKey target;
    private final int amount;
    private final Kind kind;
    private final boolean possible;
    private final boolean pinned;
    private final String reasonKey;
    private final List<Material> materials;
    private final List<Taken> taken;
    private final List<ItemAmount> missingItems;
    private boolean enchantedAllowed;
    private final List<FluidAmount> missingFluids;
    private final List<Step> steps;
    private final List<Tool> tools;
    private final List<FluidAmount> fluidsUsed;
    private final int[] omitted;
    private final int maxAmount;

    private OrderPlanData(int nonce, ItemKey target, int amount, Kind kind, boolean possible, String reasonKey,
        List<Material> materials, List<Taken> taken, List<ItemAmount> missingItems, List<FluidAmount> missingFluids,
        List<Step> steps, List<Tool> tools, List<FluidAmount> fluidsUsed, int[] omitted) {
        this(
            nonce,
            target,
            amount,
            kind,
            possible,
            reasonKey,
            materials,
            taken,
            missingItems,
            missingFluids,
            steps,
            tools,
            fluidsUsed,
            0,
            omitted);
    }

    private OrderPlanData(int nonce, ItemKey target, int amount, Kind kind, boolean possible, String reasonKey,
        List<Material> materials, List<Taken> taken, List<ItemAmount> missingItems, List<FluidAmount> missingFluids,
        List<Step> steps, List<Tool> tools, List<FluidAmount> fluidsUsed, int maxAmount, int[] omitted) {
        this(
            nonce,
            target,
            amount,
            kind,
            possible,
            false,
            reasonKey,
            materials,
            taken,
            missingItems,
            missingFluids,
            steps,
            tools,
            fluidsUsed,
            maxAmount,
            omitted);
    }

    private OrderPlanData(int nonce, ItemKey target, int amount, Kind kind, boolean possible, boolean pinned,
        String reasonKey, List<Material> materials, List<Taken> taken, List<ItemAmount> missingItems,
        List<FluidAmount> missingFluids, List<Step> steps, List<Tool> tools, List<FluidAmount> fluidsUsed,
        int maxAmount, int[] omitted) {
        this.nonce = nonce;
        this.target = target;
        this.amount = amount;
        this.kind = kind == null ? Kind.PLAN : kind;
        this.possible = possible;
        this.pinned = pinned;
        this.reasonKey = reasonKey;
        this.materials = immutable(materials);
        this.taken = immutable(taken);
        this.missingItems = immutable(missingItems);
        this.missingFluids = immutable(missingFluids);
        this.steps = immutable(steps);
        this.tools = immutable(tools);
        this.fluidsUsed = immutable(fluidsUsed);
        this.maxAmount = Math.max(0, Math.min(OrderLimits.MAX_AMOUNT, maxAmount));
        this.omitted = omitted == null ? new int[LIST_COUNT] : omitted.clone();
    }

    private static <T> List<T> immutable(List<T> list) {
        return list == null ? Collections.<T>emptyList() : Collections.unmodifiableList(new ArrayList<T>(list));
    }

    static OrderPlanData createDecoded(int nonce, ItemKey target, int amount, Kind kind, boolean possible,
        String reasonKey, List<Material> materials, List<Taken> taken, List<ItemAmount> missingItems,
        List<FluidAmount> missingFluids, List<Step> steps, List<Tool> tools, List<FluidAmount> fluidsUsed,
        int[] omitted) {
        return createDecoded(
            nonce,
            target,
            amount,
            kind,
            possible,
            reasonKey,
            materials,
            taken,
            missingItems,
            missingFluids,
            steps,
            tools,
            fluidsUsed,
            0,
            omitted);
    }

    static OrderPlanData createDecoded(int nonce, ItemKey target, int amount, Kind kind, boolean possible,
        String reasonKey, List<Material> materials, List<Taken> taken, List<ItemAmount> missingItems,
        List<FluidAmount> missingFluids, List<Step> steps, List<Tool> tools, List<FluidAmount> fluidsUsed,
        int maxAmount, int[] omitted) {
        return createDecoded(
            nonce,
            target,
            amount,
            kind,
            possible,
            false,
            reasonKey,
            materials,
            taken,
            missingItems,
            missingFluids,
            steps,
            tools,
            fluidsUsed,
            maxAmount,
            omitted);
    }

    static OrderPlanData createDecoded(int nonce, ItemKey target, int amount, Kind kind, boolean possible,
        boolean pinned, String reasonKey, List<Material> materials, List<Taken> taken, List<ItemAmount> missingItems,
        List<FluidAmount> missingFluids, List<Step> steps, List<Tool> tools, List<FluidAmount> fluidsUsed,
        int maxAmount, int[] omitted) {
        return new OrderPlanData(
            nonce,
            target,
            amount,
            kind,
            possible,
            pinned,
            reasonKey,
            materials,
            taken,
            missingItems,
            missingFluids,
            steps,
            tools,
            fluidsUsed,
            maxAmount,
            omitted);
    }

    public static OrderPlanData notReady(int nonce, ItemKey target, int amount, String stateKey) {
        return new OrderPlanData(
            nonce,
            target,
            amount,
            Kind.NOT_READY,
            false,
            stateKey,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null);
    }

    public static OrderPlanData busy(int nonce, ItemKey target, int amount) {
        return new OrderPlanData(
            nonce,
            target,
            amount,
            Kind.BUSY,
            false,
            OrderKeys.REASON_BUSY,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null);
    }

    public static OrderPlanData failed(int nonce, ItemKey target, int amount, String reasonKey) {
        return new OrderPlanData(
            nonce,
            target,
            amount,
            Kind.PLAN,
            false,
            reasonKey == null ? OrderKeys.REASON_FAILED : reasonKey,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null);
    }

    /** Answer to a max-amount request: the largest craftable amount (0 with a reason when none). */
    public static OrderPlanData maxAnswer(int nonce, ItemKey target, int maxAmount, String reasonKey) {
        int clamped = Math.max(0, Math.min(OrderLimits.MAX_AMOUNT, maxAmount));
        return new OrderPlanData(
            nonce,
            target,
            0,
            Kind.MAX_ANSWER,
            clamped > 0,
            clamped > 0 ? null : (reasonKey == null ? OrderKeys.REASON_NO_RECIPE : reasonKey),
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            clamped,
            null);
    }

    /**
     * Builds the answer from a finished plan. {@code planningStock} is the stock the planner saw
     * (with the target removed so an order always makes new items); {@code liveStock} is the stock
     * before that removal and is only used to report how many are in storage.
     */
    public static OrderPlanData fromPlan(CraftPlan plan, Map<ItemKey, Long> liveStock, Map<ItemKey, Long> planningStock,
        ItemKey target, int amount, int nonce) {
        return fromPlan(plan, liveStock, planningStock, target, amount, nonce, false);
    }

    public static OrderPlanData fromPlan(CraftPlan plan, Map<ItemKey, Long> liveStock, Map<ItemKey, Long> planningStock,
        ItemKey target, int amount, int nonce, boolean pinned) {
        if (plan == null) {
            return failed(nonce, target, amount, OrderKeys.REASON_FAILED);
        }
        Map<ItemKey, Long> live = liveStock == null ? Collections.<ItemKey, Long>emptyMap() : liveStock;
        Map<ItemKey, Long> planning = planningStock == null ? Collections.<ItemKey, Long>emptyMap() : planningStock;
        String reason = plan.isPossible() ? null : reasonKeyFor(plan);
        List<Material> materials = materials(plan, planning);
        List<Taken> taken = new ArrayList<Taken>();
        for (Map.Entry<ItemKey, Long> entry : plan.getItemsTaken()
            .entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null
                && entry.getValue()
                    .longValue() > 0L) {
                taken.add(
                    new Taken(
                        entry.getKey(),
                        entry.getValue()
                            .longValue(),
                        valueOf(live, entry.getKey())));
            }
        }
        List<ItemAmount> missingItems = new ArrayList<ItemAmount>();
        for (Map.Entry<ItemKey, Long> entry : plan.getMissingItems()
            .entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null
                && entry.getValue()
                    .longValue() > 0L) {
                missingItems.add(
                    new ItemAmount(
                        entry.getKey(),
                        entry.getValue()
                            .longValue()));
            }
        }
        List<FluidAmount> missingFluids = new ArrayList<FluidAmount>();
        for (Map.Entry<FluidKey, Long> entry : plan.getMissingFluids()
            .entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null
                && entry.getValue()
                    .longValue() > 0L) {
                missingFluids.add(
                    new FluidAmount(
                        entry.getKey(),
                        entry.getValue()
                            .longValue()));
            }
        }
        List<Step> steps = new ArrayList<Step>();
        for (CraftStep step : plan.getSteps()) {
            if (step == null || step.getRecipe() == null) {
                continue;
            }
            ItemKey output = step.getRecipe()
                .getOutputKey();
            if (output != null) {
                steps.add(
                    new Step(
                        output,
                        step.getRecipe()
                            .getOutputCount(),
                        step.getTimes()));
            } else {
                FluidKey fluid = step.getRecipe()
                    .getFluidOutputKey();
                if (fluid != null) {
                    long perRun = step.getRecipe()
                        .getFluidOutputAmount(fluid);
                    if (perRun > 0L) {
                        steps.add(
                            new Step(
                                fluid,
                                Math.multiplyExact(perRun, Math.max(1L, step.getTimes())),
                                step.getTimes()));
                    }
                }
            }
        }
        List<Tool> tools = new ArrayList<Tool>();
        if (!plan.getToolDetails()
            .isEmpty()) {
            for (ToolDetail detail : plan.getToolDetails()) {
                if (detail == null || detail.getTool() == null) {
                    continue;
                }
                List<ItemAmount> cost = new ArrayList<ItemAmount>();
                for (Map.Entry<ItemKey, Long> entry : detail.getCost()
                    .entrySet()) {
                    if (entry.getKey() != null && entry.getValue() != null
                        && entry.getValue()
                            .longValue() > 0L) {
                        cost.add(
                            new ItemAmount(
                                entry.getKey(),
                                entry.getValue()
                                    .longValue()));
                    }
                }
                tools.add(
                    new Tool(
                        detail.getTool(),
                        detail.getMaterial(),
                        detail.getUsesNeeded(),
                        detail.getToolsTaken(),
                        detail.getToolsCrafted(),
                        detail.getToolsBroken(),
                        detail.getToolsReturned(),
                        cost));
            }
        } else {
            for (ToolSummary summary : plan.getTools()) {
                if (summary == null || summary.getKind() == null) {
                    continue;
                }
                ItemKey template = null;
                try {
                    ItemStack stack = summary.getKind()
                        .getTemplate();
                    template = ItemKey.of(stack);
                } catch (RuntimeException e) {
                    template = null;
                }
                if (template == null) {
                    continue;
                }
                tools.add(
                    new Tool(
                        template,
                        summary.getUsesNeeded(),
                        summary.getToolsTaken(),
                        summary.getToolsCrafted(),
                        summary.getToolsBroken(),
                        summary.getToolsReturned()));
            }
        }
        List<FluidAmount> fluidsUsed = new ArrayList<FluidAmount>();
        for (Map.Entry<FluidKey, Long> entry : plan.getFluidUsed()
            .entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null
                && entry.getValue()
                    .longValue() > 0L) {
                fluidsUsed.add(
                    new FluidAmount(
                        entry.getKey(),
                        entry.getValue()
                            .longValue()));
            }
        }
        OrderPlanData answer = new OrderPlanData(
            nonce,
            target,
            amount,
            Kind.PLAN,
            plan.isPossible(),
            pinned,
            reason,
            materials,
            taken,
            missingItems,
            missingFluids,
            steps,
            tools,
            fluidsUsed,
            0,
            new int[LIST_COUNT]);
        answer.tableStep = io.github.miguelsilvaporto.sccport.crafter.CrafterOrderRouting.needsCrafter(plan);
        return answer;
    }

    /** Maps an impossible plan to the reason text key shown by the dialog. */
    public static String reasonKeyFor(CraftPlan plan) {
        if (plan == null) {
            return OrderKeys.REASON_FAILED;
        }
        if (plan.hasMissing()) {
            return OrderKeys.REASON_MISSING;
        }
        PlanProblem problem = plan.getProblem();
        if (problem == PlanProblem.RECIPE_LOOP) {
            return OrderKeys.REASON_NO_RECIPE;
        }
        return OrderKeys.reasonKey(problem);
    }

    /** Notes whether the player lets orders use enchanted things, for the switch in the window. */
    public OrderPlanData withEnchanted(boolean allowed) {
        enchantedAllowed = allowed;
        return this;
    }

    public boolean isEnchantedAllowed() {
        return enchantedAllowed;
    }

    /** The same answer with the reason beside each missing item. */
    public OrderPlanData explained(io.github.miguelsilvaporto.sccport.craft.RecipeSource source) {
        if (missingItems.isEmpty() || source == null) {
            return this;
        }
        List<ItemAmount> reasons = new ArrayList<ItemAmount>(missingItems.size());
        for (ItemAmount missing : missingItems) {
            String why = "";
            try {
                why = source.whyMissing(missing.getItem());
            } catch (RuntimeException | LinkageError e) {
                // An item of another mod that cannot be looked up simply has no reason.
            }
            reasons.add(new ItemAmount(missing.getItem(), missing.getAmount(), why));
        }
        return createDecoded(
            nonce,
            target,
            amount,
            kind,
            possible,
            pinned,
            reasonKey,
            materials,
            taken,
            reasons,
            missingFluids,
            steps,
            tools,
            fluidsUsed,
            maxAmount,
            omitted);
    }

    /** Localized fluid name for the order preview, tree and missing lists. */
    public static String fluidName(FluidKey fluid) {
        if (fluid == null || fluid.getFluid() == null) {
            return "?";
        }
        try {
            String unlocalized = fluid.getFluid()
                .getUnlocalizedName();
            if (unlocalized != null && !unlocalized.isEmpty()) {
                String translated = StatCollector.translateToLocal(unlocalized);
                if (translated != null && !translated.isEmpty() && !translated.equals(unlocalized)) {
                    return translated;
                }
            }
        } catch (RuntimeException ignored) {
            // fall through to the registry name
        }
        return fluid.getName();
    }

    private static long valueOf(Map<ItemKey, Long> map, ItemKey key) {
        Long value = map.get(key);
        return value == null ? 0L : value.longValue();
    }

    private static List<Material> materials(CraftPlan plan, Map<ItemKey, Long> planningStock) {
        Map<ItemKey, Long> needed = new LinkedHashMap<ItemKey, Long>();
        Map<ItemKey, Long> produced = new LinkedHashMap<ItemKey, Long>();
        for (CraftStep step : plan.getSteps()) {
            if (step == null || step.getRecipe() == null) {
                continue;
            }
            long times = step.getTimes();
            for (Map.Entry<ItemKey, Long> entry : step.getItemsUsed()
                .entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null
                    && entry.getValue()
                        .longValue() > 0L) {
                    add(
                        needed,
                        entry.getKey(),
                        entry.getValue()
                            .longValue());
                }
            }
            ItemKey output = step.getRecipe()
                .getOutputKey();
            if (output != null) {
                add(
                    produced,
                    output,
                    saturatedMultiply(
                        step.getRecipe()
                            .getOutputCount(),
                        times));
            }
        }
        Set<ItemKey> keys = new LinkedHashSet<ItemKey>(needed.keySet());
        keys.addAll(
            plan.getMissingItems()
                .keySet());
        List<Material> result = new ArrayList<Material>(keys.size());
        for (ItemKey key : keys) {
            if (key == null) {
                continue;
            }
            long missingReported = valueOf(plan.getMissingItems(), key);
            long need = Math.max(valueOf(needed, key), missingReported);
            if (need <= 0L) {
                continue;
            }
            long stock = valueOf(planningStock, key);
            long stored = Math.min(need, Math.max(0L, stock));
            long remaining = need - stored;
            long crafted = Math.min(remaining, valueOf(produced, key));
            long missing = Math.max(missingReported, remaining - crafted);
            if (stored + crafted + missing <= 0L) {
                continue;
            }
            result.add(new Material(key, stored, crafted, missing));
        }
        result.sort(new Comparator<Material>() {

            @Override
            public int compare(Material first, Material second) {
                int rank = Integer.compare(rank(first), rank(second));
                if (rank != 0) {
                    return rank;
                }
                return Long.compare(second.getTotal(), first.getTotal());
            }

            private int rank(Material material) {
                if (material.getMissing() > 0L) {
                    return 0;
                }
                return material.getStored() > 0L ? 1 : 2;
            }
        });
        return result;
    }

    private static void add(Map<ItemKey, Long> map, ItemKey key, long amount) {
        if (key == null || amount <= 0L) {
            return;
        }
        Long current = map.get(key);
        long sum;
        if (current == null) {
            sum = amount;
        } else {
            long old = current.longValue();
            if (Long.MAX_VALUE - old < amount) {
                sum = Long.MAX_VALUE;
            } else {
                sum = old + amount;
            }
        }
        map.put(key, Long.valueOf(sum));
    }

    private static long saturatedMultiply(long first, long second) {
        if (first <= 0L || second <= 0L) {
            return 0L;
        }
        if (first > Long.MAX_VALUE / second) {
            return Long.MAX_VALUE;
        }
        return first * second;
    }

    /** Returns a copy with each list limited to {@code limits[i]} entries and omitted counts set. */
    public OrderPlanData withLimits(int[] limits) {
        int[] safe = new int[LIST_COUNT];
        for (int i = 0; i < LIST_COUNT; i++) {
            safe[i] = limits == null || i >= limits.length ? 0 : Math.max(0, limits[i]);
        }
        return new OrderPlanData(
            nonce,
            target,
            amount,
            kind,
            possible,
            pinned,
            reasonKey,
            cut(materials, safe[LIST_MATERIALS]),
            cut(taken, safe[LIST_TAKEN]),
            cut(missingItems, safe[LIST_MISSING_ITEMS]),
            cut(missingFluids, safe[LIST_MISSING_FLUIDS]),
            cut(steps, safe[LIST_STEPS]),
            cut(tools, safe[LIST_TOOLS]),
            cut(fluidsUsed, safe[LIST_FLUIDS_USED]),
            maxAmount,
            omittedFor(safe)).withEnchanted(enchantedAllowed);
    }

    private static <T> List<T> cut(List<T> list, int limit) {
        int keep = Math.min(list.size(), limit);
        if (keep == 0) {
            return Collections.emptyList();
        }
        return new ArrayList<T>(list.subList(0, keep));
    }

    private int[] omittedFor(int[] limits) {
        return new int[] { Math.max(0, materials.size() - limits[LIST_MATERIALS]),
            Math.max(0, taken.size() - limits[LIST_TAKEN]),
            Math.max(0, missingItems.size() - limits[LIST_MISSING_ITEMS]),
            Math.max(0, missingFluids.size() - limits[LIST_MISSING_FLUIDS]),
            Math.max(0, steps.size() - limits[LIST_STEPS]), Math.max(0, tools.size() - limits[LIST_TOOLS]),
            Math.max(0, fluidsUsed.size() - limits[LIST_FLUIDS_USED]) };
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

    /** Largest craftable amount of a {@link Kind#MAX_ANSWER} answer; zero for other kinds. */
    public int getMaxAmount() {
        return maxAmount;
    }

    public Kind getKind() {
        return kind;
    }

    /** Known on the server only: some step is done on a crafting table, which takes a Calculation Crafter. */
    private transient boolean tableStep;

    public boolean hasTableStep() {
        return tableStep;
    }

    public boolean isPossible() {
        return possible;
    }

    /** True when the plan is impossible and pinned choices are involved (original missing.pinned hint). */
    public boolean isPinned() {
        return pinned;
    }

    public String getReasonKey() {
        return reasonKey;
    }

    public List<Material> getMaterials() {
        return materials;
    }

    public List<Taken> getTaken() {
        return taken;
    }

    public List<ItemAmount> getMissingItems() {
        return missingItems;
    }

    public List<FluidAmount> getMissingFluids() {
        return missingFluids;
    }

    public List<Step> getSteps() {
        return steps;
    }

    /** Estimated duration in seconds (1 second per craft run; 1.7.10 has no common machine rate API). */
    public long estimatedSeconds() {
        long runs = 0L;
        for (int i = 0; i < steps.size(); i++) {
            runs += steps.get(i)
                .getTimes();
        }
        if (runs <= 0L) {
            return 0L;
        }
        return runs;
    }

    public List<Tool> getTools() {
        return tools;
    }

    public List<FluidAmount> getFluidsUsed() {
        return fluidsUsed;
    }

    public int getOmitted(int list) {
        return list >= 0 && list < LIST_COUNT ? omitted[list] : 0;
    }

    public int[] getOmittedCounts() {
        return omitted.clone();
    }
}
