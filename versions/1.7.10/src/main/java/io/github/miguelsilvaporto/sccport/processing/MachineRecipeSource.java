/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Recipe source for machine orders: table recipes plus taught recipes, furnace recipes, AE2
 * Inscriber recipes and GregTech single-block recipes, all read through output indexes so a
 * planner never walks the full recipe list for every item.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.MissingKind;
import io.github.miguelsilvaporto.sccport.craft.MissingReason;
import io.github.miguelsilvaporto.sccport.craft.ReachabilitySource;
import io.github.miguelsilvaporto.sccport.craft.RecipeGraph;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Combines crafting-table recipes with indexed machine recipes (taught, furnace, AE2, GT). */
public final class MachineRecipeSource implements ReachabilitySource {

    private static final int REMEMBERED_GRAPHS = 4;
    /** Building a graph reads every recipe, so the last ones are kept for the next requests. */
    private static final Map<List<Object>, RecipeGraph> GRAPHS = new LinkedHashMap<List<Object>, RecipeGraph>(
        8,
        0.75F,
        true) {

        private static final long serialVersionUID = 1L;

        @Override
        protected boolean removeEldestEntry(Map.Entry<List<Object>, RecipeGraph> eldest) {
            return size() > REMEMBERED_GRAPHS;
        }
    };

    private final RecipeSource base;
    /** Graph of the last call and what it was made of; guarded by GRAPHS. */
    private List<Object> ownParts;
    private RecipeGraph ownGraph;
    private final List<TaughtRecipe> machineRecipes;
    private final MachineRecipeIndex directIndex;
    private volatile MachineRecipeIndex taughtIndex;
    private final String[] lazyMachineTypes;
    /** True for the source of a real network, which reads the lists of its machines from the game. */
    private final boolean lazy;

    public MachineRecipeSource(RecipeSource base, List<TaughtRecipe> machineRecipes) {
        this.base = base;
        List<TaughtRecipe> copy = new ArrayList<TaughtRecipe>();
        if (machineRecipes != null) {
            for (TaughtRecipe recipe : machineRecipes) {
                if (recipe != null) {
                    copy.add(recipe);
                }
            }
        }
        this.machineRecipes = Collections.unmodifiableList(copy);
        this.directIndex = MachineRecipeIndex.of(copy);
        this.taughtIndex = MachineRecipeIndex.empty();
        this.lazyMachineTypes = new String[0];
        this.lazy = false;
    }

    /** Direct constructor with an already-built index (used by tests and caches). */
    public MachineRecipeSource(RecipeSource base, MachineRecipeIndex index) {
        this.base = base;
        this.machineRecipes = Collections.emptyList();
        this.directIndex = index == null ? MachineRecipeIndex.empty() : index;
        this.taughtIndex = MachineRecipeIndex.empty();
        this.lazyMachineTypes = new String[0];
        this.lazy = false;
    }

    private MachineRecipeSource(RecipeSource base, List<String> machineTypes, List<TaughtRecipe> taught) {
        this.base = base;
        List<TaughtRecipe> copy = new ArrayList<TaughtRecipe>();
        if (taught != null) {
            for (TaughtRecipe recipe : taught) {
                if (recipe != null) {
                    copy.add(recipe);
                }
            }
        }
        this.machineRecipes = Collections.unmodifiableList(copy);
        this.directIndex = MachineRecipeIndex.empty();
        this.taughtIndex = null;
        List<String> types = new ArrayList<String>();
        if (machineTypes != null) {
            for (String type : machineTypes) {
                if (type != null && !type.isEmpty() && !types.contains(type)) {
                    types.add(type);
                }
            }
        }
        this.lazyMachineTypes = types.toArray(new String[types.size()]);
        this.lazy = true;
    }

    /**
     * Recipe source whose heavy machine-type indexes are resolved on first use (on worker
     * threads), never during network scanning or the server tick.
     */
    public static MachineRecipeSource lazy(RecipeSource base, Collection<String> machineTypes,
        List<TaughtRecipe> taught) {
        List<String> types = machineTypes == null ? Collections.<String>emptyList()
            : new ArrayList<String>(machineTypes);
        return new MachineRecipeSource(base, types, taught);
    }

