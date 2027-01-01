package io.github.miguelsilvaporto.sccport.craft;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * All recipes of a source as plain number arrays, to find out quickly what a stock can lead to at
 * all and what it costs at least. Amounts in stock are not looked at, so the answer may say yes to
 * something that is impossible, but never no to something that is possible.
 *
 * <p>
 * A graph never changes after it was built and can be shared by any number of threads.
 */
public final class RecipeGraph {

    private static final int REMEMBERED_ANSWERS = 8;
    /** Fluid that weighs as much as one piece of raw material: one ingot of molten metal. */
    static final double MB_PER_PIECE = 144.0D;
    /** Part of its weight that an item still has when some of it is in stock. */
    private static final float IN_STOCK = 1.0e-4F;
    /** Keeps the shorter of two ways that lack the same. */
    private static final float RUN_WEIGHT = 1.0e-5F;
    private static final float LOOP_WEIGHT = 1.0e12F;
    /** Amount that marks a tool a machine keeps. */
    private static final int KEPT = 0;
    /** A node can get cheaper again when a recipe gives many pieces; a gain without end is cut off. */
    private static final int MAX_VISITS = 8;

    /** Nodes by item and damage, with or without NBT; damage 32767 is the item of any damage. */
    private final Map<Item, Map<Integer, Integer>> nodes = new IdentityHashMap<Item, Map<Integer, Integer>>();
    /** Nodes of items with exactly this NBT; each also counts as its item and damage. */
    private final Map<ItemKey, Integer> taggedNodes = new HashMap<ItemKey, Integer>();
    /** One use of a tool by item and damage: a recipe wears the tool instead of using it up. */
    private final Map<Item, Map<Integer, Integer>> useNodes = new IdentityHashMap<Item, Map<Integer, Integer>>();
    private final Map<FluidKey, Integer> fluidNodes = new HashMap<FluidKey, Integer>();
    private final Map<String, Integer> machineIds = new LinkedHashMap<String, Integer>();
    /** Tools with their wear in the damage value: the same item of any other damage serves too. */
    private final Set<ItemKey> wearsInDamage = new HashSet<ItemKey>();
    private int nodeCount;
    private final int[] wildcardOf;
    private final boolean[] primaryFluid;
    private final int recipeCount;
    private final int[] recipeMachine;
    private final long[] recipeEu;
    /** New pieces of the output from one run. */
    private final int[] gain;
    private final int[] slotsPerRecipe;
    private final int[] outputStart;
    private final int[] outputNodes;
    /** Amount of the output node per run: item pieces or fluid mB. */
    private final int[] outputAmounts;
    private final int[] slotRecipe;
    private final int[] edgeStart;
    private final int[] edgeSlots;
    /** Pieces or mB of the node that one run needs in the slot. */
    private final int[] edgeAmounts;
    /** Node for one use of the tool that a recipe makes, or -1, and how often the tool can be used. */
    private final int[] useOutput;
    private final float[] toolLife;
    /** Slot of a real circuit item that a machine with a circuit setting does not need. */
    private final int[] circuitSlot;
    /** Slot of the own output that a recipe needs to begin with, or -1. */
    private final int[] seedSlot;
    private final ItemKey[] seedKey;
    private final long[] seedCount;
    private final Map<ItemKey, int[]> seedRecipes;
    /** Work of the planner that depends only on the recipes and is kept between plans. */
    private final Map<Object, Object> shared = new ConcurrentHashMap<Object, Object>();
    /** Weight of one missing piece of every node, worked out when a plan first lacks something. */
    private float[] missingWeights;
    private final List<ItemStack> toolPlaceholders = new ArrayList<ItemStack>();
    private boolean toolPrewarmed;
    /** What the player is told when an item is missing; the same answer for every plan of this graph. */
    private final Map<ItemKey, MissingKind> missingKinds = new ConcurrentHashMap<ItemKey, MissingKind>();
    private final LinkedHashMap<Question, Answer> answers = new LinkedHashMap<Question, Answer>(16, 0.75F, true) {

        private static final long serialVersionUID = 1L;

        @Override
        protected boolean removeEldestEntry(Map.Entry<Question, Answer> eldest) {
            return size() > REMEMBERED_ANSWERS;
        }
    };

