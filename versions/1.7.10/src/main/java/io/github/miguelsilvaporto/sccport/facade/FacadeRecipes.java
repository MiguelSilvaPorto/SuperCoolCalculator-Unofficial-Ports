/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Registration of the facade crafting recipe (Super Cool Calculator 1.7.3, MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.facade;

import net.minecraft.item.crafting.CraftingManager;
import net.minecraftforge.common.config.Configuration;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.tier.SccRecipes;

/** Registers the facade recipe with the same {@code recipes} switch as every other recipe. */
public final class FacadeRecipes {

    public static final String KEY = "facade";

    private FacadeRecipes() {}

    public static boolean enabled(Configuration config) {
        return config == null || config.getBoolean(KEY, SccRecipes.CATEGORY, true, "Enable crafting recipe " + KEY);
    }

    /** Adds the custom recipe when enabled and the facade item exists. */
    public static boolean register(Configuration config) {
        if (!enabled(config) || SccPort.facade == null) {
            return false;
        }
        CraftingManager.getInstance()
            .getRecipeList()
            .add(new FacadeRecipe());
        return true;
    }
}
