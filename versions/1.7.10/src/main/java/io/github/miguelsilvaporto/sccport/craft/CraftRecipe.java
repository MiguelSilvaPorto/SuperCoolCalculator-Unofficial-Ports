package io.github.miguelsilvaporto.sccport.craft;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Immutable recipe: one output count, ingredient slots and leftovers. A recipe is either a
 * crafting-table recipe or a machine recipe ({@code machineType}, plus kept tools that are
 * never consumed). Adapted from SCC 1.7.3 {@code CustomRecipe}/{@code CraftStep}.
 */
public final class CraftRecipe {

    private final ItemStack output;
    private final List<Ingredient> ingredients;
    private final List<Ingredient> tools;
    private final List<ItemStack> leftovers;
    private final String machineType;
    private final Map<FluidKey, Long> fluidInputs;
    private final Map<FluidKey, Long> fluidOutputs;
    private final String id;
    private final ItemStack circuit;
    private final ItemStack specialItem;
    private final boolean circuitFree;
    private final int gtEut;
    private final int gtDuration;
    private final Map<ItemKey, Long> byproducts;
    private final Map<FluidKey, Long> chanceFluidOutputs;
    /** Per-recipe flow options (custom recipes); default NONE for every other recipe. */
    private RecipeFlow flow = RecipeFlow.NONE;

    private CraftRecipe(ItemStack output, List<Ingredient> ingredients) {
        this(output, ingredients, null, null, null, null, null, null, null, null, false, -1, -1);
    }

    private CraftRecipe(ItemStack output, List<Ingredient> ingredients, List<ItemStack> storedLeftovers) {
        this(output, ingredients, storedLeftovers, null, null, null, null, null, null, null, false, -1, -1);
    }

    private CraftRecipe(ItemStack output, List<Ingredient> ingredients, List<ItemStack> storedLeftovers,
        String machineType, List<Ingredient> tools, Map<FluidKey, Long> fluidInputs) {
        this(
            output,
            ingredients,
            storedLeftovers,
            machineType,
            tools,
            fluidInputs,
            null,
            null,
            null,
            null,
            false,
            -1,
            -1);
    }

    private CraftRecipe(ItemStack output, List<Ingredient> ingredients, List<ItemStack> storedLeftovers,
        String machineType, List<Ingredient> tools, Map<FluidKey, Long> fluidInputs, Map<FluidKey, Long> fluidOutputs) {
        this(
            output,
            ingredients,
            storedLeftovers,
            machineType,
            tools,
            fluidInputs,
            fluidOutputs,
            null,
            null,
            null,
            false,
            -1,
            -1);
    }

    private CraftRecipe(ItemStack output, List<Ingredient> ingredients, List<ItemStack> storedLeftovers,
        String machineType, List<Ingredient> tools, Map<FluidKey, Long> fluidInputs, Map<FluidKey, Long> fluidOutputs,
        String explicitId) {
        this(
            output,
            ingredients,
            storedLeftovers,
            machineType,
            tools,
            fluidInputs,
            fluidOutputs,
            explicitId,
            null,
            null,
            false,
            -1,
            -1);
    }

    private CraftRecipe(ItemStack output, List<Ingredient> ingredients, List<ItemStack> storedLeftovers,
        String machineType, List<Ingredient> tools, Map<FluidKey, Long> fluidInputs, Map<FluidKey, Long> fluidOutputs,
        ItemStack circuit, ItemStack specialItem, boolean circuitFree, int gtEut, int gtDuration) {
        this(
            output,
            ingredients,
            storedLeftovers,
            machineType,
            tools,
            fluidInputs,
            fluidOutputs,
            null,
            circuit,
            specialItem,
            circuitFree,
            gtEut,
            gtDuration);
    }

    private CraftRecipe(ItemStack output, List<Ingredient> ingredients, List<ItemStack> storedLeftovers,
        String machineType, List<Ingredient> tools, Map<FluidKey, Long> fluidInputs, Map<FluidKey, Long> fluidOutputs,
        String explicitId, ItemStack circuit, ItemStack specialItem, boolean circuitFree, int gtEut, int gtDuration) {
        this(
            output,
            ingredients,
            storedLeftovers,
            machineType,
            tools,
            fluidInputs,
            fluidOutputs,
            explicitId,
            circuit,
            specialItem,
            circuitFree,
            gtEut,
            gtDuration,
            null,
            null);
    }