    private RecipeGraph(Collection<CraftRecipe> given) {
        Ints machine = new Ints();
        Ints slotCounts = new Ints();
        Ints outStart = new Ints();
        Ints outNodes = new Ints();
        Ints outAmounts = new Ints();
        Ints primaryFluidNodes = new Ints();
        Ints slots = new Ints();
        Ints edgeNode = new Ints();
        Ints edgeSlot = new Ints();
        Ints edgeAmount = new Ints();
        Ints outCounts = new Ints();
        Ints circuits = new Ints();
        Ints seeds = new Ints();
        List<Long> eu = new ArrayList<Long>();
        List<ItemKey> seedKeys = new ArrayList<ItemKey>();
        List<Long> seedCounts = new ArrayList<Long>();
        Map<ItemKey, int[]> templates = new HashMap<ItemKey, int[]>();
        List<ItemStack> outputs = new ArrayList<ItemStack>();
        Map<CraftRecipe, Boolean> seen = new IdentityHashMap<CraftRecipe, Boolean>();
        for (CraftRecipe recipe : given) {
            if (recipe == null || seen.put(recipe, Boolean.TRUE) != null) {
                continue;
            }
            ItemKey output = recipe.getOutputKey();
            boolean fluidOnly = output == null;
            if (!fluidOnly && recipe.getOutputCount() <= 0) {
                continue;
            }
            FluidKey primaryFluid = null;
            long primaryFluidNet = 0L;
            if (fluidOnly) {
                for (Map.Entry<FluidKey, Long> entry : recipe.getFluidOutputs()
                    .entrySet()) {
                    if (entry.getKey() == null || entry.getValue() == null) {
                        continue;
                    }
                    long out = entry.getValue()
                        .longValue();
                    Long in = recipe.getFluidInputs()
                        .get(entry.getKey());
                    long net = out - Math.min(out, in == null ? 0L : in.longValue());
                    if (net > 0L) {
                        primaryFluid = entry.getKey();
                        primaryFluidNet = net;
                        break;
                    }
                }
                if (primaryFluid == null) {
                    continue;
                }
            }
            boolean isMachine = recipe.isMachineRecipe();
            long self = isMachine && !fluidOnly ? recipe.selfConsumedPerRun() : 0L;
            if (!fluidOnly && self > 0L && recipe.getOutputCount() <= self) {
                continue;
            }
            int index = machine.size;
            int firstSlot = slots.size;
            int seedSlotIndex = -1;
            List<Ingredient> recipeIngredients = recipe.rawIngredients();
            for (int ii = 0; ii < recipeIngredients.size(); ii++) {
                Ingredient ingredient = recipeIngredients.get(ii);
                if (!fluidOnly && self > 0L && accepts(ingredient, output)) {
                    if (seedSlotIndex < 0) {
                        seedSlotIndex = addSlot(slots, index);
                        edge(edgeNode, edgeSlot, edgeAmount, node(output), seedSlotIndex, 1);
                    }
                    continue;
                }
                addIngredient(ingredient, false, index, slots, edgeNode, edgeSlot, edgeAmount, templates);
            }
            List<Ingredient> recipeTools = recipe.rawTools();
            for (int ii = 0; ii < recipeTools.size(); ii++) {
                addIngredient(recipeTools.get(ii), true, index, slots, edgeNode, edgeSlot, edgeAmount, templates);
            }
            int circuitIndex = -1;
            ItemStack circuit = isMachine ? recipe.getCircuit() : null;
            if (circuit != null) {
                circuitIndex = addIngredient(
                    Ingredient.of(circuit),
                    true,
                    index,
                    slots,
                    edgeNode,
                    edgeSlot,
                    edgeAmount,
                    templates);
                if (!recipe.isCircuitFree()) {
                    circuitIndex = -1;
                }
            }
            for (Map.Entry<FluidKey, Long> fluid : recipe.getFluidInputs()
                .entrySet()) {
                edge(
                    edgeNode,
                    edgeSlot,
                    edgeAmount,
                    node(fluid.getKey()),
                    addSlot(slots, index),
                    (int) Math.min(
                        Integer.MAX_VALUE,
                        fluid.getValue()
                            .longValue()));
            }
            outputs.add(recipe.outputView());
            long gain = fluidOnly ? primaryFluidNet : (long) recipe.getOutputCount() - self;
            outCounts.add((int) Math.min(Integer.MAX_VALUE, Math.max(0L, gain)));
            machine.add(isMachine ? machineId(recipe.getMachineType()) : -1);
            eu.add(Long.valueOf(recipe.getEuPerTick()));
            slotCounts.add(slots.size - firstSlot);
            circuits.add(circuitIndex);
            seeds.add(seedSlotIndex);
            seedKeys.add(seedSlotIndex < 0 ? null : output);
            seedCounts.add(Long.valueOf(self));
            outStart.add(outNodes.size);
            if (fluidOnly) {
                int primaryNode = node(primaryFluid);
                outNodes.add(primaryNode);
                primaryFluidNodes.add(primaryNode);
                outAmounts.add((int) Math.min(Integer.MAX_VALUE, primaryFluidNet));
            } else {
                outNodes.add(node(output));
                outAmounts.add((int) Math.min(Integer.MAX_VALUE, Math.max(1L, gain)));
            }
            for (CraftRecipe.ItemOutput extra : recipe.getChanceOutputs()) {
                if (extra.getChance() >= 10000 && extra.getItem() != null) {
                    outNodes.add(node(extra.getItem()));
                    outAmounts.add(1);
                }
            }
            for (ItemStack leftover : recipe.leftoversView()) {
                outNodes.add(node(ItemKey.of(leftover)));
                outAmounts.add(1);
            }
            for (Map.Entry<FluidKey, Long> fluid : recipe.getFluidOutputs()
                .entrySet()) {
                if (fluid.getKey() == null || fluid.getValue() == null) {
                    continue;
                }
                if (fluidOnly && fluid.getKey()
                    .equals(primaryFluid)) {
                    continue;
                }
                long out = fluid.getValue()
                    .longValue();
                Long in = recipe.getFluidInputs()
                    .get(fluid.getKey());
                long net = out - Math.min(out, in == null ? 0L : in.longValue());
                if (net > 0L) {
                    int fluidNode = node(fluid.getKey());
                    outNodes.add(fluidNode);
                    if (recipe.getFluidInputs()
                        .isEmpty()) {
                        primaryFluidNodes.add(fluidNode);
                    }
                    outAmounts.add((int) Math.min(Integer.MAX_VALUE, net));
                }
            }
        }
        outStart.add(outNodes.size);
        this.primaryFluid = new boolean[nodeCount];
        for (int i = 0; i < primaryFluidNodes.size; i++) {
            this.primaryFluid[primaryFluidNodes.values[i]] = true;
        }
        this.recipeCount = machine.size;
        this.recipeMachine = machine.toArray();
        this.gain = outCounts.toArray();
        this.slotsPerRecipe = slotCounts.toArray();
        this.outputStart = outStart.toArray();
        this.outputNodes = outNodes.toArray();
        this.outputAmounts = outAmounts.toArray();
        this.slotRecipe = slots.toArray();
        this.circuitSlot = circuits.toArray();
        this.seedSlot = seeds.toArray();
        this.seedKey = seedKeys.toArray(new ItemKey[0]);
        this.recipeEu = longs(eu);
        this.seedCount = longs(seedCounts);
        Map<ItemKey, Ints> seedIndex = new HashMap<ItemKey, Ints>();
        for (int r = 0; r < recipeCount; r++) {
            ItemKey key = seedKey[r];
            if (key == null) {
                continue;
            }
            Ints recipes = seedIndex.get(key);
            if (recipes == null) {
                recipes = new Ints();
                seedIndex.put(key, recipes);
            }
            recipes.add(r);
        }
        Map<ItemKey, int[]> frozenSeeds = new HashMap<ItemKey, int[]>(seedIndex.size() * 4 / 3 + 1);
        for (Map.Entry<ItemKey, Ints> entry : seedIndex.entrySet()) {
            frozenSeeds.put(
                entry.getKey(),
                entry.getValue()
                    .toArray());
        }
        this.seedRecipes = frozenSeeds;
        this.useOutput = new int[recipeCount];
        this.toolLife = new float[recipeCount];
        ToolWear wear = new ToolWear();
        for (int r = 0; r < recipeCount; r++) {
            ItemStack output = outputs.get(r);
            if (output == null) {
                useOutput[r] = -1;
                continue;
            }
            Map<Integer, Integer> uses = useNodes.get(output.getItem());
            Integer node = uses == null ? null : uses.get(Integer.valueOf(output.getItemDamage()));
            Integer any = uses == null ? null : uses.get(Integer.valueOf(OreDictionary.WILDCARD_VALUE));
            ToolKind kind = node == null && any == null ? null : ToolLogic.describeKnown(output);
            useOutput[r] = kind == null ? -1 : (node == null ? any : node).intValue();
            if (kind != null) {
                long life = wear.remainingUses(ToolLogic.copySingle(output), kind);
                toolLife[r] = life == ToolWear.UNKNOWN ? 1.0F : Math.max(1.0F, (float) life);
            }
        }
        // Every item gets its "any damage" node before the edges are laid out.
        for (Map<Integer, Integer> byDamage : nodes.values()) {
            Integer any = Integer.valueOf(OreDictionary.WILDCARD_VALUE);
            if (!byDamage.containsKey(any)) {
                byDamage.put(any, Integer.valueOf(nodeCount++));
            }
        }
        this.wildcardOf = new int[nodeCount];
        Arrays.fill(wildcardOf, -1);
        for (Map<Integer, Integer> byDamage : nodes.values()) {
            int any = byDamage.get(Integer.valueOf(OreDictionary.WILDCARD_VALUE))
                .intValue();
            for (Integer value : byDamage.values()) {
                wildcardOf[value.intValue()] = any;
            }
        }
        for (Map.Entry<ItemKey, Integer> tagged : taggedNodes.entrySet()) {
            wildcardOf[tagged.getValue()
                .intValue()] = find(
                    tagged.getKey()
                        .getItem(),
                    tagged.getKey()
                        .getDamage());
        }
        for (Map<Integer, Integer> byDamage : useNodes.values()) {
            Integer any = byDamage.get(Integer.valueOf(OreDictionary.WILDCARD_VALUE));
            for (Integer value : byDamage.values()) {
                wildcardOf[value.intValue()] = any == null ? -1 : any.intValue();
            }
        }
        this.edgeStart = new int[nodeCount + 1];
        for (int i = 0; i < edgeNode.size; i++) {
            edgeStart[edgeNode.values[i] + 1]++;
        }
        for (int i = 0; i < nodeCount; i++) {
            edgeStart[i + 1] += edgeStart[i];
        }
        int[] fill = Arrays.copyOf(edgeStart, nodeCount);
        this.edgeSlots = new int[edgeNode.size];
        this.edgeAmounts = new int[edgeNode.size];
        for (int i = 0; i < edgeNode.size; i++) {
            int at = fill[edgeNode.values[i]]++;
            edgeSlots[at] = edgeSlot.values[i];
            edgeAmounts[at] = edgeAmount.values[i];
        }
    }

