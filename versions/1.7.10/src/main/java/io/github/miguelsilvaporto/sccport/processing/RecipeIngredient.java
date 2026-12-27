/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Machine recipe model rules 1-7 adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/CustomRecipe.java and network/CraftJob.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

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

    public RecipeIngredient(ItemKey item, int count, boolean tool) {
        if (item == null || item.getItem() == null) {
            throw new IllegalArgumentException("ingredient item");
        }
        if (count <= 0) {
            throw new IllegalArgumentException("ingredient count");
        }
        this.item = item;
        this.count = tool ? 1 : count;
        this.tool = tool;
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

    @Override
    public String toString() {
        return (tool ? "tool " : "") + count + "x " + item;
    }
}
