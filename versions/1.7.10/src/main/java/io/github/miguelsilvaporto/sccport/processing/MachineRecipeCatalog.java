/*
 * Part of Super Cool Calculator (Unofficial Port).
 * One output index per machine type, built once and reused by every order. The heavy recipe
 * readers (furnace map, AE2 registry, GregTech recipe maps, EnderIO/Railcraft lists) are only
 * touched when an order is actually planned off the server thread, never while idle.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Cache of output indexes keyed by machine type. Safe for concurrent planner threads. */
public final class MachineRecipeCatalog {

    public static final String ASSEMBLY_LINE_LIST = "gregtech:gt.recipe.fakeAssemblylineProcess";

    private static final ConcurrentHashMap<String, MachineRecipeIndex> CACHE = new ConcurrentHashMap<String, MachineRecipeIndex>();
    private static final ConcurrentHashMap<String, List<TaughtRecipe>> TAUGHT = new ConcurrentHashMap<String, List<TaughtRecipe>>();
    private static final ConcurrentHashMap<String, Integer> BUILDS = new ConcurrentHashMap<String, Integer>();
    private static final ConcurrentHashMap<String, Integer> COUNTS = new ConcurrentHashMap<String, Integer>();
    private static final ConcurrentHashMap<String, MachineRecipeStats.ListStats> STATS = new ConcurrentHashMap<String, MachineRecipeStats.ListStats>();
    private static volatile Map<String, Object> gregTechMaps;
    private static volatile int gregTechRegistrySize = -1;
    private static volatile Map<ItemKey, String> everyOutput;
    private static final ConcurrentHashMap<Class<?>, Method> BACKEND_METHODS = new ConcurrentHashMap<Class<?>, Method>();
    private static final ConcurrentHashMap<Class<?>, Method> CATEGORY_METHODS = new ConcurrentHashMap<Class<?>, Method>();
    private static volatile Field allMapsField;
    private static volatile boolean allMapsFieldLookedUp;

    private MachineRecipeCatalog() {}

