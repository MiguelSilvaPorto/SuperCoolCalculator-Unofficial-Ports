/*
 * Part of Super Cool Calculator (Unofficial Port).
 * One output index per machine type, built once and reused by every order. The heavy recipe
 * readers (furnace map, AE2 registry, GregTech recipe maps, EnderIO/Railcraft lists) are only
 * touched when an order is actually planned off the server thread, never while idle.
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

import io.github.miguelsilvaporto.sccport.SccPort;

/** Cache of output indexes keyed by machine type. Safe for concurrent planner threads. */
public final class MachineRecipeCatalog {

    public static final String ASSEMBLY_LINE_LIST = "gregtech:gt.recipe.fakeAssemblylineProcess";

    private static final ConcurrentHashMap<String, MachineRecipeIndex> CACHE = new ConcurrentHashMap<String, MachineRecipeIndex>();
    private static final ConcurrentHashMap<String, List<TaughtRecipe>> TAUGHT = new ConcurrentHashMap<String, List<TaughtRecipe>>();
    private static final ConcurrentHashMap<String, Integer> BUILDS = new ConcurrentHashMap<String, Integer>();
    private static final ConcurrentHashMap<String, MachineRecipeStats.ListStats> STATS = new ConcurrentHashMap<String, MachineRecipeStats.ListStats>();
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
        try {
            if (FurnaceMachineTarget.TYPE.equals(machineType)) {
                return MachineRecipeIndex.of(MachineRecipeSource.furnaceRecipes());
            }
            if (Ae2InscriberTarget.MACHINE_TYPE.equals(machineType)) {
                return MachineRecipeIndex.of(Ae2InscriberRecipes.recipes());
            }
            if (machineType.startsWith("gregtech:")) {
                if (GregTechRecipes.isAssemblyLineType(machineType)) {
                    return MachineRecipeIndex.of(taughtRecipesFor(machineType));
                }
                Object map = gregTechMaps().get(machineType);
                if (map != null) {
                    if (GregTechRecipes.isAssemblyLineMap(map)) {
                        return MachineRecipeIndex.of(taughtRecipesFor(machineType));
                    }
                    MachineRecipeReadResult result = GregTechRecipeReader.readMap(map);
                    MachineRecipeStats.ListStats stats = result.stats();
                    STATS.put(machineType, stats);
                    SccPort.LOG.info("Machine recipes {}: {}", machineType, stats.summary());
                    if (stats.assemblyLineRecipes() > 0L) {
                        SccPort.LOG.warn(
                            "Assembly line recipes {} read, {} supported: data stick/output lookup and one input bus per ordered input are required, so they stay unsupported",
                            Long.valueOf(stats.assemblyLineRecipes()),
                            Long.valueOf(stats.assemblyLineSupported()));
                    }
                    return MachineRecipeIndex.ofModels(result.models());
                }
            }
            if (EnderIoRecipeReader.isSupported(machineType)) {
                MachineRecipeReadResult result = EnderIoRecipeReader.read(machineType);
                MachineRecipeStats.ListStats stats = result.stats();
                STATS.put(machineType, stats);
                SccPort.LOG.info("Machine recipes {}: {}", machineType, stats.summary());
                return MachineRecipeIndex.ofModels(result.models());
            }
            if (RailcraftRecipeReader.isSupported(machineType)) {
                MachineRecipeReadResult result = RailcraftRecipeReader.read(machineType);
                MachineRecipeStats.ListStats stats = result.stats();
                STATS.put(machineType, stats);
                SccPort.LOG.info("Machine recipes {}: {}", machineType, stats.summary());
                return MachineRecipeIndex.ofModels(result.models());
            }
        } catch (Throwable error) {
            SccPort.LOG.warn("Could not build machine recipe index for " + machineType, error);
        }
        return MachineRecipeIndex.empty();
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
                    if (GregTechRecipes.isAssemblyLineMap(map)) {
                        return new ArrayList<TaughtRecipe>(GregTechRecipes.assemblyLineRecipes(machineType));
                    }
                    return new ArrayList<TaughtRecipe>(GregTechRecipes.recipes(map));
                }
            }
        } catch (Throwable ignored) {
            // optional mod recipe registries must never break an order
        }
        return Collections.emptyList();
    }

    static Map<String, Object> gregTechMaps() {
        Map<String, Object> existing = gregTechMaps;
        if (existing != null) {
            return existing;
        }
        synchronized (MachineRecipeCatalog.class) {
            if (gregTechMaps != null) {
                return gregTechMaps;
            }
            Map<String, Object> maps = new LinkedHashMap<String, Object>();
            boolean foundField = false;
            try {
                Class<?> recipeMap = Class.forName("gregtech.api.recipe.RecipeMap");
                Field allField = recipeMap.getField("ALL_RECIPE_MAPS");
                Object all = allField.get(null);
                if (all instanceof Map) {
                    foundField = true;
                    for (Map.Entry<?, ?> entry : new ArrayList<Map.Entry<?, ?>>(((Map<?, ?>) all).entrySet())) {
                        Object value = entry.getValue();
                        if (value == null) {
                            continue;
                        }
                        String type = GregTechRecipes.machineType(value);
                        if (type.isEmpty() && entry.getKey() != null) {
                            type = "gregtech:" + entry.getKey();
                        }
                        if (!type.isEmpty() && !maps.containsKey(type)) {
                            maps.put(type, value);
                        }
                    }
                }
            } catch (Throwable ignored) {
                // GregTech is optional, or an older version has only the static RecipeMaps fields.
            }
            if (!foundField && maps.isEmpty()) {
                maps = legacyRecipeMaps();
            }
            gregTechMaps = Collections.unmodifiableMap(maps);
            return gregTechMaps;
        }
    }

    private static Map<String, Object> legacyRecipeMaps() {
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
            // GregTech absent
        }
        return maps;
    }

    /** Drops every cached index, stats and interning pool (server start/stop, tests). */
    public static void clear() {
        CACHE.clear();
        TAUGHT.clear();
        BUILDS.clear();
        STATS.clear();
        gregTechMaps = null;
        GregTechRecipeReader.clearCaches();
    }

    /** Exact stats of one already read list, or null when it has not been read. */
    public static MachineRecipeStats.ListStats listStats(String machineType) {
        return machineType == null ? null : STATS.get(machineType);
    }

    /**
     * Aggregate status for {@code /scc status}. Only cached list stats and the recipe-map
     * registry are read; no recipe list is touched here.
     */
    public static MachineRecipeStats.Summary status() {
        int known = gregTechMaps().size() + EnderIoRecipeReader.knownListCount()
            + RailcraftRecipeReader.knownListCount();
        return MachineRecipeStats.summary(known, STATS.values());
    }

    /** Visible for tests: how often an index of this machine type was built. */
    static int buildCount(String machineType) {
        Integer count = BUILDS.get(machineType);
        return count == null ? 0 : count.intValue();
    }

    static boolean isCached(String machineType) {
        return machineType != null && CACHE.containsKey(machineType);
    }

    /** Visible for tests: known recipe list names without reading any list. */
    public static List<String> knownListNames() {
        List<String> names = new ArrayList<String>(gregTechMaps().keySet());
        if (EnderIoRecipeReader.knownListCount() > 0) {
            names.add(EnderIoRecipeReader.ALLOY_SMELTER);
            names.add(EnderIoRecipeReader.SAG_MILL);
            names.add(EnderIoRecipeReader.VAT);
        }
        if (RailcraftRecipeReader.knownListCount() > 0) {
            names.add(RailcraftRecipeReader.COKE_OVEN);
            names.add(RailcraftRecipeReader.BLAST_FURNACE);
        }
        return names;
    }
}
