/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Reverse ingredient -> recipes index and recipe matching rules adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), calc/RecipeBook.java and client/screen/CraftSim.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.craft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Immutable reverse recipe index: from an ingredient item key to every recipe slot it can
 * satisfy. Built once per recipe cache and shared by every availability pass. Each recipe slot
 * pre-analyzes its accepted stacks (tool kind, fluid container) once so the planning worker does
 * not ask foreign item code during every candidate check.
 */
public final class AvailabilityIndex {

    /** One accepted ingredient stack with its pre-analyzed tool / fluid container identity. */
    static final class StackInfo {

        final ItemStack stack;
        /** Tool kind used when this template is paid as an ingredient (null for fluid containers). */
        final ToolKind toolKind;
        /** Tool kind for generic template matching, exactly as ToolLogic.describe sees it. */
        final ToolKind matchKind;
        final FluidContainerInfo fluidInfo;
        /** Empty container of a filled fluid container template, or null. */
        final StackInfo empty;

        private StackInfo(ItemStack stack, ToolKind toolKind, ToolKind matchKind, FluidContainerInfo fluidInfo,
            StackInfo empty) {
            this.stack = stack;
            this.toolKind = toolKind;
            this.matchKind = matchKind;
            this.fluidInfo = fluidInfo;
            this.empty = empty;
        }

        static StackInfo of(ItemStack stack) {
            ItemStack copy = stack.copy();
            copy.stackSize = 1;
            return analyze(copy, true);
        }

        private static StackInfo analyze(ItemStack copy, boolean allowEmpty) {
            FluidContainerInfo fluidInfo = FluidContainerInfo.of(copy);
            ToolKind matchKind = ToolLogic.describe(copy);
            ToolKind kind = fluidInfo == null ? matchKind : null;
            StackInfo empty = null;
            if (allowEmpty && fluidInfo != null) {
                ItemStack emptyStack = fluidInfo.getEmptyContainer();
                if (emptyStack != null && ToolLogic.isValid(emptyStack)) {
                    empty = analyze(ToolLogic.copySingle(emptyStack), false);
                }
            }
            return new StackInfo(copy, kind, matchKind, fluidInfo, empty);
        }

        /** Same rule as {@link ToolLogic#templateMatches(ItemStack, ItemStack)} without re-asking the item. */
        boolean matches(ItemStack candidate) {
            if (ToolLogic.regularMatch(stack, candidate)) {
                return true;
            }
            return matchKind != null && ToolLogic.compatible(matchKind, candidate);
        }
    }

    static final class Slot {

        final RecipeNode recipe;
        final boolean tool;
        /** Combined slot index inside {@link RecipeNode}: ingredients first, machine tools after. */
        final int index;
        final Ingredient ingredient;
        final List<StackInfo> templates;
        final List<ItemStack> acceptedStacks;
        /** True for machine recipes whose output is one of the accepted ingredients of this slot. */
        final boolean outputSlot;

        Slot(RecipeNode recipe, boolean tool, int index, Ingredient ingredient, boolean outputSlot,
            Map<ItemKey, StackInfo> stackCache) {
            this.recipe = recipe;
            this.tool = tool;
            this.index = index;
            this.ingredient = ingredient;
            this.outputSlot = outputSlot;
            List<ItemStack> accepted = ingredient.getAccepted();
            this.acceptedStacks = Collections.unmodifiableList(new ArrayList<ItemStack>(accepted));
            List<StackInfo> analyzed = new ArrayList<StackInfo>(accepted.size());
            for (ItemStack stack : accepted) {
                ItemKey key = ItemKey.of(stack);
                StackInfo info = key == null ? null : stackCache.get(key);
                if (info == null) {
                    info = StackInfo.of(stack);
                    if (key != null) {
                        stackCache.put(key, info);
                    }
                }
                analyzed.add(info);
            }
            this.templates = Collections.unmodifiableList(analyzed);
        }
    }

    static final class FluidNeed {

        final FluidKey fluid;
        final long perRun;

