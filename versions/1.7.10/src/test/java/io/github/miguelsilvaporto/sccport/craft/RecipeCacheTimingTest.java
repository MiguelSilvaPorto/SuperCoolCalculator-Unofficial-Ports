package io.github.miguelsilvaporto.sccport.craft;

import static io.github.miguelsilvaporto.sccport.craft.RecipeCacheTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.ShapedRecipes;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class RecipeCacheTimingTest {

    @Test
    void printsSeparateTimesForReadingIndexingAndPreparingSixtyThousandRecipes() {
        int count = 60000;
        RecipeCacheTestSupport.Names names = new RecipeCacheTestSupport.Names();
        Item base = names.item("test:base");
        ItemStack baseStack = stack(base, 1);
        List<IRecipe> recipes = new ArrayList<IRecipe>(count);
        ItemStack firstOutput = null;
        for (int i = 0; i < count; i++) {
            Item output = new Item();
            ItemStack outputStack = stack(output, 1);
            if (firstOutput == null) {
                firstOutput = outputStack;
            }
            recipes.add(new ShapedRecipes(1, 1, new ItemStack[] { baseStack }, outputStack));
        }

        long first = System.nanoTime();
        RecipeSnapshot snapshot = RecipeSnapshot.read(recipes, names, OreEntries.none());
        long readMs = (System.nanoTime() - first) / 1_000_000L;

        long second = System.nanoTime();
        RecipeCache cache = RecipeCache.prepareInMemory(snapshot, names);
        long prepareMs = (System.nanoTime() - second) / 1_000_000L;

        System.out.println(
            "Synthetic " + count
                + " recipes: read/index="
                + readMs
                + " ms, prepare(confirm+analysis)="
                + prepareMs
                + " ms");
        assertEquals(count, snapshot.recipes.size());
        assertEquals(count, cache.getRecipeCount());
        assertEquals(
            60001,
            cache.getAnalysis()
                .getItemCount());
        assertEquals(
            1,
            cache.recipesFor(ItemKey.of(firstOutput))
                .size());
        assertEquals(
            Integer.valueOf(1),
            cache.getAnalysis()
                .getDepths()
                .get(ItemKey.of(firstOutput)));
        assertTrue(readMs >= 0L && prepareMs >= 0L);
    }
}