    /** Graph of the given recipes. */
    public static RecipeGraph of(Collection<CraftRecipe> recipes) {
        return new RecipeGraph(recipes == null ? Collections.<CraftRecipe>emptyList() : recipes);
    }

    /** Forgets how long tools last; for the start of another game. */
    public static void forgetTools() {
        ToolWear.forget();
    }

    public int recipeCount() {
        return recipeCount;
    }

    /** True when any recipe in this graph mentions or produces a fluid. */
    public boolean hasFluidNodes() {
        return !fluidNodes.isEmpty();
    }

    /** Results of the planner that depend on nothing but these recipes. */
    Map<Object, Object> shared() {
        return shared;
    }

    private static long[] longs(List<Long> values) {
        long[] result = new long[values.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = values.get(i)
                .longValue();
        }
        return result;
    }

    private static boolean accepts(Ingredient ingredient, ItemKey output) {
        List<ItemStack> accepted = ingredient.accepted();
        for (int i = 0; i < accepted.size(); i++) {
            if (output.equals(ItemKey.of(accepted.get(i)))) {
                return true;
            }
        }
        return false;
    }

    private static int addSlot(Ints slots, int recipe) {
        slots.add(recipe);
        return slots.size - 1;
    }

    private static void edge(Ints edgeNode, Ints edgeSlot, Ints edgeAmount, int node, int slot, int amount) {
        edgeNode.add(node);
        edgeSlot.add(slot);
        edgeAmount.add(amount);
    }

