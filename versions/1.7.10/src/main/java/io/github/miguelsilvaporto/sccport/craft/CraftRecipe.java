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
    private final ItemKey outputKey;
    private final List<Ingredient> ingredients;
    private final List<Ingredient> tools;
    private final List<Ingredient> ingredientsPublic;
    private final List<Ingredient> toolsPublic;
    private final List<ItemStack> leftovers;
    private volatile long selfPerRunCache = -1L;
    /** Machine type of "the ME network builds it"; only these recipes name no ingredient, AE2 knows them. */
    public static final String AE2_TYPE = "scc:ae2";

    private final String machineType;
    private final Map<FluidKey, Long> fluidInputs;
    private final Map<FluidKey, Long> fluidOutputs;
    private final int gtEut;
    private final int gtDuration;
    private final List<ItemOutput> extraOutputs;
    private final List<FluidOutput> fluidOutputChances;
    private volatile String id;
    private final ItemStack circuit;
    private final ItemStack specialItem;
    private final boolean circuitFree;
    /** Per-recipe flow options (custom recipes); NONE for every other recipe. */
    private RecipeFlow flow = RecipeFlow.NONE;

    /** One item result of a machine recipe with its chance in ten-thousandths (10000 = always). */
    public static final class ItemOutput {

        private final ItemKey item;
        private final int count;
        private final int chance;

        public ItemOutput(ItemKey item, int count, int chance) {
            if (item == null || item.getItem() == null) {
                throw new IllegalArgumentException("output item");
            }
            if (count <= 0) {
                throw new IllegalArgumentException("output count");
            }
            if (chance < 0 || chance > 10000) {
                throw new IllegalArgumentException("output chance");
            }
            this.item = item;
            this.count = count;
            this.chance = chance;
        }

        public ItemKey getItem() {
            return item;
        }

        public int getCount() {
            return count;
        }

        /** Chance per run, 0..10000 where 10000 is guaranteed. */
        public int getChance() {
            return chance;
        }
    }

    /** One fluid result of a machine recipe with its chance in ten-thousandths. */
    public static final class FluidOutput {

        private final FluidKey fluid;
        private final long amount;
        private final int chance;

        public FluidOutput(FluidKey fluid, long amount, int chance) {
            if (fluid == null || fluid.getFluid() == null) {
                throw new IllegalArgumentException("output fluid");
            }
            if (amount <= 0L) {
                throw new IllegalArgumentException("output fluid amount");
            }
            if (chance < 0 || chance > 10000) {
                throw new IllegalArgumentException("output fluid chance");
            }
            this.fluid = fluid;
            this.amount = amount;
            this.chance = chance;
        }

        public FluidKey getFluid() {
            return fluid;
        }

        public long getAmount() {
            return amount;
        }

        public int getChance() {
            return chance;
        }
    }

    private CraftRecipe(ItemStack output, List<Ingredient> ingredients) {
        this(output, ingredients, null, null, null, null, null, null, null, null, false, -1, -1, null, null);
    }

    private CraftRecipe(ItemStack output, List<Ingredient> ingredients, List<ItemStack> storedLeftovers) {
        this(output, ingredients, storedLeftovers, null, null, null, null, null, null, null, false, -1, -1, null, null);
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
            -1,
            null,
            null);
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
            -1,
            null,
            null);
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
            -1,
            null,
            null);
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
            gtDuration,
            null,
            null);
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
        int durationTicks, long euPerTick, List<ItemOutput> extraOutputs, List<FluidOutput> fluidOutputChances) {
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
            euPerTick > 0L ? (int) Math.min(Integer.MAX_VALUE, euPerTick) : -1,
            durationTicks > 0 ? durationTicks : -1,
            extraOutputs,
            fluidOutputChances);
    }

    private CraftRecipe(ItemStack output, List<Ingredient> ingredients, List<ItemStack> storedLeftovers,
        String machineType, List<Ingredient> tools, Map<FluidKey, Long> fluidInputs, Map<FluidKey, Long> fluidOutputs,
        int durationTicks, long euPerTick, List<ItemOutput> extraOutputs, List<FluidOutput> fluidOutputChances,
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
            euPerTick > 0L ? (int) Math.min(Integer.MAX_VALUE, euPerTick) : -1,
            durationTicks > 0 ? durationTicks : -1,
            extraOutputs,
            fluidOutputChances);
    }

    private CraftRecipe(ItemStack output, List<Ingredient> ingredients, List<ItemStack> storedLeftovers,
        String machineType, List<Ingredient> tools, Map<FluidKey, Long> fluidInputs, Map<FluidKey, Long> fluidOutputs,
        String explicitId, ItemStack circuit, ItemStack specialItem, boolean circuitFree, int gtEut, int gtDuration,
        List<ItemOutput> extraOutputs, List<FluidOutput> fluidOutputChances) {
        if (!ToolLogic.isValid(output) && !hasPositiveFluidOutput(fluidOutputs)) {
            throw new IllegalArgumentException("recipe output must be a non-empty item stack or fluid");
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
        if ((ingredients == null || ingredients.isEmpty()) && fluidCopy.isEmpty() && !AE2_TYPE.equals(machineType)) {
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
        this.output = output == null ? null : output.copy();
        this.outputKey = this.output == null ? null : ItemKey.of(this.output);
        this.ingredients = ingredientCopies;
        this.tools = toolCopies;
        this.ingredientsPublic = Collections.unmodifiableList(ingredientCopies);
        this.toolsPublic = Collections.unmodifiableList(toolCopies);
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
        this.gtEut = gtEut;
        this.gtDuration = gtDuration;
        this.circuit = circuit == null ? null : circuit.copy();
        this.specialItem = specialItem == null ? null : specialItem.copy();
        this.circuitFree = circuitFree;
        List<ItemOutput> extraCopies = new ArrayList<ItemOutput>();
        if (extraOutputs != null) {
            for (ItemOutput extra : extraOutputs) {
                if (extra != null && extra.chance > 0) {
                    extraCopies.add(extra);
                }
            }
        }
        this.extraOutputs = Collections.unmodifiableList(extraCopies);
        List<FluidOutput> fluidOutputCopies = new ArrayList<FluidOutput>();
        if (fluidOutputChances != null) {
            for (FluidOutput fluidResult : fluidOutputChances) {
                if (fluidResult != null && fluidResult.chance > 0) {
                    fluidOutputCopies.add(fluidResult);
                }
            }
        } else if (!fluidOutputCopy.isEmpty()) {
            for (Map.Entry<FluidKey, Long> entry : fluidOutputCopy.entrySet()) {
                fluidOutputCopies.add(
                    new FluidOutput(
                        entry.getKey(),
                        entry.getValue()
                            .longValue(),
                        10000));
            }
        } else if (fluidOutputs != null) {
            for (Map.Entry<FluidKey, Long> entry : fluidOutputs.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null
                    || entry.getValue()
                        .longValue() <= 0L) {
                    continue;
                }
                fluidOutputCopies.add(
                    new FluidOutput(
                        entry.getKey(),
                        entry.getValue()
                            .longValue(),
                        10000));
            }
        }
        this.fluidOutputChances = Collections.unmodifiableList(fluidOutputCopies);
        this.machineType = machineType == null || machineType.trim()
            .isEmpty() ? null : machineType.trim();
        if (storedLeftovers == null) {
            // GregTech machines consume their inputs and name every returned cell/bucket as an
            // output; applying an item's crafting-table container callback again would give a
            // second empty cell (or bucket) per machine run. Only crafting-table recipes return
            // container items from getContainerItem.
            this.leftovers = this.machineType == null ? Collections.unmodifiableList(findLeftovers(ingredientCopies))
                : Collections.<ItemStack>emptyList();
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
        this.id = RecipeIdentity.normalizeId(explicitId);
    }

    /** Stable recipe identity: explicit content fingerprint or a hash of the canonical content. */
    public String getId() {
        String current = id;
        if (current == null) {
            current = RecipeIdentity.contentId(this);
            id = current;
        }
        return current;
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
        return restoreMachine(output, ingredients, leftovers, machineType, tools, fluidInputs, null);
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

    static CraftRecipe restoreMachine(ItemStack output, List<Ingredient> ingredients, List<ItemStack> leftovers,
        String machineType, List<Ingredient> tools, Map<FluidKey, Long> fluidInputs, Map<FluidKey, Long> fluidOutputs,
        int durationTicks, long euPerTick, List<ItemOutput> extraOutputs, List<FluidOutput> fluidOutputChances) {
        return restoreMachine(
            output,
            ingredients,
            leftovers,
            machineType,
            tools,
            fluidInputs,
            fluidOutputs,
            durationTicks,
            euPerTick,
            extraOutputs,
            fluidOutputChances,
            null);
    }

    static CraftRecipe restoreMachine(ItemStack output, List<Ingredient> ingredients, List<ItemStack> leftovers,
        String machineType, List<Ingredient> tools, Map<FluidKey, Long> fluidInputs, Map<FluidKey, Long> fluidOutputs,
        int durationTicks, long euPerTick, List<ItemOutput> extraOutputs, List<FluidOutput> fluidOutputChances,
        String id) {
        return new CraftRecipe(
            output,
            ingredients,
            leftovers == null ? Collections.<ItemStack>emptyList() : leftovers,
            machineType,
            tools,
            fluidInputs,
            fluidOutputs,
            durationTicks,
            euPerTick,
            extraOutputs,
            fluidOutputChances,
            id);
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

    /** Machine recipe with duration, EU/t, secondary results and GregTech recipe metadata. */
    public static CraftRecipe machine(ItemStack output, String machineType, List<Ingredient> tools,
        List<Ingredient> ingredients, Map<FluidKey, Long> fluidInputs, Map<FluidKey, Long> fluidOutputs,
        ItemStack circuit, ItemStack specialItem, boolean circuitFree, int gtEut, int gtDuration,
        List<ItemOutput> extraOutputs, List<FluidOutput> fluidOutputChances) {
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
            null,
            circuit,
            specialItem,
            circuitFree,
            gtEut,
            gtDuration,
            extraOutputs,
            fluidOutputChances);
    }

    /** Machine recipe with duration, EU/t and secondary (possibly chance) results. */
    public static CraftRecipe machine(ItemStack output, String machineType, List<Ingredient> tools,
        List<Ingredient> ingredients, Map<FluidKey, Long> fluidInputs, Map<FluidKey, Long> fluidOutputs,
        int durationTicks, long euPerTick, List<ItemOutput> extraOutputs, List<FluidOutput> fluidOutputChances) {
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
            durationTicks,
            euPerTick,
            extraOutputs,
            fluidOutputChances);
    }

    private static List<ItemStack> findLeftovers(List<Ingredient> ingredients) {
        Map<ItemKey, Long> counts = new LinkedHashMap<ItemKey, Long>();
        for (Ingredient ingredient : ingredients) {
            Set<ItemKey> seenInSlot = new LinkedHashSet<ItemKey>();
            for (ItemStack accepted : ingredient.accepted()) {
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
            extraOutputs,
            fluidOutputChances);
        copy.flow = other;
        return copy;
    }

    /** Flow options of this recipe; never null. */
    public RecipeFlow getFlow() {
        return flow;
    }

    private static boolean hasPositiveFluidOutput(Map<FluidKey, Long> fluidOutputs) {
        if (fluidOutputs == null || fluidOutputs.isEmpty()) {
            return false;
        }
        for (Map.Entry<FluidKey, Long> entry : fluidOutputs.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null
                && entry.getValue()
                    .longValue() > 0L) {
                return true;
            }
        }
        return false;
    }

    /** True when the recipe gives an item; false for a recipe that only gives fluid. */
    public boolean hasItemOutput() {
        return output != null;
    }

    /** True when the recipe has no item output and is planned for its fluid output. */
    public boolean isFluidRecipe() {
        return output == null;
    }

    /** Returns a fresh copy of the output stack, including its count, or null for a fluid recipe. */
    public ItemStack getOutput() {
        return output == null ? null : output.copy();
    }

    /** Read-only view of the stored output stack for checks inside the planning package. */
    ItemStack outputView() {
        return output;
    }

    public ItemKey getOutputKey() {
        return outputKey;
    }

    public int getOutputCount() {
        return output == null ? 0 : output.stackSize;
    }

    /** First guaranteed fluid output, the main result of a fluid recipe, or null. */
    public FluidKey getFluidOutputKey() {
        return fluidOutputs.isEmpty() ? null
            : fluidOutputs.keySet()
                .iterator()
                .next();
    }

    /** Guaranteed amount of one fluid output per run (0 when the recipe gives none). */
    public long getFluidOutputAmount(FluidKey fluid) {
        Long amount = fluid == null ? null : fluidOutputs.get(fluid);
        return amount == null ? 0L : amount.longValue();
    }

    /** Guaranteed amount of the main fluid output per run (0 for an item recipe). */
    public long getFluidOutputCount() {
        FluidKey fluid = getFluidOutputKey();
        return fluid == null ? 0L : getFluidOutputAmount(fluid);
    }

    public List<Ingredient> getIngredients() {
        return ingredientsPublic;
    }

    /** Read-only ingredient list for trusted planner code; callers must not mutate it. */
    List<Ingredient> rawIngredients() {
        return ingredients;
    }

    /** Fluid ingredients consumed per run (empty for table recipes). */
    public Map<FluidKey, Long> getFluidInputs() {
        return fluidInputs;
    }

    public boolean hasFluidInputs() {
        return !fluidInputs.isEmpty();
    }

    public boolean hasFluidOutputs() {
        return !fluidOutputs.isEmpty();
    }

    public boolean hasTools() {
        return !tools.isEmpty();
    }

    public boolean hasChanceOutputs() {
        return !extraOutputs.isEmpty();
    }

    public boolean hasChanceFluidOutputs() {
        return !fluidOutputChances.isEmpty();
    }

    /** Guaranteed fluid outputs produced per run (empty for table recipes). */
    public Map<FluidKey, Long> getFluidOutputs() {
        return fluidOutputs;
    }

    /** All item results besides the main output, with their chances (10000 = guaranteed). */
    public List<ItemOutput> getChanceOutputs() {
        return extraOutputs;
    }

    /** All fluid results with their chances (10000 = guaranteed). */
    public List<FluidOutput> getChanceFluidOutputs() {
        return fluidOutputChances;
    }

    /** Machine duration per run in ticks (0 when unknown). */
    public int getDurationTicks() {
        return gtDuration > 0 ? gtDuration : 0;
    }

    /** Machine energy per tick per run in EU (0 when unknown or not electric). */
    public long getEuPerTick() {
        return gtEut > 0 ? (long) gtEut : 0L;
    }

    /** GregTech recipe EU/t, or -1 when not known. */
    public int getGtEut() {
        return gtEut;
    }

    /** GregTech recipe duration, or -1 when not known. */
    public int getGtDuration() {
        return gtDuration;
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

    /** Machine type of a machine recipe ({@link #isMachineRecipe()}); null for table recipes. */
    public String getMachineType() {
        return machineType;
    }

    public boolean isMachineRecipe() {
        return machineType != null;
    }

    /** Tools kept by the machine: required once, never consumed, not counted as ingredients. */
    public List<Ingredient> getTools() {
        return toolsPublic;
    }

    /** Read-only tool list for trusted planner code; callers must not mutate it. */
    List<Ingredient> rawTools() {
        return tools;
    }

    /** True when a consumed ingredient can only be the output item itself (rule 7). */
    public boolean isSelfConsuming() {
        return selfConsumedPerRun() > 0L;
    }

    /** Own-output items consumed per run: one for each slot that takes nothing else. */
    public long selfConsumedPerRun() {
        long cached = selfPerRunCache;
        if (cached >= 0L) {
            return cached;
        }
        ItemKey key = outputKey;
        if (key == null) {
            selfPerRunCache = 0L;
            return 0L;
        }
        long count = 0L;
        for (Ingredient ingredient : ingredients) {
            if (ingredient.takesOnly(key)) {
                count++;
            }
        }
        selfPerRunCache = count;
        return count;
    }

    /** New items per run after feeding own output back in; normal recipes gain the full output. */
    public long netGainPerRun() {
        return output == null ? 0L : (long) output.stackSize - selfConsumedPerRun();
    }

    /** Returns copies of the static non-tool leftovers, such as empty buckets, one per craft. */
    public List<ItemStack> getLeftovers() {
        List<ItemStack> copies = new ArrayList<ItemStack>(leftovers.size());
        for (ItemStack stack : leftovers) {
            copies.add(stack.copy());
        }
        return copies;
    }

    /** Read-only leftovers for trusted planner code; callers must not mutate the stacks. */
    List<ItemStack> leftoversView() {
        return leftovers;
    }
}
