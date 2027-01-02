package io.github.miguelsilvaporto.sccport.wireless;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class FreshFoodCookTest {

    private static Ingredient one(Item item) {
        return Ingredient.of(Collections.singletonList(new ItemStack(item, 1)));
    }

    @Test
    void foodWithMostOfItsIngredientsInStorageIsTriedFirst() {
        Item wheat = new Item();
        Item milk = new Item();
        ItemKey bread = ItemKey.of(new ItemStack(new ItemFood(5, 0.6F, false), 1));
        ItemKey cake = ItemKey.of(new ItemStack(new ItemFood(8, 0.6F, false), 1));
        ItemKey shake = ItemKey.of(new ItemStack(new ItemFood(3, 0.6F, false), 1));
        final Map<ItemKey, CraftRecipe> recipes = new HashMap<ItemKey, CraftRecipe>();
        recipes.put(bread, CraftRecipe.of(bread.toStack(1), one(wheat)));
        recipes.put(cake, CraftRecipe.of(cake.toStack(1), one(wheat), one(milk)));
        recipes.put(shake, CraftRecipe.of(shake.toStack(1), one(milk)));
        RecipeSource source = new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey output) {
                return Collections.singletonList(recipes.get(output));
            }
        };
        Map<ItemKey, Long> stock = Collections.singletonMap(ItemKey.of(new ItemStack(wheat, 1)), Long.valueOf(9L));
        Set<ItemKey> failed = new HashSet<ItemKey>();
        List<ItemKey> fresh = Arrays.asList(shake, cake, bread);
        assertEquals(Arrays.asList(bread, cake), FreshFoodCook.likeliest(fresh, failed, stock, source, 2));
        failed.add(bread);
        assertEquals(Arrays.asList(cake, shake), FreshFoodCook.likeliest(fresh, failed, stock, source, 2));
    }
}