    private int addIngredient(Ingredient ingredient, boolean kept, int recipe, Ints slots, Ints edgeNode, Ints edgeSlot,
        Ints edgeAmount, Map<ItemKey, int[]> templates) {
        int slot = addSlot(slots, recipe);
        List<ItemStack> acceptedList = ingredient.accepted();
        for (int ai = 0; ai < acceptedList.size(); ai++) {
            ItemStack accepted = acceptedList.get(ai);
            if (accepted == null || accepted.getItem() == null) {
                continue;
            }
            ItemKey key = ItemKey.of(accepted);
            int[] from = key == null ? null : templates.get(key);
            if (from == null) {
                from = nodesOfTemplate(accepted);
                if (key != null) {
                    templates.put(key, from);
                }
            }
            for (int i = 0; i < from.length; i += 3) {
                // A tool that stays in the machine costs nothing, but it has to be there.
                edge(edgeNode, edgeSlot, edgeAmount, kept ? from[i + 2] : from[i], slot, kept ? KEPT : from[i + 1]);
            }
        }
        return slot;
    }

    /**
     * What can pay a template, in groups of three: a node, its amount, and the node for the same thing
     * when a machine only keeps it. A filled container can also be paid with its fluid.
     */
    private int[] nodesOfTemplate(ItemStack template) {
        Ints result = new Ints();
        int whole = node(ItemKey.of(template));
        FluidContainerInfo fluid = FluidContainerInfo.of(template);
        if (fluid == null && ToolLogic.isToolStack(template)) {
            result.add(node(useNodes, template.getItem(), template.getItemDamage()));
            result.add(1);
            result.add(whole);
            ToolKind kind = ToolLogic.describe(template);
            if (kind == null) {
                toolPlaceholders.add(template);
            }
            if (kind != null && kind.getMode() == ToolKind.WearMode.DAMAGE_WEAR) {
                wearsInDamage.add(ItemKey.of(template));
                result.add(node(useNodes, template.getItem(), OreDictionary.WILDCARD_VALUE));
                result.add(1);
                result.add(node(nodes, template.getItem(), OreDictionary.WILDCARD_VALUE));
            }
            return result.toArray();
        }
        result.add(whole);
        result.add(1);
        result.add(whole);
        if (fluid != null) {
            result.add(node(fluid.getFluid()));
            result.add((int) Math.min(Integer.MAX_VALUE, fluid.getAmount()));
            result.add(node(fluid.getFluid()));
        }
        return result.toArray();
    }

    /** Node of exactly this item; its item and damage get a node too. */
    private int node(ItemKey key) {
        int plain = node(nodes, key.getItem(), key.getDamage());
        if (!key.hasTag()) {
            return plain;
        }
        Integer found = taggedNodes.get(key);
        if (found == null) {
            found = Integer.valueOf(nodeCount++);
            taggedNodes.put(key, found);
        }
        return found.intValue();
    }

    private int node(Map<Item, Map<Integer, Integer>> kind, Item item, int damage) {
        Map<Integer, Integer> byDamage = kind.get(item);
        if (byDamage == null) {
            byDamage = new HashMap<Integer, Integer>(4);
            kind.put(item, byDamage);
        }
        Integer found = byDamage.get(Integer.valueOf(damage));
        if (found == null) {
            found = Integer.valueOf(nodeCount++);
            byDamage.put(Integer.valueOf(damage), found);
        }
        return found.intValue();
    }

    private int node(FluidKey fluid) {
        Integer found = fluidNodes.get(fluid);
        if (found == null) {
            found = Integer.valueOf(nodeCount++);
            fluidNodes.put(fluid, found);
        }
        return found.intValue();
    }

    private int machineId(String type) {
        Integer id = machineIds.get(type);
        if (id == null) {
            id = Integer.valueOf(machineIds.size());
            machineIds.put(type, id);
        }
        return id.intValue();
    }

    private int find(Item item, int damage) {
        return find(nodes, item, damage);
    }

    /** Node of exactly this item, or -1 when no recipe has to do with it. */
    private int find(ItemKey key) {
        if (!key.hasTag()) {
            return find(nodes, key.getItem(), key.getDamage());
        }
        Integer tagged = taggedNodes.get(key);
        return tagged == null ? -1 : tagged.intValue();
    }

    /** Node of exactly this stack, or -1; looks the NBT up without copying it. */
    private int find(ItemStack template) {
        if (template == null || template.getItem() == null) {
            return -1;
        }
        if (template.stackTagCompound == null) {
            return find(nodes, template.getItem(), template.getItemDamage());
        }
        Integer tagged = taggedNodes.get(ItemKey.lookup(template));
        return tagged == null ? -1 : tagged.intValue();
    }

    private static int find(Map<Item, Map<Integer, Integer>> kind, Item item, int damage) {
        Map<Integer, Integer> byDamage = kind.get(item);
        Integer found = byDamage == null ? null : byDamage.get(Integer.valueOf(damage));
        return found == null ? -1 : found.intValue();
    }

    /** What the stock, the fluids, the held tools and the machines of the environment can lead to. */
    Answer reachable(Map<ItemKey, Long> stock, Map<ItemKey, Long> seedStock, Set<ItemKey> machineTools,
        FluidStore fluids, PlanEnvironment environment, Set<String> freeCircuitTypes, BooleanSupplier cancelled) {
        return reachable(stock, null, seedStock, machineTools, fluids, environment, freeCircuitTypes, cancelled);
    }