    private CraftRecipe(ItemStack output, List<Ingredient> ingredients, List<ItemStack> storedLeftovers,
        String machineType, List<Ingredient> tools, Map<FluidKey, Long> fluidInputs, Map<FluidKey, Long> fluidOutputs,
        String explicitId, ItemStack circuit, ItemStack specialItem, boolean circuitFree, int gtEut, int gtDuration,
        Map<ItemKey, Long> byproducts, Map<FluidKey, Long> chanceFluidOutputs) {
        if (!ToolLogic.isValid(output)) {
            throw new IllegalArgumentException("recipe output must be a non-empty item stack");
        }
        Map<FluidKey, Long> fluidCopy = new LinkedHashMap<FluidKey, Long>();
        if (fluidInputs != null) {
            for (Map.Entry<FluidKey, Long> entry : fluidInputs.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null
                    || entry.getValue()
                        .longValue() <= 0L) {
                    continue;
                }
                fluidCopy.put(
                    entry.getKey(),
                    Long.valueOf(
                        entry.getValue()
                            .longValue()));
            }
        }
        if ((ingredients == null || ingredients.isEmpty()) && fluidCopy.isEmpty()) {
            throw new IllegalArgumentException("recipe needs at least one ingredient");
        }
        List<Ingredient> ingredientCopies = new ArrayList<Ingredient>();
        if (ingredients != null) {
            for (Ingredient ingredient : ingredients) {
                if (ingredient == null) {
                    throw new IllegalArgumentException("recipe ingredient must not be null");
                }
                ingredientCopies.add(ingredient);
            }
        }
        List<Ingredient> toolCopies = new ArrayList<Ingredient>();
        if (tools != null) {
            for (Ingredient tool : tools) {
                if (tool == null) {
                    throw new IllegalArgumentException("recipe tool must not be null");
                }
                toolCopies.add(tool);
            }
        }
        this.output = output.copy();
        this.ingredients = Collections.unmodifiableList(ingredientCopies);
        this.tools = Collections.unmodifiableList(toolCopies);
        this.fluidInputs = Collections.unmodifiableMap(fluidCopy);
        Map<FluidKey, Long> fluidOutputCopy = new LinkedHashMap<FluidKey, Long>();
        if (fluidOutputs != null) {
            for (Map.Entry<FluidKey, Long> entry : fluidOutputs.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null
                    || entry.getValue()
                        .longValue() <= 0L) {
                    continue;
                }
                fluidOutputCopy.put(
                    entry.getKey(),
                    Long.valueOf(
                        entry.getValue()
                            .longValue()));
            }
        }
        this.fluidOutputs = Collections.unmodifiableMap(fluidOutputCopy);
        this.circuit = circuit == null ? null : circuit.copy();
        this.specialItem = specialItem == null ? null : specialItem.copy();
        this.circuitFree = circuitFree;
        this.gtEut = gtEut;
        this.gtDuration = gtDuration;
        this.byproducts = byproducts == null || byproducts.isEmpty() ? Collections.<ItemKey, Long>emptyMap()
            : Collections.unmodifiableMap(new LinkedHashMap<ItemKey, Long>(byproducts));
        this.chanceFluidOutputs = chanceFluidOutputs == null || chanceFluidOutputs.isEmpty()
            ? Collections.<FluidKey, Long>emptyMap()
            : Collections.unmodifiableMap(new LinkedHashMap<FluidKey, Long>(chanceFluidOutputs));
        this.machineType = machineType == null || machineType.trim()
            .isEmpty() ? null : machineType.trim();
        if (storedLeftovers == null) {
            this.leftovers = Collections.unmodifiableList(findLeftovers(ingredientCopies));
        } else {
            List<ItemStack> copies = new ArrayList<ItemStack>(storedLeftovers.size());
            for (ItemStack stack : storedLeftovers) {
                if (!ToolLogic.isValid(stack)) {
                    throw new IllegalArgumentException("leftover must be a non-empty item stack");
                }
                copies.add(stack.copy());
            }
            this.leftovers = Collections.unmodifiableList(copies);
        }
        String normalized = RecipeIdentity.normalizeId(explicitId);
        this.id = normalized != null ? normalized : RecipeIdentity.contentId(this);
    }

    /** Stable recipe identity: explicit content fingerprint or a hash of the canonical content. */
    public String getId() {
        return id;
    }

    /** Rebuilds a cached recipe without recomputing its leftovers again. */
    static CraftRecipe restore(ItemStack output, List<Ingredient> ingredients, List<ItemStack> leftovers) {
        return restore(output, ingredients, leftovers, null);
    }

    static CraftRecipe restore(ItemStack output, List<Ingredient> ingredients, List<ItemStack> leftovers, String id) {
        return new CraftRecipe(
            output,
            ingredients,
            leftovers == null ? Collections.<ItemStack>emptyList() : leftovers,
            null,
            null,
            null,
            null,
            id);
    }

    static CraftRecipe restoreMachine(ItemStack output, List<Ingredient> ingredients, List<ItemStack> leftovers,
        String machineType, List<Ingredient> tools, Map<FluidKey, Long> fluidInputs) {
        return restoreMachine(output, ingredients, leftovers, machineType, tools, fluidInputs, null, null);
    }

    static CraftRecipe restoreMachine(ItemStack output, List<Ingredient> ingredients, List<ItemStack> leftovers,
        String machineType, List<Ingredient> tools, Map<FluidKey, Long> fluidInputs, Map<FluidKey, Long> fluidOutputs) {
        return restoreMachine(output, ingredients, leftovers, machineType, tools, fluidInputs, fluidOutputs, null);
    }

    static CraftRecipe restoreMachine(ItemStack output, List<Ingredient> ingredients, List<ItemStack> leftovers,
        String machineType, List<Ingredient> tools, Map<FluidKey, Long> fluidInputs, Map<FluidKey, Long> fluidOutputs,
        String id) {
        return new CraftRecipe(
            output,
            ingredients,
            leftovers == null ? Collections.<ItemStack>emptyList() : leftovers,
            machineType,
            tools,
            fluidInputs,
            fluidOutputs,
            id);
    }

    static CraftRecipe restoreMachine(ItemStack output, List<Ingredient> ingredients, List<ItemStack> leftovers,
        String machineType, List<Ingredient> tools, Map<FluidKey, Long> fluidInputs, Map<FluidKey, Long> fluidOutputs,
        ItemStack circuit, ItemStack specialItem, boolean circuitFree, int gtEut, int gtDuration) {
        return new CraftRecipe(
            output,
            ingredients,
            leftovers == null ? Collections.<ItemStack>emptyList() : leftovers,
            machineType,
            tools,
            fluidInputs,
            fluidOutputs,
            circuit,
            specialItem,
            circuitFree,
            gtEut,
            gtDuration);
    }

    static CraftRecipe restoreMachine(ItemStack output, List<Ingredient> ingredients, List<ItemStack> leftovers,
        String machineType, List<Ingredient> tools, Map<FluidKey, Long> fluidInputs, Map<FluidKey, Long> fluidOutputs,
        String explicitId, ItemStack circuit, ItemStack specialItem, boolean circuitFree, int gtEut, int gtDuration) {
        return new CraftRecipe(
            output,
            ingredients,
            leftovers == null ? Collections.<ItemStack>emptyList() : leftovers,
            machineType,
            tools,
            fluidInputs,
            fluidOutputs,
            explicitId,
            circuit,
            specialItem,
            circuitFree,
            gtEut,
            gtDuration);
    }

    public static CraftRecipe of(ItemStack output, Ingredient... ingredients) {
        return new CraftRecipe(output, Arrays.asList(ingredients));
    }

    public static CraftRecipe of(ItemStack output, List<Ingredient> ingredients) {
        return new CraftRecipe(output, ingredients);
    }

    /** Recipe with an explicit stable identity (used for confirmed table recipes and cache reuse). */
    public static CraftRecipe of(ItemStack output, List<Ingredient> ingredients, String id) {
        return new CraftRecipe(output, ingredients, null, null, null, null, null, id);
    }

    /** Machine recipe (furnace, Inscriber, GT or taught machine) with kept tools. */
    public static CraftRecipe machine(ItemStack output, String machineType, List<Ingredient> tools,
        List<Ingredient> ingredients) {
        return machine(output, machineType, tools, ingredients, null);
    }

    /** Machine recipe with fluid ingredients consumed once per run. */
    public static CraftRecipe machine(ItemStack output, String machineType, List<Ingredient> tools,
        List<Ingredient> ingredients, Map<FluidKey, Long> fluidInputs) {
        return machine(output, machineType, tools, ingredients, fluidInputs, null);
    }

    /** Machine recipe with consumed fluid inputs and expected fluid outputs. */
    public static CraftRecipe machine(ItemStack output, String machineType, List<Ingredient> tools,
        List<Ingredient> ingredients, Map<FluidKey, Long> fluidInputs, Map<FluidKey, Long> fluidOutputs) {
        return machine(output, machineType, tools, ingredients, fluidInputs, fluidOutputs, null, null, false, -1, -1);
    }

    /** Machine recipe carrying the GregTech circuit, special slot item and recipe metadata. */
    public static CraftRecipe machine(ItemStack output, String machineType, List<Ingredient> tools,
        List<Ingredient> ingredients, Map<FluidKey, Long> fluidInputs, Map<FluidKey, Long> fluidOutputs,
        ItemStack circuit, ItemStack specialItem, boolean circuitFree, int gtEut, int gtDuration) {
        if (machineType == null || machineType.trim()
            .isEmpty()) {
            throw new IllegalArgumentException("machine type");
        }
        return new CraftRecipe(
            output,
            ingredients,
            null,
            machineType,
            tools,
            fluidInputs,
            fluidOutputs,
            circuit,
            specialItem,
            circuitFree,
            gtEut,
            gtDuration);
    }

    private static List<ItemStack> findLeftovers(List<Ingredient> ingredients) {
        Map<ItemKey, Long> counts = new LinkedHashMap<ItemKey, Long>();
        for (Ingredient ingredient : ingredients) {
            Set<ItemKey> seenInSlot = new LinkedHashSet<ItemKey>();
            for (ItemStack accepted : ingredient.getAccepted()) {
                FluidContainerInfo fluidInfo = FluidContainerInfo.of(accepted);
                ItemStack remainder;
                if (fluidInfo != null) {
                    if (!fluidInfo.recipeReturnsEmpty() || fluidInfo.getEmptyContainer() == null) {
                        continue;
                    }
                    remainder = fluidInfo.getEmptyContainer();
                } else {
                    if (ToolLogic.isToolStack(accepted)) {
                        continue;
                    }
                    remainder = ToolLogic.containerItem(accepted);
                }
                if (remainder == null) {
                    continue;
                }
                ItemKey key = ItemKey.of(remainder);
                if (key == null || !seenInSlot.add(key)) {
                    continue;
                }
                Long current = counts.get(key);
                counts.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + 1L));
            }
        }
        List<ItemStack> result = new ArrayList<ItemStack>(counts.size());
        for (Map.Entry<ItemKey, Long> entry : counts.entrySet()) {
            long count = entry.getValue()
                .longValue();
            while (count > 0) {
                int chunk = (int) Math.min(count, Integer.MAX_VALUE);
                result.add(
                    entry.getKey()
                        .toStack(chunk));
                count -= chunk;
            }
        }
        return result;
    }

    /**
     * The same recipe, also naming what else the machine may leave in its output: the most of each per run. The
     * planner never promises these; the machine step needs them to empty the output instead of calling them foreign.
     */
    public CraftRecipe withByproducts(Map<ItemKey, Long> items, Map<FluidKey, Long> chanceFluids) {
        CraftRecipe copy = new CraftRecipe(
            output,
            ingredients,
            leftovers,
            machineType,
            tools,
            fluidInputs,
            fluidOutputs,
            id,
            circuit,
            specialItem,
            circuitFree,
            gtEut,
            gtDuration,
            items,
            chanceFluids);
        copy.flow = flow;
        return copy;
    }

    /** The same recipe carrying per-recipe flow options (custom recipes). */
    public CraftRecipe withFlow(RecipeFlow other) {
        if (other == null || other.equals(flow)) {
            return this;
        }
        CraftRecipe copy = new CraftRecipe(
            output,
            ingredients,
            leftovers,
            machineType,
            tools,
            fluidInputs,
            fluidOutputs,
            id,
            circuit,
            specialItem,
            circuitFree,
            gtEut,
            gtDuration,
            byproducts,
            chanceFluidOutputs);
        copy.flow = other;
        return copy;
    }

    /** Flow options of this recipe; never null. */
    public RecipeFlow getFlow() {
        return flow;
    }

    /** Most of every other item one run may leave in the machine's output; never promised. */
    public Map<ItemKey, Long> getByproducts() {
        return byproducts;
    }

    /** Most of every fluid one run may produce by chance; never promised. */
    public Map<FluidKey, Long> getChanceFluidOutputs() {
        return chanceFluidOutputs;
    }

    /** Returns a fresh copy of the output stack, including its count. */
    public ItemStack getOutput() {
        return output.copy();
    }

    public ItemKey getOutputKey() {
        return ItemKey.of(output);
    }

    public int getOutputCount() {
        return output.stackSize;
    }

    public List<Ingredient> getIngredients() {
        return ingredients;
    }

    /** Fluid ingredients consumed per run (empty for table recipes). */
    public Map<FluidKey, Long> getFluidInputs() {
        return fluidInputs;
    }

    /** Fluid outputs produced per run, collected when present (empty for table recipes). */
    public Map<FluidKey, Long> getFluidOutputs() {
        return fluidOutputs;
    }

    /** Machine type of a machine recipe ({@link #isMachineRecipe()}); null for table recipes. */
    public String getMachineType() {
        return machineType;
    }

    public boolean isMachineRecipe() {
        return machineType != null;
    }

    /** Tools kept by the machine: required once, never consumed, not counted as ingredients. */
    public List<Ingredient> getTools() {
        return tools;
    }

    /** GregTech recipe circuit as a real item stack, or null when the recipe needs none. */
    public ItemStack getCircuit() {
        return circuit == null ? null : circuit.copy();
    }

    /** True when a selectable GregTech circuit slot can set this circuit for free. */
    public boolean isCircuitFree() {
        return circuitFree;
    }

    /** Special-slot item (mould, lens, ...), or null. */
    public ItemStack getSpecialItem() {
        return specialItem == null ? null : specialItem.copy();
    }

    /** GregTech recipe EU/t, or -1 when not known. */
    public int getGtEut() {
        return gtEut;
    }

    /** GregTech recipe duration, or -1 when not known. */
    public int getGtDuration() {
        return gtDuration;
    }

    /** True when a consumed ingredient can only be the output item itself (rule 7). */
    public boolean isSelfConsuming() {
        return selfConsumedPerRun() > 0L;
    }

    /** Own-output items consumed per run: one for each slot that takes nothing else. */
    public long selfConsumedPerRun() {
        ItemKey key = ItemKey.of(output);
        if (key == null) {
            return 0L;
        }
        long count = 0L;
        for (Ingredient ingredient : ingredients) {
            if (ingredient.takesOnly(key)) {
                count++;
            }
        }
        return count;
    }

    /** New items per run after feeding own output back in; normal recipes gain the full output. */
    public long netGainPerRun() {
        return (long) output.stackSize - selfConsumedPerRun();
    }

    /** Returns copies of the static non-tool leftovers, such as empty buckets, one per craft. */
    public List<ItemStack> getLeftovers() {
        List<ItemStack> copies = new ArrayList<ItemStack>(leftovers.size());
        for (ItemStack stack : leftovers) {
            copies.add(stack.copy());
        }
        return copies;
    }
}
