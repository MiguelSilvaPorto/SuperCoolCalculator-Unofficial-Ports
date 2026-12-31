package io.github.miguelsilvaporto.sccport.craft;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * A recipe source that can list all its recipes as a {@link RecipeGraph}. The planner uses the
 * graph to skip ways that can never lead to a possible plan.
 */
public interface ReachabilitySource extends RecipeSource {

    /** What can possibly be made from a stock; all answers are over-approximations. */
    interface Reachable {

        boolean contains(ItemKey key);

        boolean containsTemplate(ItemStack template);

        boolean containsFluid(FluidKey fluid);
    }

    /** The graph of all recipes, or null when they cannot be listed (yet). */
    RecipeGraph recipeGraph();
}