    /** Same question with the stock keys already listed, so a snapshot is not iterated again. */
    Answer reachable(Map<ItemKey, Long> stock, Iterable<ItemKey> stockKeys, Map<ItemKey, Long> seedStock,
        Set<ItemKey> machineTools, FluidStore fluids, PlanEnvironment environment, Set<String> freeCircuitTypes,
        BooleanSupplier cancelled) {
        Question question = new Question();
        PlanEnvironment env = environment == null ? PlanEnvironment.DEFAULT : environment;
        question.voltage = new long[machineIds.size()];
        question.freeCircuit = new boolean[machineIds.size()];
        for (Map.Entry<String, Integer> entry : machineIds.entrySet()) {
            int id = entry.getValue()
                .intValue();
            question.voltage[id] = env.highestVoltage(entry.getKey());
            question.freeCircuit[id] = freeCircuitTypes != null && freeCircuitTypes.contains(entry.getKey());
        }
        float[] start = new float[nodeCount];
        if (stock != null) {
            if (stockKeys != null) {
                for (ItemKey key : stockKeys) {
                    if (key == null) {
                        continue;
                    }
                    Long value = stock.get(key);
                    if (value != null && value.longValue() > 0L) {
                        addStart(start, key, 1.0F / value.floatValue());
                    }
                }
            } else {
                for (Map.Entry<ItemKey, Long> entry : stock.entrySet()) {
                    if (entry.getKey() != null && entry.getValue() != null
                        && entry.getValue()
                            .longValue() > 0L) {
                        addStart(
                            start,
                            entry.getKey(),
                            1.0F / entry.getValue()
                                .floatValue());
                    }
                }
            }
        }
        if (machineTools != null) {
            for (ItemKey key : machineTools) {
                if (key != null) {
                    addStart(start, key, Float.MIN_NORMAL);
                }
            }
        }
        for (Map.Entry<FluidKey, Integer> entry : fluidNodes.entrySet()) {
            long amount = fluids == null ? 0L : fluids.getAmount(entry.getKey());
            if (amount > 0L) {
                start[entry.getValue()
                    .intValue()] = 1.0F / amount;
            }
        }
        question.start = start;
        Ints seeded = new Ints();
        if (seedStock != null && !seedStock.isEmpty()) {
            for (Map.Entry<ItemKey, Long> entry : seedStock.entrySet()) {
                Long heldValue = entry.getValue();
                if (entry.getKey() == null || heldValue == null) {
                    continue;
                }
                int[] recipes = seedRecipes.get(entry.getKey());
                if (recipes == null) {
                    continue;
                }
                long held = heldValue.longValue();
                for (int i = 0; i < recipes.length; i++) {
                    int r = recipes[i];
                    if (held >= seedCount[r]) {
                        seeded.add(r);
                    }
                }
            }
            if (seeded.size > 1) {
                Arrays.sort(seeded.values, 0, seeded.size);
            }
        }
        question.seeded = seeded.toArray();
        Answer answer;
        synchronized (answers) {
            answer = answers.get(question);
        }
        if (answer == null) {
            answer = new Answer(question, cheapest(question, null, cancelled));
            synchronized (answers) {
                answers.put(question, answer);
            }
        }
        return answer;
    }

    private void addStart(float[] start, ItemKey key, float weight) {
        int node = find(key);
        if (!key.hasTag() || !ToolLogic.precious(null, key.getTag())) {
            // What no recipe names exactly can still pay a slot that asks for less.
            if (node < 0) {
                node = find(key.getItem(), key.getDamage());
            }
            if (node < 0) {
                node = find(key.getItem(), OreDictionary.WILDCARD_VALUE);
            }
        } else if (node < 0) {
            return;
        }
        if (node >= 0 && (start[node] == 0.0F || weight < start[node])) {
            start[node] = weight;
        }
        int use = find(useNodes, key.getItem(), key.getDamage());
        if (use < 0) {
            use = find(useNodes, key.getItem(), OreDictionary.WILDCARD_VALUE);
        }
        if (use >= 0 && ToolLogic.isToolStack(key.toStack(1))) {
            // A stored tool is always used first; what its wear is worth does not matter here.
            start[use] = Float.MIN_NORMAL;
        }
    }

    /** Tool placeholders whose concrete tool groups may be prepared with the recipe index. */
    List<ItemStack> toolPlaceholders() {
        return toolPlaceholders;
    }

    boolean needsToolPrewarm() {
        return !toolPrewarmed;
    }

    void markToolPrewarmed() {
        toolPrewarmed = true;
    }

    /** What the player is told when this item is missing; cached per graph. */
    MissingKind missingKind(RecipeSource source, ItemKey key) {
        if (key == null || key.getItem() == null) {
            return MissingKind.UNKNOWN;
        }
        MissingKind known = missingKinds.get(key);
        if (known != null) {
            return known;
        }
        MissingKind kind = source == null ? MissingKind.UNKNOWN : source.missingKind(key);
        if (kind == null) {
            kind = MissingKind.UNKNOWN;
        }
        MissingKind previous = missingKinds.putIfAbsent(key, kind);
        return previous == null ? kind : previous;
    }

