package io.github.miguelsilvaporto.sccport.calculator;

import static io.github.miguelsilvaporto.sccport.calculator.CalculatorTestSupport.recipe;
import static io.github.miguelsilvaporto.sccport.calculator.CalculatorTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class CalculatorChoicesTest {

    @Test
    void cycleRecipeUsesOnlyRecipesOfTheOutputItemAndFollowsTheOriginalOrder() {
        Item out = CalculatorTestSupport.item();
        Item baseA = CalculatorTestSupport.item();
        Item baseB = CalculatorTestSupport.item();
        CraftRecipe first = recipe(stack(out, 1), stack(baseA, 1));
        CraftRecipe second = recipe(stack(out, 1), stack(baseB, 1));
        CalculatorTestSupport.TestRecipeSource source = new CalculatorTestSupport.TestRecipeSource();
        source.add(first)
            .add(second);
        ItemKey key = ItemKey.of(stack(out, 1));
        RecipeChoices start = RecipeChoices.NONE;
        RecipeChoices one = CalculatorChoices.cycleRecipe(source, start, key);
        assertEquals(first.getId(), one.fixedRecipe(key));
        RecipeChoices two = CalculatorChoices.cycleRecipe(source, one, key);
        assertEquals(second.getId(), two.fixedRecipe(key));
        RecipeChoices back = CalculatorChoices.cycleRecipe(source, two, key);
        assertEquals(first.getId(), back.fixedRecipe(key));
        RecipeChoices marked = RecipeChoices.NONE.withBase(key, true);
        assertTrue(marked.isBase(key));
        RecipeChoices cycled = CalculatorChoices.cycleRecipe(source, marked, key);
        assertFalse(cycled.isBase(key), "choosing a recipe removes the base mark like the original");
        assertEquals(first.getId(), cycled.fixedRecipe(key));
        RecipeChoices unknown = CalculatorChoices.cycleRecipe(
            source,
            start,
            ItemKey.of(stack(CalculatorTestSupport.item(), 1)));
        assertEquals(start, unknown, "an item without a recipe keeps the choices untouched");
    }

    @Test
    void toggleBaseMarksAndUnmarksOneItem() {
        Item item = CalculatorTestSupport.item();
        ItemKey key = ItemKey.of(stack(item, 1));
        RecipeChoices marked = CalculatorChoices.toggleBase(RecipeChoices.NONE, key);
        assertTrue(marked.isBase(key));
        assertTrue(marked.hasChoices());
        RecipeChoices cleared = CalculatorChoices.toggleBase(marked, key);
        assertFalse(cleared.isBase(key));
        assertFalse(cleared.hasChoices());
    }
}