        FluidNeed(FluidKey fluid, long perRun) {
            this.fluid = fluid;
            this.perRun = perRun;
        }
    }

    static final class RecipeNode {

        final CraftRecipe recipe;
        final ItemKey output;
        final int outputCount;
        final boolean machine;
        final long selfPerRun;
        final long netGain;
        final List<Slot> slots;
        final List<Slot> toolSlots;
        final List<FluidNeed> fluidInputs;
        final boolean[] ingredientIsOutput;
        /** Number of slots the cheap closure pass has to satisfy (machine self slots are seeds). */
        final int closureSlots;
        /** True when any consumed slot accepts a filled fluid container. */
        final boolean hasFluidContainer;

        RecipeNode(CraftRecipe recipe, Map<ItemKey, StackInfo> stackCache) {
            this.recipe = recipe;
            this.output = recipe.getOutputKey();
            this.outputCount = recipe.getOutputCount();
            this.machine = recipe.isMachineRecipe();
            long self = machine ? recipe.selfConsumedPerRun() : 0L;
            this.selfPerRun = self;
            this.netGain = (long) outputCount - self;
            List<Ingredient> ingredients = recipe.getIngredients();
            this.slots = new ArrayList<Slot>(ingredients.size());
            this.ingredientIsOutput = new boolean[ingredients.size()];
            int closure = 0;
            boolean fluidContainer = false;
            for (int i = 0; i < ingredients.size(); i++) {
                Ingredient ingredient = ingredients.get(i);
                boolean outputSlot = ingredientIsOutput(ingredient, output);
                ingredientIsOutput[i] = outputSlot;
                Slot slot = new Slot(this, false, slots.size(), ingredient, outputSlot, stackCache);
                slots.add(slot);
                if (!(outputSlot && self > 0L) && !(self > 0L && netGain <= 0L)) {
                    closure++;
                }
                for (StackInfo info : slot.templates) {
                    if (info.fluidInfo != null) {
                        fluidContainer = true;
                        break;
                    }
                }
            }
            List<Ingredient> tools = recipe.getTools();
            this.toolSlots = new ArrayList<Slot>(tools.size());
            for (Ingredient tool : tools) {
                Slot slot = new Slot(this, true, slots.size() + toolSlots.size(), tool, false, stackCache);
                toolSlots.add(slot);
                if (!(self > 0L && netGain <= 0L)) {
                    closure++;
                }
            }
            this.closureSlots = closure;
            this.hasFluidContainer = fluidContainer;
            Map<FluidKey, Long> fluidMap = recipe.getFluidInputs();
            List<FluidNeed> needs = new ArrayList<FluidNeed>(fluidMap.size());
            for (Map.Entry<FluidKey, Long> entry : fluidMap.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null
                    && entry.getValue()
                        .longValue() > 0L) {
                    needs.add(
                        new FluidNeed(
                            entry.getKey(),
                            entry.getValue()
                                .longValue()));
                }
            }
            this.fluidInputs = Collections.unmodifiableList(needs);
        }

        private static boolean ingredientIsOutput(Ingredient ingredient, ItemKey output) {
            if (output == null) {
                return false;
            }
            for (ItemStack accepted : ingredient.getAccepted()) {
                if (output.equals(ItemKey.of(accepted))) {
                    return true;
                }
            }
            return false;
        }

