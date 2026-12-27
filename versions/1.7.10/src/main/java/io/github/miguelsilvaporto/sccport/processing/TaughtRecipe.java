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
    private final ItemKey output;
    private final int outputCount;

    public TaughtRecipe(String id, String machineType, ItemKey output, int outputCount,
        List<RecipeIngredient> ingredients) {
        if (id == null || id.trim().isEmpty()) {
            id = "recipe";
        }
        if (output == null || output.getItem() == null) {
            throw new IllegalArgumentException("recipe output");
        }
        if (outputCount <= 0) {
            throw new IllegalArgumentException("recipe output count");
        }
        if (ingredients == null || ingredients.isEmpty()) {
            throw new IllegalArgumentException("recipe needs at least one ingredient");
        }
        List<RecipeIngredient> copy = new ArrayList<RecipeIngredient>(ingredients.size());
        for (RecipeIngredient ingredient : ingredients) {
            if (ingredient == null) {
                throw new IllegalArgumentException("recipe ingredient");
            }
            copy.add(ingredient);
        }
        this.id = id;
        this.machineType = machineType == null || machineType.trim().isEmpty() ? ANY_MACHINE : machineType.trim();
        this.ingredients = Collections.unmodifiableList(copy);
        this.output = output;
        this.outputCount = outputCount;
    }

    public static TaughtRecipe of(String id, String machineType, ItemStack output, List<RecipeIngredient> ingredients) {
        if (output == null || output.stackSize <= 0) {
            throw new IllegalArgumentException("recipe output");
        }
        return new TaughtRecipe(
            id,
            machineType,
            ItemKey.of(output),
            output.stackSize,
            ingredients);
    }

    public String id() {
        return id;
    }

    public String machineType() {
        return machineType;
    }

    public boolean matchesMachine(String type) {
        return ANY_MACHINE.equals(machineType) || (type != null && machineType.equals(type));
    }

    public ItemKey output() {
        return output;
    }

    public int outputCount() {
        return outputCount;
    }

    public List<RecipeIngredient> ingredients() {
        return ingredients;
    }

    /** Consumed ingredients merged by item key, preserving the recipe order. */
    public Map<ItemKey, Long> consumedPerRun() {
        Map<ItemKey, Long> result = new LinkedHashMap<ItemKey, Long>();
        for (RecipeIngredient ingredient : ingredients) {
            if (ingredient.isTool()) {
                continue;
            }
            Long current = result.get(ingredient.item());
            long count = current == null ? 0L : current.longValue();
            result.put(ingredient.item(), Long.valueOf(count + ingredient.count()));
        }
        return result;
    }

    /** Distinct tool keys in recipe order. One of each is enough (rule 1). */
    public List<ItemKey> toolKeys() {
        Set<ItemKey> seen = new LinkedHashSet<ItemKey>();
        for (RecipeIngredient ingredient : ingredients) {
            if (ingredient.isTool()) {
                seen.add(ingredient.item());
            }
        }
        return new ArrayList<ItemKey>(seen);
    }

    public long consumedPerRun(ItemKey key) {
        if (key == null) {
            return 0L;
        }
        Long value = consumedPerRun()
            .get(key);
        return value == null ? 0L : value.longValue();
    }

    /** True when the output item is also one of the consumed ingredients. */
    public boolean selfConsuming() {
        return consumedPerRun(output) > 0L;
    }

    /**
     * New items produced per run after feeding the recipe's own ingredient back in. A normal
     * recipe gains its whole output (and has no seed rule); a self-consuming recipe with net
     * gain 0 or less is never usable.
     */
    public long netGainPerRun() {
        long self = consumedPerRun(output);
        return (long) outputCount - self;
    }

    public boolean usable() {
        return !selfConsuming() || netGainPerRun() > 0L;
    }

    /** Runs needed for {@code needed} new items: ceil(needed / net gain), never 1 per output count. */
    public long runsFor(long needed) {
        if (needed <= 0L) {
            return 0L;
        }
        if (!usable()) {
            return -1L;
        }
        long gain = selfConsuming() ? netGainPerRun() : outputCount;
        return (needed + gain - 1L) / gain;
    }

    /** One run's seed count for a self-consuming recipe (0 for a normal recipe). */
    public long seedPerRun() {
        return selfConsuming() ? consumedPerRun(output) : 0L;
    }

    @Override
    public String toString() {
        return "TaughtRecipe{" + id
            + ", machine="
            + machineType
            + ", "
            + ingredients
            + " -> "
            + outputCount
            + "x "
            + output
            + "}";
    }
}
