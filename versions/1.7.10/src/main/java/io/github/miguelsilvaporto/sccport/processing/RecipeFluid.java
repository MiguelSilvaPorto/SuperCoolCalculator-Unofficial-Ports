/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Fluid ingredient of a player-taught recipe, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/CustomRecipe.java (FluidIn).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;

/** One fluid ingredient of a taught machine recipe, measured in mB and always consumed. */
public final class RecipeFluid {

    public static final int MIN_AMOUNT = 1;
    public static final int MAX_AMOUNT = 1000000;

    public static final int FULL_CHANCE = 10000;

    private final FluidKey fluid;
    private final int amount;
    private final int chance;

    public RecipeFluid(FluidKey fluid, int amount) {
        this(fluid, amount, FULL_CHANCE);
    }

    public RecipeFluid(FluidKey fluid, int amount, int chance) {
        if (fluid == null || fluid.getFluid() == null) {
            throw new IllegalArgumentException("recipe fluid");
        }
        if (amount < MIN_AMOUNT || amount > MAX_AMOUNT) {
            throw new IllegalArgumentException("fluid amount");
        }
        if (chance < 0 || chance > FULL_CHANCE) {
            throw new IllegalArgumentException("fluid chance");
        }
        this.fluid = fluid;
        this.amount = amount;
        this.chance = chance;
    }

    public FluidKey fluid() {
        return fluid;
    }

    public int amount() {
        return amount;
    }

    /** Chance per run, 0..10000 where 10000 is guaranteed. */
    public int chance() {
        return chance;
    }

    @Override
    public String toString() {
        return amount + " mB " + fluid;
    }
}