    private synchronized float[] missingWeights(RecipeSource source) {
        if (missingWeights == null) {
            float[] weights = new float[nodeCount];
            for (Map.Entry<Item, Map<Integer, Integer>> item : nodes.entrySet()) {
                for (Map.Entry<Integer, Integer> entry : item.getValue()
                    .entrySet()) {
                    int damage = entry.getKey()
                        .intValue();
                    // An item of any damage is reported as the one with damage 0.
                    ItemKey key = ItemKey
                        .of(new ItemStack(item.getKey(), 1, damage == OreDictionary.WILDCARD_VALUE ? 0 : damage));
                    weights[entry.getValue()
                        .intValue()] = (float) (key == null ? MissingKind.UNKNOWN.weight
                            : missingKind(source, key).weightOf(key));
                }
            }
            for (Map.Entry<ItemKey, Integer> tagged : taggedNodes.entrySet()) {
                weights[tagged.getValue()
                    .intValue()] = weights[find(
                        tagged.getKey()
                            .getItem(),
                        tagged.getKey()
                            .getDamage())];
            }
            for (Map.Entry<Item, Map<Integer, Integer>> item : useNodes.entrySet()) {
                for (Map.Entry<Integer, Integer> entry : item.getValue()
                    .entrySet()) {
                    weights[entry.getValue()
                        .intValue()] = weights[nodes.get(item.getKey())
                            .get(entry.getKey())
                            .intValue()];
                }
            }
            for (Integer node : fluidNodes.values()) {
                weights[node.intValue()] = (float) (MissingKind.RAW.weight / MB_PER_PIECE);
            }
            missingWeights = weights;
        }
        return missingWeights;
    }

    /**
     * The least cost of one piece of every node, by the best recipes these machines can run; without
     * an entry in {@code missing} it is what the piece takes out of the stock, measured as part of the
     * stored amount, and infinite when it cannot be made at all. No real plan is cheaper, because this
     * does not count what is left over from a run, and a stored tool as free.
     *
     * <p>
     * With {@code missing} everything can be had: it costs its own weight there unless a recipe is
     * cheaper, and what is in stock costs next to nothing.
     */
    /**
     * Shortest number of recipe steps from the stock to every node, ignoring tool slots. A recipe
     * that needs a more processed item than it produces is taking an item apart again.
     */
    private int[] computeDepths(Question question) {
        int[] depth = new int[nodeCount];
        Arrays.fill(depth, Integer.MAX_VALUE);
        int[] remaining = new int[recipeCount];
        int[] recipeMax = new int[recipeCount];
        boolean[] enabled = new boolean[recipeCount];
        for (int r = 0; r < recipeCount; r++) {
            int machine = recipeMachine[r];
            enabled[r] = machine < 0 || question.voltage[machine] > 0L && question.voltage[machine] >= recipeEu[r];
            if (enabled[r]) {
                remaining[r] = 0;
            }
        }
        boolean[] slotCounted = new boolean[slotRecipe.length];
        for (int node = 0; node < nodeCount; node++) {
            for (int e = edgeStart[node]; e < edgeStart[node + 1]; e++) {
                if (edgeAmounts[e] == KEPT) {
                    continue;
                }
                int slot = edgeSlots[e];
                if (!slotCounted[slot]) {
                    slotCounted[slot] = true;
                    int r = slotRecipe[slot];
                    if (enabled[r]) {
                        remaining[r]++;
                    }
                }
            }
        }
        java.util.PriorityQueue<Long> heap = new java.util.PriorityQueue<Long>();
        for (int node = 0; node < nodeCount; node++) {
            if (question.start[node] > 0.0F) {
                depth[node] = 0;
                heap.add(Long.valueOf(node));
            }
        }
        for (int r = 0; r < recipeCount; r++) {
            if (enabled[r] && remaining[r] == 0) {
                int rd = 1;
                offerDepthOutputs(r, rd, depth, heap);
            }
        }
        boolean[] satisfied = new boolean[slotRecipe.length];
        while (!heap.isEmpty()) {
            long top = heap.poll()
                .longValue();
            int node = (int) top;
            int d = (int) (top >>> 32);
            if (depth[node] != d) {
                continue;
            }
            int wildcard = wildcardOf[node];
            if (wildcard >= 0 && d < depth[wildcard]) {
                depth[wildcard] = d;
                heap.add(Long.valueOf(((long) d << 32) | (wildcard & 0xffffffffL)));
            }
            for (int e = edgeStart[node]; e < edgeStart[node + 1]; e++) {
                if (edgeAmounts[e] == KEPT) {
                    continue;
                }
                int slot = edgeSlots[e];
                if (satisfied[slot]) {
                    continue;
                }
                satisfied[slot] = true;
                int r = slotRecipe[slot];
                if (!enabled[r]) {
                    continue;
                }
                if (d > recipeMax[r]) {
                    recipeMax[r] = d;
                }
                if (--remaining[r] == 0) {
                    offerDepthOutputs(r, recipeMax[r] + 1, depth, heap);
                }
            }
        }
        return depth;
    }

    private void offerDepthOutputs(int recipe, int depthValue, int[] depth, java.util.PriorityQueue<Long> heap) {
        for (int o = outputStart[recipe]; o < outputStart[recipe + 1]; o++) {
            int out = outputNodes[o];
            if (depthValue < depth[out]) {
                depth[out] = depthValue;
                heap.add(Long.valueOf(((long) depthValue << 32) | (out & 0xffffffffL)));
            }
        }
        int use = useOutput[recipe];
        if (use >= 0 && depthValue < depth[use]) {
            depth[use] = depthValue;
            heap.add(Long.valueOf(((long) depthValue << 32) | (use & 0xffffffffL)));
        }
    }

