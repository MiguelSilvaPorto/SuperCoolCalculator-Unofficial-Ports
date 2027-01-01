/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Machine recipe model and self-consuming recipe rule (report #180, rule 7) adapted from
 * Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), network/CustomRecipe.java and
 * calc/SccRecipe.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.craft.RecipeFlow;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * A recipe taught to the Processing Calculator for one machine type (or any machine with
 * {@link #ANY_MACHINE}). Consumed ingredients plus tools (never consumed, max one). An output
 * may also be one of its own consumed ingredients (a duplication recipe); rules 3-4 and 7 are
 * encoded here: only the output count matters, the result can only come from the output slot,
 * and a self-consuming recipe is only useful when its net gain is positive.
 */
public final class TaughtRecipe {

    public static final String ANY_MACHINE = "*";

    private final String id;
    private final String machineType;
    private final List<RecipeIngredient> ingredients;
    private final List<RecipeFluid> fluidIngredients;
    private final List<RecipeFluid> fluidOutputs;
    private final List<RecipeByproduct> byproducts;
    private final boolean reversed;
    private final ItemKey output;
    private final int outputCount;
    private final ItemKey circuit;
    private final ItemKey specialItem;
    private final int gtEut;
    private final int gtDuration;
    /** GregTech recipe special value: positive coil heat, -200 cleanroom. 0 when unknown. */
    private final int gtSpecialValue;
    private final Map<ItemKey, Long> consumed;
    private final List<ItemKey> toolKeys;
    private final long selfPerRun;
    private final long netGain;
    private final long seedPerRun;
    private final RecipeFlow flow;

    public TaughtRecipe(String id, String machineType, ItemKey output, int outputCount,
        List<RecipeIngredient> ingredients) {
        this(id, machineType, output, outputCount, ingredients, null, null, null, false, null, null, -1, -1);
    }

    public TaughtRecipe(String id, String machineType, ItemKey output, int outputCount,
        List<RecipeIngredient> ingredients, List<RecipeFluid> fluidIngredients, List<RecipeByproduct> byproducts,
        boolean reversed) {
        this(
            id,
            machineType,
            output,
            outputCount,
            ingredients,
            fluidIngredients,
            byproducts,
            null,
            reversed,
            null,
            null,
            -1,
            -1);
    }

    public TaughtRecipe(String id, String machineType, ItemKey output, int outputCount,
        List<RecipeIngredient> ingredients, List<RecipeFluid> fluidIngredients, List<RecipeByproduct> byproducts,
        List<RecipeFluid> fluidOutputs, boolean reversed) {
        this(
            id,
            machineType,
            output,
            outputCount,
            ingredients,
            fluidIngredients,
            byproducts,
            fluidOutputs,
            reversed,
            null,
            null,
            -1,
            -1);
    }

    /** Full machine recipe with GregTech duration ticks and EU/t (0 when unknown). */
    public TaughtRecipe(String id, String machineType, ItemKey output, int outputCount,
        List<RecipeIngredient> ingredients, List<RecipeFluid> fluidIngredients, List<RecipeByproduct> byproducts,
        List<RecipeFluid> fluidOutputs, boolean reversed, int durationTicks, long euPerTick) {
        this(
            id,
            machineType,
            output,
            outputCount,
            ingredients,
            fluidIngredients,
            byproducts,
            fluidOutputs,
            reversed,
            null,
            null,
            euPerTick > 0L ? (int) Math.min(Integer.MAX_VALUE, euPerTick) : -1,
            durationTicks > 0 ? durationTicks : -1);
    }

    /** Full machine recipe with circuit, special-slot item and GregTech metadata. */
    public TaughtRecipe(String id, String machineType, ItemKey output, int outputCount,
        List<RecipeIngredient> ingredients, List<RecipeFluid> fluidIngredients, List<RecipeByproduct> byproducts,
        List<RecipeFluid> fluidOutputs, boolean reversed, ItemKey circuit, ItemKey specialItem, int gtEut,
        int gtDuration) {
        this(
            id,
            machineType,
            output,
            outputCount,
            ingredients,
            fluidIngredients,
            byproducts,
            fluidOutputs,
            reversed,
            circuit,
            specialItem,
            gtEut,
            gtDuration,
            0);
    }

    public TaughtRecipe(String id, String machineType, ItemKey output, int outputCount,
        List<RecipeIngredient> ingredients, List<RecipeFluid> fluidIngredients, List<RecipeByproduct> byproducts,
        List<RecipeFluid> fluidOutputs, boolean reversed, ItemKey circuit, ItemKey specialItem, int gtEut,
        int gtDuration, int gtSpecialValue) {
        this(
            id,
            machineType,
            output,
            outputCount,
            ingredients,
            fluidIngredients,
            byproducts,
            fluidOutputs,
            reversed,
            circuit,
            specialItem,
            gtEut,
            gtDuration,
            gtSpecialValue,
            null);
    }

    public TaughtRecipe(String id, String machineType, ItemKey output, int outputCount,
        List<RecipeIngredient> ingredients, List<RecipeFluid> fluidIngredients, List<RecipeByproduct> byproducts,
        List<RecipeFluid> fluidOutputs, boolean reversed, ItemKey circuit, ItemKey specialItem, int gtEut,
        int gtDuration, int gtSpecialValue, RecipeFlow flow) {
        if (id == null || id.trim()
            .isEmpty()) {
            id = "recipe";
        }
        if (output != null && output.getItem() == null) {
            throw new IllegalArgumentException("recipe output");
        }
        List<RecipeIngredient> copy = new ArrayList<RecipeIngredient>();
        if (ingredients != null) {
            for (RecipeIngredient ingredient : ingredients) {
                if (ingredient == null) {
                    throw new IllegalArgumentException("recipe ingredient");
                }
                copy.add(ingredient);
            }
        }
        List<RecipeFluid> fluidCopy = new ArrayList<RecipeFluid>();
        if (fluidIngredients != null) {
            for (RecipeFluid fluid : fluidIngredients) {
                if (fluid == null) {
                    throw new IllegalArgumentException("recipe fluid");
                }
                fluidCopy.add(fluid);
            }
        }
        if (copy.isEmpty() && fluidCopy.isEmpty() && !OutsideCrafter.AE2.equals(machineType)) {
            throw new IllegalArgumentException("recipe needs at least one ingredient");
        }
        List<RecipeFluid> fluidOutputCopy = new ArrayList<RecipeFluid>();
        if (fluidOutputs != null) {
            for (RecipeFluid fluid : fluidOutputs) {
                if (fluid == null) {
                    throw new IllegalArgumentException("recipe fluid output");
                }
                fluidOutputCopy.add(fluid);
            }
        }
        if (output == null) {
            if (outputCount != 0) {
                throw new IllegalArgumentException("recipe output count");
            }
            boolean anyGuaranteed = false;
            for (RecipeFluid fluid : fluidOutputCopy) {
                if (fluid.chance() >= RecipeFluid.FULL_CHANCE) {
                    anyGuaranteed = true;
                    break;
                }
            }
            if (!anyGuaranteed) {
                throw new IllegalArgumentException("recipe output");
            }
        } else if (outputCount <= 0) {
            throw new IllegalArgumentException("recipe output count");
        }
        List<RecipeByproduct> byproductCopy = new ArrayList<RecipeByproduct>();
        if (byproducts != null) {
            for (RecipeByproduct byproduct : byproducts) {
                if (byproduct == null) {
                    throw new IllegalArgumentException("recipe byproduct");
                }
                byproductCopy.add(byproduct);
            }
        }
        this.id = id;
        this.machineType = machineType == null || machineType.trim()
            .isEmpty() ? ANY_MACHINE : machineType.trim();
        this.ingredients = Collections.unmodifiableList(copy);
        this.fluidIngredients = Collections.unmodifiableList(fluidCopy);
        this.fluidOutputs = Collections.unmodifiableList(fluidOutputCopy);
        this.byproducts = Collections.unmodifiableList(byproductCopy);
        this.reversed = reversed;
        this.output = output;
        this.outputCount = outputCount;
        ItemKey foundCircuit = circuit;
        if (foundCircuit == null) {
            for (RecipeIngredient ingredient : copy) {
                if (ingredient.isTool() && GregTechRecipes.isCircuitStack(
                    ingredient.item()
                        .toStack(1))) {
                    foundCircuit = ingredient.item();
                    break;
                }
            }
        }
        this.circuit = foundCircuit;
        this.specialItem = specialItem;
        this.gtEut = gtEut;
        this.gtDuration = gtDuration;
        this.gtSpecialValue = gtSpecialValue;
        this.flow = flow == null ? RecipeFlow.NONE : flow;
        Map<ItemKey, Long> consumedMap = new LinkedHashMap<ItemKey, Long>();
        Set<ItemKey> tools = new LinkedHashSet<ItemKey>();
        for (RecipeIngredient ingredient : copy) {
            if (ingredient.isTool()) {
                if (this.circuit != null && this.circuit.equals(ingredient.item())) {
                    continue;
                }
                tools.add(ingredient.item());
                continue;
            }
            Long current = consumedMap.get(ingredient.item());
            long count = current == null ? 0L : current.longValue();
            consumedMap.put(ingredient.item(), Long.valueOf(count + ingredient.count()));
        }
        this.consumed = Collections.unmodifiableMap(consumedMap);
        this.toolKeys = Collections.unmodifiableList(new ArrayList<ItemKey>(tools));
        Long self = consumedMap.get(output);
        this.selfPerRun = self == null ? 0L : self.longValue();
        this.netGain = (long) outputCount - selfPerRun;
        this.seedPerRun = selfPerRun > 0L ? selfPerRun : 0L;
    }

    public static TaughtRecipe of(String id, String machineType, ItemStack output, List<RecipeIngredient> ingredients) {
        if (output == null || output.stackSize <= 0) {
            throw new IllegalArgumentException("recipe output");
        }
        return new TaughtRecipe(id, machineType, ItemKey.of(output), output.stackSize, ingredients);
    }

    public String id() {
        return id;
    }

    public String machineType() {
        return machineType;
    }

    public boolean matchesMachine(String type) {
        if (ANY_MACHINE.equals(machineType)) {
            return true;
        }
        if (type == null) {
            return false;
        }
        if (machineType.equals(type)) {
            return true;
        }
        if (machineType.indexOf('@') >= 0) {
            return false;
        }
        int at = type.lastIndexOf('@');
        String base = at >= 0 ? type.substring(0, at) : type;
        return machineType.equals(base);
    }

    public ItemKey output() {
        return output;
    }

    public int outputCount() {
        return outputCount;
    }

    /** Duration of one run in ticks (0 when unknown). */
    public int durationTicks() {
        return gtDuration > 0 ? gtDuration : 0;
    }

    /** Energy used per tick during one run (0 when unknown or free). */
    public long euPerTick() {
        return gtEut > 0 ? (long) gtEut : 0L;
    }

    /** The programmed circuit required by this recipe, or null when it needs none. */
    public ItemKey circuit() {
        return circuit;
    }

    /** True when a selectable GregTech circuit slot can provide this recipe's circuit. */
    public boolean circuitGhostable() {
        return circuit != null && GregTechRecipes.isGhostCircuitKey(circuit);
    }

    /** Special-slot item required by this recipe (mould, lens, ...), or null. */
    public ItemKey specialItem() {
        return specialItem;
    }

    /** Recipe EU/t read from GregTech, or -1 for a recipe not converted from a GT map. */
    public int gtEut() {
        return gtEut;
    }

    /** Recipe duration read from GregTech, or -1 for a recipe not converted from a GT map. */
    public int gtDuration() {
        return gtDuration;
    }

    public List<RecipeIngredient> ingredients() {
        return ingredients;
    }

    /** Fluid ingredients consumed once per run (at most two in a player-taught recipe). */
    public List<RecipeFluid> fluidIngredients() {
        return fluidIngredients;
    }

    /** Expected fluid results collected from the machine's output tanks/hatches after a run. */
    public List<RecipeFluid> fluidOutputs() {
        return fluidOutputs;
    }

    /** Extra results of a player-taught recipe; collected when present, never promised in plans. */
    public List<RecipeByproduct> byproducts() {
        return byproducts;
    }

    /** True when a player-taught recipe asks for reversed item insertion. */
    public boolean reversed() {
        return reversed;
    }

    /** Consumed ingredients merged by item key, preserving the recipe order. */
    public Map<ItemKey, Long> consumedPerRun() {
        return consumed;
    }

    /** Distinct tool keys in recipe order. One of each is enough (rule 1). */
    public List<ItemKey> toolKeys() {
        return toolKeys;
    }

    /** Flow and target options of this recipe; never null. */
    public RecipeFlow flow() {
        return flow;
    }

    /** The same recipe carrying other flow options. */
    public TaughtRecipe withFlow(RecipeFlow other) {
        if (other == null || other.equals(flow)) {
            return this;
        }
        return new TaughtRecipe(
            id,
            machineType,
            output,
            outputCount,
            ingredients,
            fluidIngredients,
            byproducts,
            fluidOutputs,
            reversed,
            circuit,
            specialItem,
            gtEut,
            gtDuration,
            gtSpecialValue,
            other);
    }

    /** A copy under another network identity, keeping every ingredient and option. */
    public TaughtRecipe withIdentity(String newId, String newMachineType) {
        return new TaughtRecipe(
            newId,
            newMachineType,
            output,
            outputCount,
            ingredients,
            fluidIngredients,
            byproducts,
            fluidOutputs,
            reversed,
            circuit,
            specialItem,
            gtEut,
            gtDuration,
            gtSpecialValue,
            flow);
    }

    /** GregTech recipe special value (positive coil heat, -200 cleanroom), 0 when not set. */
    public int gtSpecialValue() {
        return gtSpecialValue;
    }

    /** True when the recipe needs a cleanroom (GregTech special value -200). */
    public boolean needsCleanroom() {
        return gtSpecialValue == -200;
    }

    /** True when the recipe asks for a minimum coil heat (positive special value). */
    public boolean needsCoilHeat() {
        return gtSpecialValue > 0;
    }

    /** Consumed ingredients in recipe slot order, duplicates kept (never merged or sorted). */
    public List<RecipeIngredient> consumedIngredients() {
        List<RecipeIngredient> result = new ArrayList<RecipeIngredient>();
        for (RecipeIngredient ingredient : ingredients) {
            if (!ingredient.isTool()) {
                result.add(ingredient);
            }
        }
        return result;
    }

    public long consumedPerRun(ItemKey key) {
        if (key == null) {
            return 0L;
        }
        Long value = consumed.get(key);
        return value == null ? 0L : value.longValue();
    }

    /** True when the output item is also one of the consumed ingredients. */
    public boolean selfConsuming() {
        return selfPerRun > 0L;
    }

    /**
     * New items produced per run after feeding the recipe's own ingredient back in. A normal
     * recipe gains its whole output (and has no seed rule); a self-consuming recipe with net
     * gain 0 or less is never usable.
     */
    public long netGainPerRun() {
        return netGain;
    }

    public boolean usable() {
        if (output == null) {
            return mainFluidAmount() > 0L;
        }
        return !selfConsuming() || netGainPerRun() > 0L;
    }

    /** True for a recipe whose result is fluid only, with no main item output. */
    public boolean fluidOnly() {
        return output == null;
    }

    /** First guaranteed fluid output, used as the main result of a fluid-only recipe. */
    public io.github.miguelsilvaporto.sccport.craft.FluidKey mainFluid() {
        if (output != null) {
            return null;
        }
        for (RecipeFluid fluid : fluidOutputs) {
            if (fluid.chance() >= RecipeFluid.FULL_CHANCE) {
                return fluid.fluid();
            }
        }
        return null;
    }

    /** Amount of the main fluid result per run in mB. */
    public long mainFluidAmount() {
        io.github.miguelsilvaporto.sccport.craft.FluidKey main = mainFluid();
        if (main == null) {
            return 0L;
        }
        long amount = 0L;
        for (RecipeFluid fluid : fluidOutputs) {
            if (fluid.chance() >= RecipeFluid.FULL_CHANCE && main.equals(fluid.fluid())) {
                amount += fluid.amount();
            }
        }
        return amount;
    }

    /** Runs needed for {@code needed} new items: ceil(needed / net gain), never 1 per output count. */
    public long runsFor(long needed) {
        if (needed <= 0L) {
            return 0L;
        }
        if (!usable()) {
            return -1L;
        }
        long gain = output == null ? mainFluidAmount() : selfConsuming() ? netGainPerRun() : outputCount;
        if (gain <= 0L) {
            return -1L;
        }
        return (needed + gain - 1L) / gain;
    }

    /** One run's seed count for a self-consuming recipe (0 for a normal recipe). */
    public long seedPerRun() {
        return seedPerRun;
    }

    @Override
    public String toString() {
        return "TaughtRecipe{" + id
            + ", machine="
            + machineType
            + ", "
            + ingredients
            + (circuit == null ? "" : ", circuit=" + circuit)
            + (specialItem == null ? "" : ", special=" + specialItem)
            + " -> "
            + (output == null ? mainFluidAmount() + "mB " + mainFluid() : outputCount + "x " + output)
            + "}";
    }
}
