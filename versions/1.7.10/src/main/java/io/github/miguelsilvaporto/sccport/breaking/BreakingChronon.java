/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Chronon availability gate for the Chronon Overdrive. Chronon is produced by a Stellar Cradle
 * black hole, which registers a machine source here; the switch is also enabled when a pack adds
 * a crafting, smelting or Star Forge Chronon recipe.
 */
package io.github.miguelsilvaporto.sccport.breaking;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.item.crafting.IRecipe;

import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;
import io.github.miguelsilvaporto.sccport.forge.ForgeRecipe;
import io.github.miguelsilvaporto.sccport.forge.ForgeRecipes;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Item lookup and recipe-based availability check for Chronon. */
public final class BreakingChronon {

    private static volatile Boolean cached;
    private static final Set<String> SOURCES = Collections.synchronizedSet(new LinkedHashSet<String>());

    private BreakingChronon() {}

    /**
     * Registers a non-recipe source of Chronon (the Stellar Cradle black hole). The 1.7.3 source
     * was a machine reaction, not a crafting table recipe, so the recipe scan alone cannot see it.
     */
    public static void registerSource(String source) {
        if (source != null && !source.isEmpty()) {
            SOURCES.add(source);
            reset();
        }
    }

    public static boolean hasSource(String source) {
        return source != null && SOURCES.contains(source);
    }

    /** Clears registered machine sources; used by tests that must see the recipe-only state. */
    public static void clearSources() {
        SOURCES.clear();
        reset();
    }

    /** The Chronon item or null when it is not registered. */
    public static Item item() {
        try {
            Item direct = ForgeMaterials.CHRONON;
            if (direct != null) {
                return direct;
            }
        } catch (Throwable ignored) {
            // Fall through to the registry lookup.
        }
        try {
            Item item = Item.itemRegistry == null ? null : (Item) Item.itemRegistry.getObject("scc_unofficial:chronon");
            if (item == null && Item.itemRegistry != null) {
                item = (Item) Item.itemRegistry.getObject("scc:chronon");
            }
            return item;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static ItemKey key() {
        Item item = item();
        return item == null ? null : ItemKey.of(new ItemStack(item, 1, 0));
    }

    /**
     * True when Chronon exists and the port has a recipe or a registered machine source (the
     * Stellar Cradle black hole) for it. A pack/mod that adds a crafting, furnace or Star Forge
     * Chronon recipe enables it automatically too.
     */
    public static boolean obtainable() {
        Boolean value = cached;
        if (value == null) {
            value = Boolean.valueOf(computeObtainable());
            cached = value;
        }
        return value.booleanValue();
    }

    /** Drops the cached answer after recipe registration or in tests. */
    public static void reset() {
        cached = null;
    }

    private static boolean computeObtainable() {
        Item item = item();
        if (item == null) {
            return false;
        }
        if (!SOURCES.isEmpty()) {
            return true;
        }
        if (craftingMakes(item) || furnaceMakes(item) || forgeMakes(item)) {
            return true;
        }
        return false;
    }

    private static boolean craftingMakes(Item item) {
        try {
            for (Object entry : CraftingManager.getInstance()
                .getRecipeList()) {
                if (!(entry instanceof IRecipe)) {
                    continue;
                }
                ItemStack output = ((IRecipe) entry).getRecipeOutput();
                if (output != null && output.getItem() == item) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
            // Headless tests or an early lifecycle call: no crafting table yet.
        }
        return false;
    }

    private static boolean furnaceMakes(Item item) {
        try {
            Map<?, ?> smelting = FurnaceRecipes.smelting()
                .getSmeltingList();
            if (smelting != null) {
                for (Object output : smelting.values()) {
                    if (output instanceof ItemStack && ((ItemStack) output).getItem() == item) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
            // Headless tests or an early lifecycle call.
        }
        return false;
    }

    private static boolean forgeMakes(Item item) {
        try {
            for (ForgeRecipe recipe : ForgeRecipes.forging()) {
                ItemStack result = recipe.result();
                if (result != null && result.getItem() == item) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
            // Headless tests or an early lifecycle call.
        }
        return false;
    }
}