    /** Index of one machine type, built on first use and then reused. */
    public static MachineRecipeIndex indexFor(String machineType) {
        if (machineType == null || machineType.isEmpty()) {
            return MachineRecipeIndex.empty();
        }
        MachineRecipeIndex cached = CACHE.get(machineType);
        if (cached != null) {
            if (!isStale(machineType)) {
                return cached;
            }
            CACHE.remove(machineType, cached);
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
            if (io.github.miguelsilvaporto.sccport.forge.StarForgeTarget.TYPE.equals(machineType)) {
                return MachineRecipeIndex.of(io.github.miguelsilvaporto.sccport.forge.StarForgeTarget.recipes());
            }
            if (CauldronTarget.TYPE.equals(machineType) || KitchenOvenTarget.TYPE.equals(machineType)) {
                return MachineRecipeIndex.of(taughtRecipesFor(machineType));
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
                    COUNTS.put(
                        machineType,
                        Integer.valueOf(stats.raw() > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) stats.raw()));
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
            if (io.github.miguelsilvaporto.sccport.forge.StarForgeTarget.TYPE.equals(machineType)) {
                return io.github.miguelsilvaporto.sccport.forge.StarForgeTarget.recipes();
            }
            if (CauldronTarget.TYPE.equals(machineType)) {
                return CauldronTarget.recipes();
            }
            if (KitchenOvenTarget.TYPE.equals(machineType)) {
                return KitchenOvenTarget.recipes();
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
        int registrySize = gregTechRegistrySize();
        Map<String, Object> existing = gregTechMaps;
        if (existing != null && (registrySize < 0 || registrySize == gregTechRegistrySize)) {
            return existing;
        }
        synchronized (MachineRecipeCatalog.class) {
            registrySize = gregTechRegistrySize();
            if (gregTechMaps != null && (registrySize < 0 || registrySize == gregTechRegistrySize)) {
                return gregTechMaps;
            }
            Map<String, Object> maps = new LinkedHashMap<String, Object>();
            boolean foundField = false;
            try {
                Field allField = allMapsField();
                Object all = allField == null ? null : allField.get(null);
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
            gregTechRegistrySize = registrySize;
            return gregTechMaps;
        }
    }

    private static int gregTechRegistrySize() {
        try {
            Object all = gregTechAllMaps();
            return all instanceof Map ? ((Map<?, ?>) all).size() : -1;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    private static Object gregTechAllMaps() throws ReflectiveOperationException {
        Field field = allMapsField();
        return field == null ? null : field.get(null);
    }

    private static Field allMapsField() {
        if (allMapsFieldLookedUp) {
            return allMapsField;
        }
        synchronized (MachineRecipeCatalog.class) {
            if (allMapsFieldLookedUp) {
                return allMapsField;
            }
            try {
                Class<?> recipeMap = Class.forName("gregtech.api.recipe.RecipeMap");
                allMapsField = recipeMap.getField("ALL_RECIPE_MAPS");
                allMapsField.setAccessible(true);
            } catch (Throwable ignored) {
                allMapsField = null;
            }
            allMapsFieldLookedUp = true;
            return allMapsField;
        }
    }

    private static boolean isStale(String machineType) {
        if (machineType == null || !machineType.startsWith("gregtech:")) {
            return false;
        }
        Integer built = COUNTS.get(machineType);
        Object map = gregTechMaps().get(machineType);
        if (map == null) {
            return false;
        }
        if (built == null) {
            return true;
        }
        int now = mapRecipeCount(map);
        return now >= 0 && now != built.intValue();
    }

    private static int mapRecipeCount(Object map) {
        if (map == null) {
            return -1;
        }
        Object backend = cachedInvoke(map, "getBackend", BACKEND_METHODS);
        if (backend != null) {
            Object categories = cachedInvoke(backend, "getRecipeCategoryMap", CATEGORY_METHODS);
            if (categories instanceof Map) {
                int total = 0;
                boolean any = false;
                for (Object value : ((Map<?, ?>) categories).values()) {
                    if (value instanceof java.util.Collection) {
                        total += ((java.util.Collection<?>) value).size();
                        any = true;
                    }
                }
                if (any) {
                    return total;
                }
            }
        }
        Object all = GregTechRecipes.invoke(map, "getAllRecipes");
        return all instanceof java.util.Collection ? ((java.util.Collection<?>) all).size() : -1;
    }

    private static Object cachedInvoke(Object target, String name, ConcurrentHashMap<Class<?>, Method> cache) {
        if (target == null) {
            return null;
        }
        Class<?> type = target.getClass();
        Method method = cache.get(type);
        if (method == null) {
            try {
                method = type.getMethod(name);
                method.setAccessible(true);
            } catch (Throwable ignored) {
                return null;
            }
            Method previous = cache.putIfAbsent(type, method);
            if (previous != null) {
                method = previous;
            }
        }
        try {
            return method.invoke(target);
        } catch (Throwable ignored) {
            return null;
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

    /** True when any machine of the pack, on this network or not, gives this item. */
    static boolean madeSomewhere(ItemKey key) {
        return makerOf(key) != null;
    }

    /**
     * Type of a machine of the pack that gives this item, or null. Reads only the outputs of the lists, once. The
     * furnace comes first as everybody can build one, and machines that take finished things apart come last.
     */
    static String makerOf(ItemKey key) {
        Map<ItemKey, String> made = everyOutput;
        if (made == null) {
            synchronized (MachineRecipeCatalog.class) {
                made = everyOutput;
                if (made == null) {
                    made = new HashMap<ItemKey, String>();
                    for (TaughtRecipe recipe : MachineRecipeSource.furnaceRecipes()) {
                        made.put(recipe.output(), FurnaceMachineTarget.TYPE);
                    }
                    for (TaughtRecipe recipe : io.github.miguelsilvaporto.sccport.forge.StarForgeTarget.recipes()) {
                        addMaker(made, recipe.output(), io.github.miguelsilvaporto.sccport.forge.StarForgeTarget.TYPE);
                    }
                    for (Map.Entry<String, Object> map : gregTechMaps().entrySet()) {
                        try {
                            Set<ItemKey> outputs = new HashSet<ItemKey>();
                            GregTechRecipeReader.addOutputs(map.getValue(), outputs);
                            for (ItemKey output : outputs) {
                                addMaker(made, output, map.getKey());
                            }
                        } catch (RuntimeException | LinkageError error) {
                            SccPort.LOG.warn("Could not read the outputs of a machine recipe list", error);
                        }
                    }
                    everyOutput = made;
                }
            }
        }
        return made.get(ItemKey.of(new ItemStack(key.getItem(), 1, key.getDamage())));
    }

    /** The same for what counts as the same thing in the ore dictionary, such as the steel ingot of another mod. */
    static String makerOfKind(ItemKey key) {
        String maker = makerOf(key);
        if (maker != null) {
            return maker;
        }
        try {
            for (int id : net.minecraftforge.oredict.OreDictionary
                .getOreIDs(new ItemStack(key.getItem(), 1, key.getDamage()))) {
                for (ItemStack same : net.minecraftforge.oredict.OreDictionary
                    .getOres(net.minecraftforge.oredict.OreDictionary.getOreName(id))) {
                    maker = same == null || same.getItem() == null ? null : makerOf(ItemKey.of(same));
                    if (maker != null) {
                        return maker;
                    }
                }
            }
        } catch (RuntimeException | LinkageError e) {
            // Without an ore dictionary there is nothing that counts as the same.
        }
        return null;
    }

    static void addMaker(Map<ItemKey, String> made, ItemKey output, String type) {
        String known = made.get(output);
        if (known == null || takesApart(known) && !takesApart(type)) {
            made.put(output, type);
        }
    }

    private static boolean takesApart(String type) {
        String name = type.toLowerCase(java.util.Locale.ROOT);
        for (String part : new String[] { "macerator", "arcfurnace", "fluidextract", "disassembl", "unpack", "scrap",
            "recycl", "replicator", "massfab" }) {
            if (name.contains(part)) {
                return true;
            }
        }
        return false;
    }

    /** Drops every cached index, stats and interning pool (server start/stop, tests). */
    public static void clear() {
        CACHE.clear();
        TAUGHT.clear();
        BUILDS.clear();
        COUNTS.clear();
        STATS.clear();
        gregTechMaps = null;
        gregTechRegistrySize = -1;
        everyOutput = null;
        BACKEND_METHODS.clear();
        CATEGORY_METHODS.clear();
        MachineRecipeSource.clearGraphs();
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