        Slot slot(int index) {
            if (index < slots.size()) {
                return slots.get(index);
            }
            return toolSlots.get(index - slots.size());
        }
    }

    static final class SlotRef {

        final Slot slot;
        final StackInfo template;

        SlotRef(Slot slot, StackInfo template) {
            this.slot = slot;
            this.template = template;
        }
    }

    interface SlotVisitor {

        void visit(SlotRef ref);
    }

    private final List<RecipeNode> nodes;
    private final Map<ItemKey, List<RecipeNode>> byOutput;
    private final Map<Item, List<SlotRef>> anyDamage;
    private final Map<Item, Map<Integer, List<SlotRef>>> fixedDamage;

    private AvailabilityIndex(List<RecipeNode> nodes, Map<ItemKey, List<RecipeNode>> byOutput,
        Map<Item, List<SlotRef>> anyDamage, Map<Item, Map<Integer, List<SlotRef>>> fixedDamage) {
        this.nodes = Collections.unmodifiableList(nodes);
        Map<ItemKey, List<RecipeNode>> copy = new LinkedHashMap<ItemKey, List<RecipeNode>>();
        for (Map.Entry<ItemKey, List<RecipeNode>> entry : byOutput.entrySet()) {
            copy.put(entry.getKey(), Collections.unmodifiableList(entry.getValue()));
        }
        this.byOutput = Collections.unmodifiableMap(copy);
        this.anyDamage = anyDamage;
        this.fixedDamage = fixedDamage;
    }

    public static AvailabilityIndex empty() {
        return new AvailabilityIndex(
            new ArrayList<RecipeNode>(),
            new LinkedHashMap<ItemKey, List<RecipeNode>>(),
            new IdentityHashMap<Item, List<SlotRef>>(),
            new IdentityHashMap<Item, Map<Integer, List<SlotRef>>>());
    }

    /**
     * Builds the reverse index by enumerating every output of the source. The source must list
     * its outputs in {@link RecipeSource#outputKeys()}.
     */
    public static AvailabilityIndex of(RecipeSource source) {
        if (source == null) {
            return empty();
        }
        List<RecipeNode> nodes = new ArrayList<RecipeNode>();
        Map<ItemKey, List<RecipeNode>> byOutput = new LinkedHashMap<ItemKey, List<RecipeNode>>();
        IdentityHashMap<CraftRecipe, RecipeNode> seen = new IdentityHashMap<CraftRecipe, RecipeNode>();
        Map<ItemKey, StackInfo> stackCache = new HashMap<ItemKey, StackInfo>();
        for (ItemKey output : source.outputKeys()) {
            List<CraftRecipe> recipes = source.recipesFor(output);
            if (recipes == null || recipes.isEmpty()) {
                continue;
            }
            for (CraftRecipe recipe : recipes) {
                if (recipe == null || seen.containsKey(recipe)) {
                    continue;
                }
                RecipeNode node = buildNode(recipe, stackCache);
                if (node == null) {
                    continue;
                }
                seen.put(recipe, node);
                nodes.add(node);
                List<RecipeNode> list = byOutput.get(node.output);
                if (list == null) {
                    list = new ArrayList<RecipeNode>(2);
                    byOutput.put(node.output, list);
                }
                list.add(node);
            }
        }
        return build(nodes, byOutput);
    }

    /** Builds an index directly from a recipe list (machine recipes of one network). */
    public static AvailabilityIndex ofRecipes(List<CraftRecipe> recipes) {
        if (recipes == null || recipes.isEmpty()) {
            return empty();
        }
        List<RecipeNode> nodes = new ArrayList<RecipeNode>(recipes.size());
        Map<ItemKey, List<RecipeNode>> byOutput = new LinkedHashMap<ItemKey, List<RecipeNode>>();
        IdentityHashMap<CraftRecipe, RecipeNode> seen = new IdentityHashMap<CraftRecipe, RecipeNode>();
        Map<ItemKey, StackInfo> stackCache = new HashMap<ItemKey, StackInfo>();
        for (int i = 0; i < recipes.size(); i++) {
            CraftRecipe recipe = recipes.get(i);
            if (recipe == null || seen.containsKey(recipe)) {
                continue;
            }
            RecipeNode node = buildNode(recipe, stackCache);
            if (node == null) {
                continue;
            }
            seen.put(recipe, node);
            nodes.add(node);
            List<RecipeNode> list = byOutput.get(node.output);
            if (list == null) {
                list = new ArrayList<RecipeNode>(2);
                byOutput.put(node.output, list);
            }
            list.add(node);
        }
        return build(nodes, byOutput);
    }

    private static RecipeNode buildNode(CraftRecipe recipe, Map<ItemKey, StackInfo> stackCache) {
        if (recipe == null) {
            return null;
        }
        ItemKey output = recipe.getOutputKey();
        if (output == null || recipe.getOutputCount() <= 0) {
            return null;
        }
        return new RecipeNode(recipe, stackCache);
    }

    private static AvailabilityIndex build(List<RecipeNode> nodes, Map<ItemKey, List<RecipeNode>> byOutput) {
        Map<Item, List<SlotRef>> anyDamage = new IdentityHashMap<Item, List<SlotRef>>();
        Map<Item, Map<Integer, List<SlotRef>>> fixedDamage = new IdentityHashMap<Item, Map<Integer, List<SlotRef>>>();
        for (RecipeNode node : nodes) {
            if (node.selfPerRun > 0L && node.netGain <= 0L) {
                continue; // rule 7: no net gain, never usable
            }
            for (Slot slot : node.slots) {
                if (slot.outputSlot && node.selfPerRun > 0L) {
                    continue; // seed is checked separately by the closure pass
                }
                registerSlot(slot, anyDamage, fixedDamage);
            }
            for (Slot slot : node.toolSlots) {
                registerSlot(slot, anyDamage, fixedDamage);
            }
        }
        return new AvailabilityIndex(nodes, byOutput, anyDamage, fixedDamage);
    }

    private static void registerSlot(Slot slot, Map<Item, List<SlotRef>> anyDamage,
        Map<Item, Map<Integer, List<SlotRef>>> fixedDamage) {
        for (StackInfo template : slot.templates) {
            Item item = template.stack.getItem();
            if (item == null) {
                continue;
            }
            boolean anyDamageMatch = template.stack.getItemDamage() == OreDictionary.WILDCARD_VALUE
                || template.toolKind != null && template.toolKind.getMode() == ToolKind.WearMode.DAMAGE_WEAR;
            SlotRef ref = new SlotRef(slot, template);
            if (anyDamageMatch) {
                List<SlotRef> list = anyDamage.get(item);
                if (list == null) {
                    list = new ArrayList<SlotRef>(2);
                    anyDamage.put(item, list);
                }
                list.add(ref);
            } else {
                Map<Integer, List<SlotRef>> byDamage = fixedDamage.get(item);
                if (byDamage == null) {
                    byDamage = new LinkedHashMap<Integer, List<SlotRef>>();
                    fixedDamage.put(item, byDamage);
                }
                Integer damage = Integer.valueOf(template.stack.getItemDamage());
                List<SlotRef> list = byDamage.get(damage);
                if (list == null) {
                    list = new ArrayList<SlotRef>(2);
                    byDamage.put(damage, list);
                }
                list.add(ref);
            }
        }
    }

    public boolean isEmpty() {
        return nodes.isEmpty();
    }

    public int recipeCount() {
        return nodes.size();
    }

    List<RecipeNode> nodes() {
        return nodes;
    }

    List<RecipeNode> recipesFor(ItemKey output) {
        if (output == null) {
            return Collections.emptyList();
        }
        List<RecipeNode> list = byOutput.get(output);
        return list == null ? Collections.<RecipeNode>emptyList() : list;
    }

    void visitSlots(ItemKey key, ItemStack stack, boolean toolsOnly, SlotVisitor visitor) {
        if (key == null || stack == null || key.getItem() == null) {
            return;
        }
        Item item = key.getItem();
        List<SlotRef> any = anyDamage.get(item);
        if (any != null) {
            visitList(any, stack, toolsOnly, visitor);
        }
        Map<Integer, List<SlotRef>> byDamage = fixedDamage.get(item);
        if (byDamage != null) {
            List<SlotRef> fixed = byDamage.get(Integer.valueOf(key.getDamage()));
            if (fixed != null) {
                visitList(fixed, stack, toolsOnly, visitor);
            }
        }
    }

    private static void visitList(List<SlotRef> refs, ItemStack stack, boolean toolsOnly, SlotVisitor visitor) {
        int size = refs.size();
        for (int i = 0; i < size; i++) {
            SlotRef ref = refs.get(i);
            if (toolsOnly && !ref.slot.tool) {
                continue;
            }
            if (ref.template.matches(stack)) {
                visitor.visit(ref);
            }
        }
    }
}
