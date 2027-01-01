package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** With logs in the network the way over planks stands before the ones that need something else. */
class RecipeWindowOrderTest {

    private static ItemStack of(Item item, int count) {
        return new ItemStack(item, count, 0);
    }

    @Test
    void theRecipeThatCanBeMadeComesFirst() {
        Item log = new Item();
        Item planks = new Item();
        Item root = new Item();
        Item stick = new Item();
        final CraftRecipe fromRoot = CraftRecipe.of(of(stick, 1), Ingredient.of(of(root, 1)));
        final CraftRecipe fromPlanks = CraftRecipe
            .of(of(stick, 2), Ingredient.of(of(planks, 1)), Ingredient.of(of(planks, 1)));
        final CraftRecipe fromLog = CraftRecipe.of(of(planks, 2), Ingredient.of(of(log, 1)));
        final ItemKey plankKey = ItemKey.of(of(planks, 1));
        RecipeSource source = new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey output) {
                return plankKey.equals(output) ? Collections.singletonList(fromLog)
                    : Collections.<CraftRecipe>emptyList();
            }
        };
        Map<ItemKey, Long> stock = new HashMap<ItemKey, Long>();
        stock.put(ItemKey.of(of(log, 1)), Long.valueOf(7L));
        List<CraftRecipe> given = Arrays.asList(fromRoot, fromPlanks);
        assertEquals(Arrays.asList(fromPlanks, fromRoot), OrderRecipeBuilder.nearestFirst(given, source, stock));
        stock.put(ItemKey.of(of(root, 1)), Long.valueOf(1L));
        assertEquals(given, OrderRecipeBuilder.nearestFirst(given, source, stock));
    }
}
