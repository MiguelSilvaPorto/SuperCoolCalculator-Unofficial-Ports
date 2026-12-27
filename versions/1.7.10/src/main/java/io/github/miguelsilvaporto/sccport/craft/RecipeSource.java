package io.github.miguelsilvaporto.sccport.craft;

import java.util.Collections;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.oredict.OreDictionary;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Gives the crafting recipes that produce an item. */
public interface RecipeSource {

    /** Returns all recipes whose output has the given key (item, damage and NBT; count ignored). */
    List<CraftRecipe> recipesFor(ItemKey output);

    /** True when a recipe output key matches a tool pattern: item, damage and optional NBT. */
    static boolean patternMatches(ItemStack pattern, ItemKey key) {
        if (pattern == null || pattern.getItem() == null || key == null || pattern.getItem() != key.getItem()) {
            return false;
        }
        int damage = pattern.getItemDamage();
        if (damage != OreDictionary.WILDCARD_VALUE && damage != key.getDamage()) {
            return false;
        }
        NBTTagCompound tag = pattern.stackTagCompound;
        return tag == null || tag.equals(key.getTag());
    }

    /**
     * Returns the recipes whose output matches the pattern: same item, matching damage
     * (wildcard accepted) and NBT (a pattern without NBT accepts any material NBT). Used to
     * find real tool variants for an ore-dictionary tool placeholder.
     */
    default List<CraftRecipe> recipesMatchingOutput(ItemStack pattern) {
        if (pattern == null) {
            return Collections.emptyList();
        }
        ItemKey key = ItemKey.of(pattern);
        return key == null ? Collections.<CraftRecipe>emptyList() : recipesFor(key);
    }

    /** False while recipes are still being prepared or after preparation failed. */
    default boolean isReady() {
        return true;
    }

    /** Clear one-line text to show to an order while {@link #isReady()} is false. */
    default String getNotReadyReason() {
        return null;
    }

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
