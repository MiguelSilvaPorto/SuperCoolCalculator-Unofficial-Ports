package io.github.miguelsilvaporto.sccport.craft;

import java.util.Collections;
import java.util.List;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Gives the crafting recipes that produce an item. */
public interface RecipeSource {

    /** Returns all recipes whose output has the given key (item, damage and NBT; count ignored). */
    List<CraftRecipe> recipesFor(ItemKey output);

    default List<CraftRecipe> recipesFor(ItemStack output) {
        ItemKey key = ItemKey.of(output);
        if (key == null) {
            return Collections.emptyList();
        }
        return recipesFor(key);
    }

    static RecipeSource empty() {
        return new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey output) {
                return Collections.emptyList();
            }
        };
    }
}
