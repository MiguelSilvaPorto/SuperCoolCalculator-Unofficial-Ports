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
    private final int durationTicks;
    private final long euPerTick;
    private final List<ItemOutput> extraOutputs;
    private final List<FluidOutput> fluidOutputChances;
    private final String id;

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
        this(output, ingredients, null, null, null, null, null, 0, 0L, null, null, null);
    }

    private CraftRecipe(ItemStack output, List<Ingredient> ingredients, List<ItemStack> storedLeftovers) {
        this(output, ingredients, storedLeftovers, null, null, null, null, 0, 0L, null, null, null);
    }

    private CraftRecipe(ItemStack output, List<Ingredient> ingredients, List<ItemStack> storedLeftovers,
        String machineType, List<Ingredient> tools, Map<FluidKey, Long> fluidInputs) {
        this(output, ingredients, storedLeftovers, machineType, tools, fluidInputs, null, 0, 0L, null, null, null);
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
            0,
            0L,
            null,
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
            durationTicks,
            euPerTick,
            extraOutputs,
            fluidOutputChances,
            null);
    }

    private CraftRecipe(ItemStack output, List<Ingredient> ingredients, List<ItemStack> storedLeftovers,
        String machineType, List<Ingredient> tools, Map<FluidKey, Long> fluidInputs, Map<FluidKey, Long> fluidOutputs,
        int durationTicks, long euPerTick, List<ItemOutput> extraOutputs, List<FluidOutput> fluidOutputChances,
        String explicitId) {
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
        this.durationTicks = Math.max(0, durationTicks);
        this.euPerTick = Math.max(0L, euPerTick);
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

    /** Stable recipe identity: explicit fingerprint or a hash of the canonical content. */
    public String getId() {
        return id;
    }

    /** Rebuilds a cached recipe without recomputing its leftovers again. */
    static CraftRecipe restore(ItemStack output, List<Ingredient> ingredients, List<ItemStack> leftovers) {
        return new CraftRecipe(output, ingredients, leftovers == null ? Collections.<ItemStack>emptyList() : leftovers);
    }

    static CraftRecipe restoreMachine(ItemStack output, List<Ingredient> ingredients, List<ItemStack> leftovers,
        String machineType, List<Ingredient> tools, Map<FluidKey, Long> fluidInputs) {
        return restoreMachine(output, ingredients, leftovers, machineType, tools, fluidInputs, null);
    }

    static CraftRecipe restoreMachine(ItemStack output, List<Ingredient> ingredients, List<ItemStack> leftovers,
        String machineType, List<Ingredient> tools, Map<FluidKey, Long> fluidInputs, Map<FluidKey, Long> fluidOutputs) {
        return restoreMachine(
            output,
            ingredients,
            leftovers,
            machineType,
            tools,
            fluidInputs,
            fluidOutputs,
            0,
            0L,
            null,
            null);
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

    /** Table recipe with an explicit stable identity (cache fingerprint). */
    public static CraftRecipe of(ItemStack output, List<Ingredient> ingredients, String id) {
        return new CraftRecipe(output, ingredients, null, null, null, null, null, 0, 0L, null, null, id);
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
        return machine(output, machineType, tools, ingredients, fluidInputs, fluidOutputs, 0, 0L, null, null);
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
        return durationTicks;
    }

    /** Machine energy per tick per run in EU (0 when unknown or not electric). */
    public long getEuPerTick() {
        return euPerTick;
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

    /** True when one of the consumed ingredients is the output item itself (rule 7). */
    public boolean isSelfConsuming() {
        return selfConsumedPerRun() > 0L;
    }

    /** Number of own-output items consumed per run (each matching ingredient slot is one). */
    public long selfConsumedPerRun() {
        ItemKey key = ItemKey.of(output);
        if (key == null) {
            return 0L;
        }
        long count = 0L;
        for (Ingredient ingredient : ingredients) {
            for (ItemStack accepted : ingredient.getAccepted()) {
                if (key.equals(ItemKey.of(accepted))) {
                    count++;
                    break;
                }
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
