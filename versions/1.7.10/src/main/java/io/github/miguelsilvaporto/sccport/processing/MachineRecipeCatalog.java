/*
 * Part of Super Cool Calculator (Unofficial Port).
 * One output index per machine type, built once and reused by every order. The heavy recipe
 * readers (furnace map, AE2 registry, GregTech recipe maps) are only touched when an order is
 * actually planned off the server thread, never while idle.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Cache of output indexes keyed by machine type. Safe for concurrent planner threads. */
public final class MachineRecipeCatalog {

    private static final ConcurrentHashMap<String, MachineRecipeIndex> CACHE = new ConcurrentHashMap<String, MachineRecipeIndex>();
    private static final ConcurrentHashMap<String, List<TaughtRecipe>> TAUGHT = new ConcurrentHashMap<String, List<TaughtRecipe>>();
    private static final ConcurrentHashMap<String, Integer> BUILDS = new ConcurrentHashMap<String, Integer>();
    private static volatile Map<String, Object> gregTechMaps;

    private MachineRecipeCatalog() {}

    /** Index of one machine type, built on first use and then reused. */
    public static MachineRecipeIndex indexFor(String machineType) {
        if (machineType == null || machineType.isEmpty()) {
            return MachineRecipeIndex.empty();
        }
        MachineRecipeIndex cached = CACHE.get(machineType);
        if (cached != null) {
            return cached;
        }
        MachineRecipeIndex built = CACHE.computeIfAbsent(machineType, type -> {
            Integer count = BUILDS.get(type);
            BUILDS.put(type, Integer.valueOf(count == null ? 1 : count.intValue() + 1));
            return build(type);
        });
        return built == null ? MachineRecipeIndex.empty() : built;
    }

    private static MachineRecipeIndex build(String machineType) {
        return MachineRecipeIndex.of(taughtRecipesFor(machineType));
    }

    /** All machine recipes of one type as order models, built once. */
    public static List<TaughtRecipe> taughtRecipesFor(String machineType) {
        if (machineType == null || machineType.isEmpty()) {
            return Collections.emptyList();
        }
        List<TaughtRecipe> cached = TAUGHT.get(machineType);
        if (cached != null) {
            return cached;
        }
        List<TaughtRecipe> built = TAUGHT.computeIfAbsent(machineType, MachineRecipeCatalog::readTaught);
        return built == null ? Collections.<TaughtRecipe>emptyList() : built;
    }

    private static List<TaughtRecipe> readTaught(String machineType) {
        try {
            if (FurnaceMachineTarget.TYPE.equals(machineType)) {
                return new ArrayList<TaughtRecipe>(MachineRecipeSource.furnaceRecipes());
            }
            if (Ae2InscriberTarget.MACHINE_TYPE.equals(machineType)) {
                return new ArrayList<TaughtRecipe>(Ae2InscriberRecipes.recipes());
            }
            if (machineType.startsWith("gregtech:")) {
                if (GregTechRecipes.isAssemblyLineType(machineType)) {
                    return new ArrayList<TaughtRecipe>(GregTechRecipes.assemblyLineRecipes(machineType));
                }
                Object map = gregTechMaps().get(machineType);
                if (map != null) {
                    return new ArrayList<TaughtRecipe>(GregTechRecipes.recipes(map));
                }
            }
        } catch (Throwable ignored) {
            // optional mod recipe registries must never break an order
        }
        return Collections.emptyList();
    }

    private static Map<String, Object> gregTechMaps() {
        Map<String, Object> existing = gregTechMaps;
        if (existing != null) {
            return existing;
        }
        synchronized (MachineRecipeCatalog.class) {
            if (gregTechMaps != null) {
                return gregTechMaps;
            }
            Map<String, Object> maps = new LinkedHashMap<String, Object>();
            try {
                Class<?> recipeMaps = Class.forName("gregtech.api.recipe.RecipeMaps");
                for (Field field : recipeMaps.getFields()) {
                    if (!Modifier.isStatic(field.getModifiers())) {
                        continue;
                    }
                    if (field.getType() == null || !field.getType()
                        .getName()
                        .equals("gregtech.api.recipe.RecipeMap")) {
                        continue;
                    }
                    Object map = field.get(null);
                    if (map == null) {
                        continue;
                    }
                    String type = GregTechRecipes.machineType(map);
                    if (!type.isEmpty() && !maps.containsKey(type)) {
                        maps.put(type, map);
                    }
                }
            } catch (Throwable ignored) {
                // GregTech is optional
            }
            gregTechMaps = maps;
            return maps;
        }
    }

    /** Drops every cached index (server start/stop, tests). */
    public static void clear() {
        CACHE.clear();
        TAUGHT.clear();
        BUILDS.clear();
        gregTechMaps = null;
    }

    /** Visible for tests: how often an index of this machine type was built. */
    static int buildCount(String machineType) {
        Integer count = BUILDS.get(machineType);
        return count == null ? 0 : count.intValue();
    }

    static boolean isCached(String machineType) {
        return machineType != null && CACHE.containsKey(machineType);
    }
}
