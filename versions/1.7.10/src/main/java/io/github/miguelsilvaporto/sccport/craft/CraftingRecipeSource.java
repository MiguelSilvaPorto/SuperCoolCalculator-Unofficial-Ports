package io.github.miguelsilvaporto.sccport.craft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Reads the Forge {@link CraftingManager} once, lazily, and indexes its recipes by output. Recipes
 * are confirmed with their own matches/getCraftingResult so subclasses with extra rules cannot
 * silently produce a wrong result.
 */
public final class CraftingRecipeSource implements RecipeSource {

    private final List<IRecipe> fixedRecipes;
    private volatile RecipeCache cache;

    /** Reads {@link CraftingManager#getInstance()}'s recipe list on the first query. */
    public CraftingRecipeSource() {
        this.fixedRecipes = null;
    }

    /** Reads the given recipe list instead of the CraftingManager; useful for tests. */
    public CraftingRecipeSource(List<IRecipe> recipes) {
        this.fixedRecipes = Collections.unmodifiableList(new ArrayList<IRecipe>(recipes));
    }

    public static CraftingRecipeSource fromCraftingManager() {
        return new CraftingRecipeSource();
    }

    @Override
    public java.util.Set<ItemKey> outputKeys() {
        return cache().outputKeys();
    }

    private RecipeCache cache() {
        RecipeCache built = cache;
        if (built == null) {
            built = buildIndex();
            cache = built;
        }
        return built;
    }

    @Override
    public List<CraftRecipe> recipesFor(ItemKey output) {
        if (output == null) {
            return Collections.emptyList();
        }
        return cache().recipesFor(output);
    }

    @Override
    public List<CraftRecipe> recipesMatchingOutput(net.minecraft.item.ItemStack pattern) {
        RecipeCache built = cache;
        if (built == null) {
            built = buildIndex();
            cache = built;
        }
        return built.recipesMatchingOutput(pattern);
    }

    private synchronized RecipeCache buildIndex() {
        if (cache != null) {
            return cache;
        }
        List<IRecipe> recipes = fixedRecipes != null ? fixedRecipes
            : CraftingManager.getInstance()
                .getRecipeList();
        ItemNames names = ItemNames.registry();
        RecipeSnapshot snapshot = RecipeSnapshot.read(recipes, names, OreEntries.none());
        return RecipeCache.prepareInMemory(snapshot, names);
    }
}