    @Override
    public java.util.Set<ItemKey> outputKeys() {
        java.util.Set<ItemKey> keys = new java.util.LinkedHashSet<ItemKey>();
        if (base != null && base.isReady()) {
            keys.addAll(base.outputKeys());
        }
        keys.addAll(directIndex.outputKeys());
        MachineRecipeIndex taught = taughtIndex;
        if (taught == null && !machineRecipes.isEmpty()) {
            synchronized (this) {
                if (taughtIndex == null) {
                    taughtIndex = MachineRecipeIndex.of(machineRecipes);
                }
                taught = taughtIndex;
            }
        }
        if (taught != null) {
            keys.addAll(taught.outputKeys());
        }
        for (String type : lazyMachineTypes) {
            keys.addAll(
                MachineRecipeCatalog.indexFor(type)
                    .outputKeys());
        }
        return keys;
    }

    /**
     * All machine recipes of this source in the same order {@link #recipesFor} adds them:
     * taught/direct recipes, then each lazy machine type. Used to build the network availability
     * index without rebuilding the crafting-table part.
     */
    public List<CraftRecipe> extraRecipes() {
        List<CraftRecipe> result = new ArrayList<CraftRecipe>();
        result.addAll(directIndex.allRecipes());
        MachineRecipeIndex taught = taughtIndex;
        if (taught == null && !machineRecipes.isEmpty()) {
            synchronized (this) {
                if (taughtIndex == null) {
                    taughtIndex = MachineRecipeIndex.of(machineRecipes);
                }
                taught = taughtIndex;
            }
        }
        if (taught != null) {
            result.addAll(taught.allRecipes());
        }
        for (String type : lazyMachineTypes) {
            result.addAll(
                MachineRecipeCatalog.indexFor(type)
                    .allRecipes());
        }
        return result;
    }

    /** Graph of the table and machine recipes; null while the table recipes cannot be listed. */
    @Override
    public RecipeGraph recipeGraph() {
        RecipeSource table = base == null ? null : base.content();
        if (table != null && (!table.isReady() || table.outputKeys()
            .isEmpty())) {
            return null;
        }
        List<Object> parts = new ArrayList<Object>();
        parts.add(new Same(table));
        parts.add(new Same(machineRecipes.isEmpty() && directIndex.recipeCount() > 0 ? directIndex : null));
        for (TaughtRecipe recipe : machineRecipes) {
            parts.add(new Same(recipe));
        }
        for (String type : lazyMachineTypes) {
            parts.add(new Same(MachineRecipeCatalog.indexFor(type)));
        }
        synchronized (GRAPHS) {
            if (parts.equals(ownParts)) {
                return ownGraph;
            }
            RecipeGraph graph = GRAPHS.get(parts);
            if (graph == null) {
                List<CraftRecipe> recipes = new ArrayList<CraftRecipe>();
                if (table != null) {
                    for (ItemKey output : table.outputKeys()) {
                        addAll(recipes, table.recipesFor(output));
                    }
                }
                recipes.addAll(extraRecipes());
                graph = RecipeGraph.of(recipes);
                GRAPHS.put(parts, graph);
            }
            ownParts = parts;
            ownGraph = graph;
            return graph;
        }
    }

    /** Forgets every graph (server start and stop). */
    static void clearGraphs() {
        synchronized (GRAPHS) {
            GRAPHS.clear();
            RecipeGraph.forgetTools();
        }
    }

    /** Compares two parts of a source by identity. */
    private static final class Same {

        private final Object part;

        Same(Object part) {
            this.part = part;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(part);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Same && ((Same) other).part == part;
        }
    }

    @Override
    public List<CraftRecipe> recipesFor(ItemKey output) {
        List<CraftRecipe> result = new ArrayList<CraftRecipe>();
        if (base != null && base.isReady()) {
            List<CraftRecipe> table = base.recipesFor(output);
            if (table != null) {
                result.addAll(table);
            }
        }
        addAll(result, directIndex.recipesFor(output));
        MachineRecipeIndex taught = taughtIndex;
        if (taught == null && !machineRecipes.isEmpty()) {
            synchronized (this) {
                if (taughtIndex == null) {
                    taughtIndex = MachineRecipeIndex.of(machineRecipes);
                }
                taught = taughtIndex;
            }
        }
        if (taught != null) {
            addAll(result, taught.recipesFor(output));
        }
        for (String type : lazyMachineTypes) {
            addAll(
                result,
                MachineRecipeCatalog.indexFor(type)
                    .recipesFor(output));
        }
        return result;
    }

