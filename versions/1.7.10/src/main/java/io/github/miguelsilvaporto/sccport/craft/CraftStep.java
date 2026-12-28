package io.github.miguelsilvaporto.sccport.craft;

import java.util.Collections;
import java.util.Map;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** One ordered crafting step of a plan: a recipe, how many times, and its exact inputs. */
public final class CraftStep {

    private final CraftRecipe recipe;
    private final long times;
    private final Map<ItemKey, Long> itemsUsed;
    private final Map<FluidKey, Long> fluidUsed;
    private final Map<ToolKind, Long> toolUses;

    CraftStep(CraftRecipe recipe, long times, Map<ItemKey, Long> itemsUsed, Map<FluidKey, Long> fluidUsed,
        Map<ToolKind, Long> toolUses) {
        this.recipe = recipe;
        this.times = times;
        this.itemsUsed = copy(itemsUsed);
        this.fluidUsed = copy(fluidUsed);
        this.toolUses = copy(toolUses);
    }

    private static <K, V> Map<K, V> copy(Map<K, V> source) {
        if (source == null || source.isEmpty()) {
            return Collections.emptyMap();
        }
        return Collections.unmodifiableMap(new SmallMap<K, V>(source));
    }

    public CraftRecipe getRecipe() {
        return recipe;
    }

    public long getTimes() {
        return times;
    }

    /** Materials used by this step, excluding tools (the recipe times count is not applied). */
    public Map<ItemKey, Long> getItemsUsed() {
        return itemsUsed;
    }

    /** Fluid used by this step in mB. */
    public Map<FluidKey, Long> getFluidUsed() {
        return fluidUsed;
    }

    /** Tool uses by kind; the actual worn stacks are reported by the plan. */
    public Map<ToolKind, Long> getToolUses() {
        return toolUses;
    }

    @Override
    public String toString() {
        return "CraftStep{" + recipe.getOutputKey()
            + " x"
            + times
            + ", items="
            + itemsUsed
            + ", fluid="
            + fluidUsed
            + ", tools="
            + toolUses
            + "}";
    }
}
