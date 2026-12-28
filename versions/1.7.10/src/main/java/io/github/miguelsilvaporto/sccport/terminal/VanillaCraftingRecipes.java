/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Recipe lookup and slot semantics follow Minecraft 1.7.10 CraftingManager and SlotCrafting.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/** 1.7.10 recipe lookup for the shared crafting grid, backed by the shared content cache. */
public final class VanillaCraftingRecipes implements CraftingGridLogic.RecipeFinder {

    private final World world;
    private final CraftingRecipeCache cache;

    public VanillaCraftingRecipes(World world) {
        this(world, CraftingRecipeCache.vanilla());
    }

    /** Used by tests with their own small recipe table. */
    VanillaCraftingRecipes(World world, CraftingRecipeCache cache) {
        this.world = world;
        this.cache = cache;
    }

    @Override
    public ItemStack result(ItemStack[] grid) {
        if (grid == null || grid.length != CraftingGridState.SLOTS) {
            return null;
        }
        try {
            CraftingGridLogic.RecipeMatch match = cache.lookup(world, grid);
            if (match == null) {
                return null;
            }
            ItemStack result = match.result(grid);
            return CraftingGridState.normalize(result == null ? null : result.copy());
        } catch (RuntimeException e) {
            return null;
        }
    }

    @Override
    public CraftingGridLogic.RecipeMatch match(ItemStack[] grid) {
        if (grid == null || grid.length != CraftingGridState.SLOTS) {
            return null;
        }
        try {
            return cache.lookup(world, grid);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