    private float[] cheapest(Question question, float[] missing, BooleanSupplier cancelled) {
        float[] cost = new float[nodeCount];
        Arrays.fill(cost, Float.POSITIVE_INFINITY);
        int[] left = slotsPerRecipe.clone();
        double[] sum = new double[recipeCount];
        double[] paid = new double[slotRecipe.length];
        Arrays.fill(paid, Double.POSITIVE_INFINITY);
        byte[] visits = new byte[nodeCount];
        boolean[] made = new boolean[nodeCount];
        double run = missing == null ? 0.0D : RUN_WEIGHT;
        Heap heap = new Heap(nodeCount);
        for (int r : question.seeded) {
            paid[seedSlot[r]] = 0.0D;
            left[r]--;
        }
        for (int r = 0; r < recipeCount; r++) {
            int machine = recipeMachine[r];
            if (machine >= 0) {
                if (question.voltage[machine] <= 0L || question.voltage[machine] < recipeEu[r]) {
                    left[r] = Integer.MAX_VALUE;
                    continue;
                }
                if (circuitSlot[r] >= 0 && question.freeCircuit[machine]) {
                    paid[circuitSlot[r]] = 0.0D;
                    left[r]--;
                }
            }
            made[outputNodes[outputStart[r]]] = true;
            if (useOutput[r] >= 0) {
                made[useOutput[r]] = true;
            }
            if (left[r] == 0) {
                offerOutputs(heap, cost, r, run, missing == null);
            }
        }
        for (int node = 0; node < nodeCount; node++) {
            if (question.start[node] > 0.0F) {
                offer(heap, cost, node, missing == null ? question.start[node] : missing[node] * IN_STOCK);
            }
            if (missing != null) {
                // What can be made here is lacking itself only when its recipes lead back to it.
                boolean raw = missing[node] < (float) MissingKind.MADE_ELSEWHERE.weight;
                offer(heap, cost, node, made[node] && !raw ? LOOP_WEIGHT : missing[node]);
            }
        }
        for (int steps = 0; heap.size > 0; steps++) {
            if (cancelled != null && (steps & 2047) == 0 && cancelled.getAsBoolean()) {
                throw new CancellationException("order plan cancelled");
            }
            float weight = heap.weight();
            int node = heap.poll();
            if (weight > cost[node] || visits[node] >= MAX_VISITS) {
                continue;
            }
            visits[node]++;
            if (wildcardOf[node] >= 0) {
                offer(heap, cost, wildcardOf[node], weight);
            }
            for (int e = edgeStart[node]; e < edgeStart[node + 1]; e++) {
                int slot = edgeSlots[e];
                int recipe = slotRecipe[slot];
                if (left[recipe] == Integer.MAX_VALUE) {
                    continue;
                }
                double price = edgeAmounts[e] != KEPT ? (double) weight * edgeAmounts[e]
                    : missing == null ? 0.0D : weight;
                if (paid[slot] == Double.POSITIVE_INFINITY) {
                    left[recipe]--;
                    sum[recipe] += price;
                } else if (price < paid[slot]) {
                    sum[recipe] += price - paid[slot];
                } else {
                    continue;
                }
                paid[slot] = price;
                if (left[recipe] == 0) {
                    offerOutputs(heap, cost, recipe, sum[recipe] + run, missing == null);
                }
            }
        }
        return cost;
    }

    private void offerOutputs(Heap heap, float[] cost, int recipe, double weight, boolean extras) {
        int first = outputStart[recipe];
        double primary = Math.max(1.0D, (double) gain[recipe]);
        float piece = (float) (Math.max(0.0D, weight) / primary);
        offer(heap, cost, outputNodes[first], piece);
        if (useOutput[recipe] >= 0) {
            // A tool that is missing is missing as a whole.
            offer(heap, cost, useOutput[recipe], extras ? piece / toolLife[recipe] : piece);
        }
        if (extras) {
            // Nobody runs a recipe for what comes out beside its result, but later steps can use it.
            for (int i = first + 1; i < outputStart[recipe + 1]; i++) {
                double amount = i < outputAmounts.length ? Math.max(1.0D, (double) outputAmounts[i]) : 1.0D;
                offer(heap, cost, outputNodes[i], (float) (Math.max(0.0D, weight) / amount));
            }
        }
    }

    private static void offer(Heap heap, float[] cost, int node, float weight) {
        if (cost[node] == Float.POSITIVE_INFINITY || weight < cost[node] * 0.9999F) {
            cost[node] = weight;
            heap.add(weight, node);
        }
    }

    /** What the asked network can reach and what it lacks for the rest. */
    final class Answer implements ReachabilitySource.Reachable {

        private final Question question;
        private final float[] costs;
        private final Map<Object, Object> shared = new ConcurrentHashMap<Object, Object>();
        private float[] gaps;
        private int[] depths;

        Answer(Question question, float[] costs) {
            this.question = question;
            this.costs = costs;
        }

        /** Work of the planner that depends on this stock, environment and the recipes only. */
        Map<Object, Object> shared() {
            return shared;
        }

        /** Least part of the stock that one piece takes, or infinite; see {@link #cheapest}. */
        double cost(ItemStack template) {
            int node = find(template);
            if (wearsInDamage.contains(ItemKey.lookup(template))) {
                node = find(template.getItem(), OreDictionary.WILDCARD_VALUE);
            }
            return node < 0 ? Double.POSITIVE_INFINITY : costs[node];
        }

        /** Least part of the stock that one piece takes, without copying the template's NBT. */
        double cost(ItemKey key) {
            int node = find(key);
            if (wearsInDamage.contains(key)) {
                node = find(key.getItem(), OreDictionary.WILDCARD_VALUE);
            }
            return node < 0 ? Double.POSITIVE_INFINITY : costs[node];
        }

        /** Least part of the stock that one use of the tool takes, or infinite. */
        double useCost(ItemStack tool) {
            int use = find(useNodes, tool.getItem(), tool.getItemDamage());
            double cost = use < 0 ? Double.POSITIVE_INFINITY : costs[use];
            if (wearsInDamage.contains(ItemKey.lookup(tool))) {
                cost = Math.min(cost, costs[find(useNodes, tool.getItem(), OreDictionary.WILDCARD_VALUE)]);
            }
            return cost;
        }

