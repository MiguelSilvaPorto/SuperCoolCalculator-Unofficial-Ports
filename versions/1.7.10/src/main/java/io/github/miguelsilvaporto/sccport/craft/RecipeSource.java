package io.github.miguelsilvaporto.sccport.craft;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.oredict.OreDictionary;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Gives the crafting recipes that produce an item. */
public interface RecipeSource {

    /** Returns all recipes whose output has the given key (item, damage and NBT; count ignored). */
    List<CraftRecipe> recipesFor(ItemKey output);

    /** Returns all recipes whose guaranteed output includes the given fluid. */
    default List<CraftRecipe> recipesForFluid(FluidKey fluid) {
        return Collections.emptyList();
    }

    /** Fluid keys that at least one recipe of this source produces. */
    default Set<FluidKey> fluidOutputKeys() {
        return Collections.emptySet();
    }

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
        return tag == null || key.sameTag(tag);
    }

    /** Groups output keys by item, so that a tool pattern does not look at every output. */
    static Map<Item, List<ItemKey>> keysByItem(Collection<ItemKey> outputs) {
        Map<Item, List<ItemKey>> result = new IdentityHashMap<Item, List<ItemKey>>();
        for (ItemKey key : outputs) {
            List<ItemKey> list = result.get(key.getItem());
            if (list == null) {
                list = new ArrayList<ItemKey>(2);
                result.put(key.getItem(), list);
            }
            list.add(key);
        }
        return result;
    }

    /** Groups output keys by item and damage, so matching one damage never scans the whole meta item. */
    static Map<Item, Map<Integer, List<ItemKey>>> keysByItemDamage(Collection<ItemKey> outputs) {
        Map<Item, Map<Integer, List<ItemKey>>> result = new IdentityHashMap<Item, Map<Integer, List<ItemKey>>>();
        for (ItemKey key : outputs) {
            Map<Integer, List<ItemKey>> byDamage = result.get(key.getItem());
            if (byDamage == null) {
                byDamage = new java.util.HashMap<Integer, List<ItemKey>>(4);
                result.put(key.getItem(), byDamage);
            }
            Integer damage = Integer.valueOf(key.getDamage());
            List<ItemKey> list = byDamage.get(damage);
            if (list == null) {
                list = new ArrayList<ItemKey>(2);
                byDamage.put(damage, list);
            }
            list.add(key);
        }
        return result;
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

    /** The kind known from the item's names alone; see {@link MissingKind}. */
    default MissingKind missingKindByName(ItemKey key) {
        return MissingKind.byName(key);
    }

    /** What it means for the player when a plan lacks this item. */
    default MissingKind missingKind(ItemKey key) {
        MissingKind named = missingKindByName(key);
        if (named != null) {
            return named;
        }
        ItemStack any = key.toStack(1);
        any.stackTagCompound = null;
        return recipesMatchingOutput(any).isEmpty() ? MissingKind.UNKNOWN : MissingKind.MADE_ELSEWHERE;
    }

    /** Why a plan lacks this item; one of the texts of {@link MissingReason}. */
    default String whyMissing(ItemKey key) {
        ItemStack any = key.toStack(1);
        any.stackTagCompound = null;
        return recipesMatchingOutput(any).isEmpty() ? MissingReason.RAW : MissingReason.NO_SOURCE;
    }

    /** False while recipes are still being prepared or after preparation failed. */
    default boolean isReady() {
        return true;
    }

    /** Clear one-line text to show to an order while {@link #isReady()} is false. */
    default String getNotReadyReason() {
        return null;
    }

    /** The unchanging recipes behind this source, to recognise results that were computed from them. */
    default RecipeSource content() {
        return this;
    }

    /**
     * Every output key this source has a recipe for. Sources that can be enumerated override this
     * so the availability index can be built once; the default keeps old test sources working.
     */
    default Set<ItemKey> outputKeys() {
        return Collections.emptySet();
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
