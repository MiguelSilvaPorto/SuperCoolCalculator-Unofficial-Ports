/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Machine recipe model rules 1-7 adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/CustomRecipe.java and network/CraftJob.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * One ingredient of a taught machine recipe. A tool (press, mould, shape, programmed circuit)
 * is never consumed and is only ever sent once. Counts are positive; a tool always has count 1.
 */
public final class RecipeIngredient {

    private final ItemKey item;
    private final int count;
    private final boolean tool;
    private final List<RecipeIngredient> alternatives;

    public RecipeIngredient(ItemKey item, int count, boolean tool) {
        this(item, count, tool, null);
    }

    /**
     * One ingredient slot with alternative items (GregTech {@code mOreDictAlt}). The primary
     * item keeps its count; every alternative carries its own count. The order of ingredients
     * and of the alternatives is never sorted or merged: two equal items in two slots stay two.
     */
    public RecipeIngredient(ItemKey item, int count, boolean tool, List<RecipeIngredient> alternatives) {
        if (item == null || item.getItem() == null) {
            throw new IllegalArgumentException("ingredient item");
        }
        if (count <= 0) {
            throw new IllegalArgumentException("ingredient count");
        }
        this.item = item;
        this.count = tool ? 1 : count;
        this.tool = tool;
        if (alternatives == null || alternatives.isEmpty()) {
            this.alternatives = Collections.emptyList();
        } else {
            List<RecipeIngredient> copy = new ArrayList<RecipeIngredient>(alternatives.size());
            for (RecipeIngredient alternative : alternatives) {
                if (alternative == null || alternative.isTool()) {
                    continue;
                }
                copy.add(alternative);
            }
            this.alternatives = Collections.unmodifiableList(copy);
        }
    }

    public static RecipeIngredient of(ItemStack stack, int count) {
        return new RecipeIngredient(ItemKey.of(stack), count, false);
    }

    public static RecipeIngredient tool(ItemStack stack) {
        return new RecipeIngredient(ItemKey.of(stack), 1, true);
    }

    public static RecipeIngredient of(ItemKey key, int count) {
        return new RecipeIngredient(key, count, false);
    }

    public static RecipeIngredient tool(ItemKey key) {
        return new RecipeIngredient(key, 1, true);
    }

    public ItemKey item() {
        return item;
    }

    public int count() {
        return count;
    }

    public boolean isTool() {
        return tool;
    }

    /** Alternative items accepted for this slot, each with its own count. Never null. */
    public List<RecipeIngredient> alternatives() {
        return alternatives;
    }

    /** True when {@code key} is the primary item or one of the alternatives of this slot. */
    public boolean accepts(ItemKey key) {
        if (key == null) {
            return false;
        }
        if (item.equals(key)) {
            return true;
        }
        for (RecipeIngredient alternative : alternatives) {
            if (alternative.item()
                .equals(key)) {
                return true;
            }
        }
        return false;
    }

    /** Count required for {@code key} in this slot, or 0 when the key is not accepted. */
    public int countFor(ItemKey key) {
        if (key == null) {
            return 0;
        }
        if (item.equals(key)) {
            return count;
        }
        for (RecipeIngredient alternative : alternatives) {
            if (alternative.item()
                .equals(key)) {
                return alternative.count();
            }
        }
        return 0;
    }

    @Override
    public String toString() {
        return (tool ? "tool " : "") + count + "x " + item
            + (alternatives.isEmpty() ? "" : " or " + alternatives);
    }
}