        /** Weight of what is missing for one piece; see {@link MissingKind}. */
        double gap(ItemStack template, RecipeSource source, BooleanSupplier cancelled) {
            int node = find(template);
            if (node < 0) {
                ItemKey key = ItemKey.of(template);
                return missingKind(source, key).weightOf(key);
            }
            return gaps(source, cancelled)[node];
        }

        /** Weight of what is missing for one mB. */
        double gap(FluidKey fluid, RecipeSource source, BooleanSupplier cancelled) {
            Integer node = fluidNodes.get(fluid);
            return node == null ? MissingKind.RAW.weight / MB_PER_PIECE : gaps(source, cancelled)[node.intValue()];
        }

        private synchronized float[] gaps(RecipeSource source, BooleanSupplier cancelled) {
            if (gaps == null) {
                gaps = cheapest(question, missingWeights(source), cancelled);
            }
            return gaps;
        }

        private synchronized int[] depths() {
            if (depths == null) {
                depths = computeDepths(question);
            }
            return depths;
        }

        /** Shortest number of recipe steps from the current stock; MAX for what no way reaches. */
        int depth(ItemKey key) {
            if (key == null || key.getItem() == null) {
                return Integer.MAX_VALUE;
            }
            int node = find(key);
            if (node < 0) {
                return Integer.MAX_VALUE;
            }
            return depths()[node];
        }

        int depth(ItemStack template) {
            if (template == null || template.getItem() == null) {
                return Integer.MAX_VALUE;
            }
            int node = find(template);
            if (node < 0) {
                ItemKey key = ItemKey.of(template);
                return key == null ? Integer.MAX_VALUE : depth(key);
            }
            return depths()[node];
        }

        @Override
        public boolean contains(ItemKey key) {
            return key != null && key.getItem() != null && has(find(key));
        }

        @Override
        public boolean containsTemplate(ItemStack template) {
            if (template == null || template.getItem() == null) {
                return false;
            }
            return has(find(template)) || wearsInDamage.contains(ItemKey.lookup(template))
                && has(find(template.getItem(), OreDictionary.WILDCARD_VALUE));
        }

        /** True when any recipe or stock in this graph can lead to the fluid at all. */
        boolean canMakeFluid(FluidKey fluid) {
            Integer node = fluid == null ? null : fluidNodes.get(fluid);
            return node != null && costs[node.intValue()] < Float.POSITIVE_INFINITY;
        }

        @Override
        public boolean containsFluid(FluidKey fluid) {
            Integer node = fluid == null ? null : fluidNodes.get(fluid);
            if (node == null) {
                return false;
            }
            int id = node.intValue();
            boolean source = primaryFluid[id] || question.start != null && question.start[id] > 0.0F;
            return source && costs[id] < Float.POSITIVE_INFINITY;
        }

        private boolean has(int node) {
            return node >= 0 && costs[node] < Float.POSITIVE_INFINITY;
        }
    }

    /** Smallest weight first; an entry is the bits of the weight above the number of the node. */
    private static final class Heap {

        private final long[] values;
        private final int[] positions;
        int size;

        Heap(int count) {
            this.values = new long[Math.max(1, count)];
            this.positions = new int[Math.max(1, count)];
            Arrays.fill(this.positions, -1);
        }

        private static long packed(float weight, int node) {
            return (long) Float.floatToIntBits(weight) << 32 | (node & 0xffffffffL);
        }

        void add(float weight, int node) {
            long value = packed(weight, node);
            int at = positions[node];
            if (at >= 0) {
                siftUp(at, value);
                return;
            }
            at = size++;
            siftUp(at, value);
        }

        private void siftUp(int at, long value) {
            while (at > 0) {
                int parent = at - 1 >> 1;
                long above = values[parent];
                if (above <= value) {
                    break;
                }
                values[at] = above;
                positions[(int) above] = at;
                at = parent;
            }
            values[at] = value;
            positions[(int) value] = at;
        }

        float weight() {
            return Float.intBitsToFloat((int) (values[0] >> 32));
        }

        int poll() {
            long top = values[0];
            int node = (int) top;
            positions[node] = -1;
            long last = values[--size];
            if (size > 0) {
                int at = 0;
                while (at * 2 + 1 < size) {
                    int child = at * 2 + 1;
                    int right = child + 1;
                    if (right < size && values[right] < values[child]) {
                        child = right;
                    }
                    long below = values[child];
                    if (below >= last) {
                        break;
                    }
                    values[at] = below;
                    positions[(int) below] = at;
                    at = child;
                }
                values[at] = last;
                positions[(int) last] = at;
            }
            return node;
        }
    }

    /** One question to the graph, to recognise it when it is asked again. */
    private static final class Question {

        long[] voltage;
        boolean[] freeCircuit;
        /** Cost of one piece from the stock for every node, 0 when it has none. */
        float[] start;
        int[] seeded;

        @Override
        public int hashCode() {
            return 31 * (31 * (31 * Arrays.hashCode(voltage) + Arrays.hashCode(freeCircuit)) + Arrays.hashCode(start))
                + Arrays.hashCode(seeded);
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof Question)) {
                return false;
            }
            Question that = (Question) other;
            return Arrays.equals(voltage, that.voltage) && Arrays.equals(freeCircuit, that.freeCircuit)
                && Arrays.equals(start, that.start)
                && Arrays.equals(seeded, that.seeded);
        }
    }

    private static final class Ints {

        int[] values = new int[64];
        int size;

        void add(int value) {
            if (size == values.length) {
                values = Arrays.copyOf(values, size * 2);
            }
            values[size++] = value;
        }

        int[] toArray() {
            return Arrays.copyOf(values, size);
        }
    }
}
