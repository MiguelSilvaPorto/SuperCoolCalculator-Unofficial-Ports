package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.diagnostics.SccLog;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.storage.StorageAccess;

/** Finds the ME networks a network may order from, and keeps errors of AE2 away from the orders. */
final class OutsideCrafters {

    /** One recipe object for each kind: prepared recipe graphs are recognised by their recipes. */
    private static final Map<ItemKey, TaughtRecipe> RECIPES = new ConcurrentHashMap<ItemKey, TaughtRecipe>();
    private static final int REMEMBERED = 16384;

    private OutsideCrafters() {}

    /** The ME networks behind the connectors of this network, or null when there cannot be any. */
    static OutsideCrafter of(World world, NetworkView view) {
        if (world == null || view == null || !StorageAccess.hasMeNetworks()) {
            return null;
        }
        final OutsideCrafter found = new Ae2Crafter(world, view.storages());
        return new OutsideCrafter() {

            @Override
            public Collection<ItemKey> craftables() {
                try {
                    return found.craftables();
                } catch (RuntimeException e) {
                    report(e);
                } catch (LinkageError e) {
                    report(e);
                }
                return Collections.emptyList();
            }

            @Override
            public Order begin(ItemKey key, long amount) {
                try {
                    return found.begin(key, amount);
                } catch (RuntimeException e) {
                    report(e);
                } catch (LinkageError e) {
                    report(e);
                }
                return null;
            }
        };
    }

    static void report(Throwable error) {
        SccLog.warning(SccLog.Part.PROCESSING, "Applied Energistics 2 could not answer an order", error);
    }

    /** "The ME network builds it", as recipes without ingredients. */
    static List<TaughtRecipe> recipes(OutsideCrafter crafter) {
        if (crafter == null) {
            return Collections.emptyList();
        }
        List<TaughtRecipe> recipes = new ArrayList<TaughtRecipe>();
        if (RECIPES.size() > REMEMBERED) {
            RECIPES.clear();
        }
        for (ItemKey key : crafter.craftables()) {
            TaughtRecipe recipe = RECIPES.get(key);
            if (recipe == null) {
                recipe = TaughtRecipe.of(
                    OutsideCrafter.AE2,
                    OutsideCrafter.AE2,
                    key.toStack(1),
                    Collections.<RecipeIngredient>emptyList());
                RECIPES.put(key, recipe);
            }
            recipes.add(recipe);
        }
        return recipes;
    }

    static void clear() {
        RECIPES.clear();
    }
}
