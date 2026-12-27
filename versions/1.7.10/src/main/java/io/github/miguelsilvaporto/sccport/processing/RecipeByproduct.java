/*
 * Part of Super Cool Calculator (Unofficial Port).
 * By-product of a player-taught recipe with its chance. Super Cool Calculator 1.7.3 has no chance
 * in CustomRecipe (see docs/research/custom-recipes.md 3.7); this is a documented extension of
 * the 1.7.10 port requested with the own-recipe window. By-products are collected but never
 * promised in plans.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** One by-product of a taught recipe: item, count and chance in ten-thousandths (10000 = always). */
public final class RecipeByproduct {

    public static final int MAX_COUNT = 9999;
    public static final int FULL_CHANCE = 10000;

    private final ItemKey item;
    private final int count;
    private final int chance;

    public RecipeByproduct(ItemKey item, int count, int chance) {
        if (item == null || item.getItem() == null) {
            throw new IllegalArgumentException("byproduct item");
        }
        if (count <= 0 || count > MAX_COUNT) {
            throw new IllegalArgumentException("byproduct count");
        }
        if (chance < 0 || chance > FULL_CHANCE) {
            throw new IllegalArgumentException("byproduct chance");
        }
        this.item = item;
        this.count = count;
        this.chance = chance;
    }

    public ItemKey item() {
        return item;
    }

    public int count() {
        return count;
    }

    /** Chance per run, 0..10000 where 10000 is 100%. */
    public int chance() {
        return chance;
    }

    @Override
    public String toString() {
        return count + "x " + item + " (" + (chance / 100) + "%)";
    }
}