    @Override
    public List<CraftRecipe> recipesMatchingOutput(ItemStack pattern) {
        List<CraftRecipe> result = new ArrayList<CraftRecipe>();
        if (pattern == null || pattern.getItem() == null) {
            return result;
        }
        if (base != null && base.isReady()) {
            addAll(result, base.recipesMatchingOutput(pattern));
        }
        addAll(result, directIndex.recipesMatchingOutput(pattern));
        MachineRecipeIndex taught = taughtIndex;
        if (taught == null && !machineRecipes.isEmpty()) {
            synchronized (this) {
                if (taughtIndex == null) {
                    taughtIndex = MachineRecipeIndex.of(machineRecipes);
                }
                taught = taughtIndex;
            }
        }
        if (taught != null) {
            addAll(result, taught.recipesMatchingOutput(pattern));
        }
        for (String type : lazyMachineTypes) {
            addAll(
                result,
                MachineRecipeCatalog.indexFor(type)
                    .recipesMatchingOutput(pattern));
        }
        return result;
    }

    @Override
    public java.util.List<CraftRecipe> recipesForFluid(io.github.miguelsilvaporto.sccport.craft.FluidKey fluid) {
        List<CraftRecipe> result = new ArrayList<CraftRecipe>();
        if (base != null && base.isReady()) {
            addAll(result, base.recipesForFluid(fluid));
        }
        addAll(result, directIndex.recipesForFluid(fluid));
        MachineRecipeIndex taught = taughtIndex;
        if (taught == null && !machineRecipes.isEmpty()) {
            synchronized (this) {
                if (taughtIndex == null) {
                    taughtIndex = MachineRecipeIndex.of(machineRecipes);
                }
                taught = taughtIndex;
            }
        }
        if (taught != null) {
            addAll(result, taught.recipesForFluid(fluid));
        }
        for (String type : lazyMachineTypes) {
            addAll(
                result,
                MachineRecipeCatalog.indexFor(type)
                    .recipesForFluid(fluid));
        }
        return result;
    }

    @Override
    public java.util.Set<io.github.miguelsilvaporto.sccport.craft.FluidKey> fluidOutputKeys() {
        java.util.Set<io.github.miguelsilvaporto.sccport.craft.FluidKey> keys = new java.util.LinkedHashSet<io.github.miguelsilvaporto.sccport.craft.FluidKey>();
        if (base != null && base.isReady()) {
            keys.addAll(base.fluidOutputKeys());
        }
        keys.addAll(directIndex.fluidOutputKeys());
        MachineRecipeIndex taught = taughtIndex;
        if (taught == null && !machineRecipes.isEmpty()) {
            synchronized (this) {
                if (taughtIndex == null) {
                    taughtIndex = MachineRecipeIndex.of(machineRecipes);
                }
                taught = taughtIndex;
            }
        }
        if (taught != null) {
            keys.addAll(taught.fluidOutputKeys());
        }
        for (String type : lazyMachineTypes) {
            keys.addAll(
                MachineRecipeCatalog.indexFor(type)
                    .fluidOutputKeys());
        }
        return keys;
    }

    /** An item is only unknown when no table recipe and no machine of the whole pack makes it. */
    @Override
    public MissingKind missingKind(ItemKey key) {
        MissingKind kind = base == null ? ReachabilitySource.super.missingKind(key) : base.missingKind(key);
        if (kind == MissingKind.UNKNOWN
            && (!recipesMatchingOutput(new ItemStack(key.getItem(), 1, key.getDamage())).isEmpty()
                || lazy && MachineRecipeCatalog.madeSomewhere(key))) {
            return MissingKind.MADE_ELSEWHERE;
        }
        return kind;
    }

    @Override
    public String whyMissing(ItemKey key) {
        if (MissingReason.isGathered(key)) {
            return MissingReason.RAW;
        }
        String reason = ReachabilitySource.super.whyMissing(key);
        // An ingot has table recipes too, but only those that take its block or its nuggets apart.
        if (!lazy || MissingReason.NO_SOURCE.equals(reason) && missingKind(key) != MissingKind.RAW) {
            return reason;
        }
        String maker = MachineRecipeCatalog.makerOfKind(key);
        if (maker == null) {
            return reason;
        }
        return java.util.Arrays.asList(lazyMachineTypes)
            .contains(maker) ? MissingReason.NO_SOURCE : MissingReason.MACHINE + maker;
    }

    private static void addAll(List<CraftRecipe> target, List<CraftRecipe> source) {
        if (source == null || source.isEmpty()) {
            return;
        }
        for (CraftRecipe recipe : source) {
            if (recipe != null) {
                target.add(recipe);
            }
        }
    }

    @Override
    public boolean isReady() {
        return base == null || base.isReady();
    }

    @Override
    public String getNotReadyReason() {
        return base == null ? null : base.getNotReadyReason();
    }

    public List<TaughtRecipe> machineRecipes() {
        return machineRecipes;
    }

    public static List<TaughtRecipe> furnaceRecipes() {
        try {
            return fromFurnaceMap(
                net.minecraft.item.crafting.FurnaceRecipes.smelting()
                    .getSmeltingList());
        } catch (Throwable ignored) {
            // server not bootstrapped in unit tests or furnace list unavailable
            return new ArrayList<TaughtRecipe>();
        }
    }

    static List<TaughtRecipe> fromFurnaceMap(Map<?, ?> map) {
        List<TaughtRecipe> result = new ArrayList<TaughtRecipe>();
        if (map == null) {
            return result;
        }
        int index = 0;
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (!(entry.getKey() instanceof ItemStack) || !(entry.getValue() instanceof ItemStack)) {
                continue;
            }
            ItemStack input = ((ItemStack) entry.getKey()).copy();
            ItemStack output = ((ItemStack) entry.getValue()).copy();
            if (input.getItem() == null || output.getItem() == null || output.stackSize <= 0) {
                continue;
            }
            input.stackSize = 1;
            ItemKey inputKey = ItemKey.of(input);
            ItemKey outputKey = ItemKey.of(output);
            if (inputKey == null || outputKey == null) {
                continue;
            }
            List<RecipeIngredient> ingredients = new ArrayList<RecipeIngredient>();
            ingredients.add(new RecipeIngredient(inputKey, 1, false));
            result.add(
                new TaughtRecipe(
                    "furnace:" + (index++),
                    FurnaceMachineTarget.TYPE,
                    outputKey,
                    output.stackSize,
                    ingredients));
        }
        return result;
    }

    /**
     * All planable item-target views of the given GregTech machine types (uncached helper). Uses
     * every map in {@code RecipeMap.ALL_RECIPE_MAPS}; hidden real recipes are included, every
     * guaranteed output is a target and alternative inputs become concrete variants.
     */
    public static List<TaughtRecipe> gregTechRecipes(java.util.Set<String> machineTypes) {
        if (machineTypes == null || machineTypes.isEmpty()) {
            return Collections.emptyList();
        }
        List<TaughtRecipe> result = new ArrayList<TaughtRecipe>();
        for (String type : machineTypes) {
            if (GregTechRecipes.isAssemblyLineType(type)) {
                for (TaughtRecipe recipe : MachineRecipeCatalog.taughtRecipesFor(type)) {
                    if (recipe != null && recipe.usable() && machineTypes.contains(recipe.machineType())) {
                        result.add(recipe);
                    }
                }
            }
        }
        try {
            java.util.Map<String, Object> maps = MachineRecipeCatalog.gregTechMaps();
            for (String machineType : machineTypes) {
                if (machineType == null || !machineType.startsWith("gregtech:")) {
                    continue;
                }
                Object map = maps.get(machineType);
                if (map == null) {
                    continue;
                }
                if (GregTechRecipes.isAssemblyLineMap(map)) {
                    continue;
                }
                MachineRecipeReadResult read = GregTechRecipeReader.readMap(map);
                for (MachineRecipe model : read.models()) {
                    if (!model.hasGuaranteedItemOutput()) {
                        continue;
                    }
                    for (TaughtRecipe recipe : MachineRecipeViews.taughtRecipes(model)) {
                        if (recipe != null && recipe.usable() && machineTypes.contains(recipe.machineType())) {
                            result.add(recipe);
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
            // GregTech is optional; no recipes if it is absent
        }
        return result;
    }

    /** Deduplicates machine recipes by id and output while preserving order. */
    public static List<TaughtRecipe> merge(List<TaughtRecipe>... lists) {
        List<TaughtRecipe> result = new ArrayList<TaughtRecipe>();
        Map<String, Boolean> seen = new LinkedHashMap<String, Boolean>();
        if (lists != null) {
            for (List<TaughtRecipe> list : lists) {
                if (list == null) {
                    continue;
                }
                for (TaughtRecipe recipe : list) {
                    if (recipe == null) {
                        continue;
                    }
                    String key = recipe.id() + "\u0000" + recipe.machineType() + "\u0000" + recipe.output();
                    if (!seen.containsKey(key)) {
                        seen.put(key, Boolean.TRUE);
                        result.add(recipe);
                    }
                }
            }
        }
        return result;
    }
}
