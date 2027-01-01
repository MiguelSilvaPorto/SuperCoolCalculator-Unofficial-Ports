/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Immutable output index of machine recipes: every machine type is indexed once instead of
 * walking all recipes for every item of a plan (SCC 1.7.3 RecipeBook stores recipes by output).
 * Compact MachineRecipe models keep one object per original recipe; CraftRecipe views are
 * materialized lazily for the output actually queried, so multi-output recipes share inputs.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Recipes of one or more machine types indexed by output key. Immutable and thread-safe. */
public final class MachineRecipeIndex implements RecipeSource {

    private final Map<ItemKey, List<CraftRecipe>> byOutput;
    private final Map<FluidKey, List<CraftRecipe>> byFluidRecipe;
    private final int baseSize;
    private final List<MachineRecipe> models;
    private final Map<ItemKey, List<MachineRecipe>> modelsByOutput;
    private final Map<FluidKey, List<MachineRecipe>> modelsByFluid;
    private final Set<ItemKey> outputKeys;
    private final Map<Item, List<ItemKey>> keysByItem;
    private final Map<Item, Map<Integer, List<ItemKey>>> keysByItemDamage;
    private final int itemTargetCount;
    private final ConcurrentHashMap<ItemKey, List<CraftRecipe>> materialized = new ConcurrentHashMap<ItemKey, List<CraftRecipe>>();
    private final ConcurrentHashMap<FluidKey, List<CraftRecipe>> fluidMaterialized = new ConcurrentHashMap<FluidKey, List<CraftRecipe>>();

    private MachineRecipeIndex(Map<ItemKey, List<CraftRecipe>> byOutput, Map<FluidKey, List<CraftRecipe>> byFluidRecipe,
        int baseSize, List<MachineRecipe> models, Map<ItemKey, List<MachineRecipe>> modelsByOutput,
        Map<FluidKey, List<MachineRecipe>> modelsByFluid, int itemTargetCount) {
        this.byOutput = byOutput;
        this.byFluidRecipe = byFluidRecipe == null ? Collections.<FluidKey, List<CraftRecipe>>emptyMap()
            : Collections.unmodifiableMap(byFluidRecipe);
        this.baseSize = baseSize;
        this.models = models == null ? Collections.<MachineRecipe>emptyList()
            : Collections.unmodifiableList(new ArrayList<MachineRecipe>(models));
        this.modelsByOutput = modelsByOutput == null ? Collections.<ItemKey, List<MachineRecipe>>emptyMap()
            : Collections.unmodifiableMap(modelsByOutput);
        this.modelsByFluid = modelsByFluid == null ? Collections.<FluidKey, List<MachineRecipe>>emptyMap()
            : Collections.unmodifiableMap(modelsByFluid);
        this.itemTargetCount = Math.max(0, itemTargetCount);
        Set<ItemKey> keys = new LinkedHashSet<ItemKey>(byOutput.keySet());
        keys.addAll(this.modelsByOutput.keySet());
        this.outputKeys = Collections.unmodifiableSet(keys);
        this.keysByItem = RecipeSource.keysByItem(keys);
        this.keysByItemDamage = RecipeSource.keysByItemDamage(keys);
    }

    public static MachineRecipeIndex of(List<TaughtRecipe> recipes) {
        Map<ItemKey, List<CraftRecipe>> map = new LinkedHashMap<ItemKey, List<CraftRecipe>>();
        Map<FluidKey, List<CraftRecipe>> fluids = new LinkedHashMap<FluidKey, List<CraftRecipe>>();
        int count = 0;
        if (recipes != null) {
            for (TaughtRecipe recipe : recipes) {
                CraftRecipe converted = MachineRecipes.toCraftRecipe(recipe);
                if (converted == null) {
                    continue;
                }
                ItemKey output = converted.getOutputKey();
                if (output != null) {
                    List<CraftRecipe> list = map.get(output);
                    if (list == null) {
                        list = new ArrayList<CraftRecipe>(2);
                        map.put(output, list);
                    }
                    list.add(converted);
                } else if (converted.getFluidOutputs()
                    .isEmpty()) {
                        continue;
                    }
                for (FluidKey fluid : converted.getFluidOutputs()
                    .keySet()) {
                    List<CraftRecipe> fluidList = fluids.get(fluid);
                    if (fluidList == null) {
                        fluidList = new ArrayList<CraftRecipe>(2);
                        fluids.put(fluid, fluidList);
                    }
                    fluidList.add(converted);
                }
                count++;
            }
        }
        for (Map.Entry<ItemKey, List<CraftRecipe>> entry : map.entrySet()) {
            entry.setValue(Collections.unmodifiableList(entry.getValue()));
        }
        for (Map.Entry<FluidKey, List<CraftRecipe>> entry : fluids.entrySet()) {
            entry.setValue(Collections.unmodifiableList(entry.getValue()));
        }
        return new MachineRecipeIndex(
            Collections.unmodifiableMap(map),
            Collections.unmodifiableMap(fluids),
            count,
            null,
            null,
            null,
            0);
    }

    /**
     * Builds the compact index from recipe models. A recipe with several guaranteed outputs
     * appears under each output key as a reference to the same model object; concrete
     * CraftRecipe views are only made when that output is actually asked for.
     */
    public static MachineRecipeIndex ofModels(List<MachineRecipe> models) {
        if (models == null || models.isEmpty()) {
            return empty();
        }
        Map<ItemKey, List<MachineRecipe>> byItem = new LinkedHashMap<ItemKey, List<MachineRecipe>>();
        Map<FluidKey, List<MachineRecipe>> byFluid = new LinkedHashMap<FluidKey, List<MachineRecipe>>();
        int targets = 0;
        for (MachineRecipe model : models) {
            if (model == null) {
                continue;
            }
            int outputLength = model.itemOutputCount();
            for (int i = 0; i < outputLength; i++) {
                MachineRecipe.ItemOutput output = model.itemOutput(i);
                if (!output.guaranteed()) {
                    continue;
                }
                ItemKey key = output.item();
                boolean duplicate = false;
                for (int previous = 0; previous < i; previous++) {
                    MachineRecipe.ItemOutput earlier = model.itemOutput(previous);
                    if (earlier.guaranteed() && key.equals(earlier.item())) {
                        duplicate = true;
                        break;
                    }
                }
                if (duplicate) {
                    continue;
                }
                addModel(byItem, key, model);
                targets++;
            }
            int fluidLength = model.fluidOutputCount();
            for (int i = 0; i < fluidLength; i++) {
                MachineRecipe.FluidOutput output = model.fluidOutput(i);
                FluidKey key = output.fluid();
                boolean duplicate = false;
                for (int previous = 0; previous < i; previous++) {
                    if (key.equals(
                        model.fluidOutput(previous)
                            .fluid())) {
                        duplicate = true;
                        break;
                    }
                }
                if (!duplicate) {
                    addModel(byFluid, key, model);
                }
            }
        }
        for (Map.Entry<ItemKey, List<MachineRecipe>> entry : byItem.entrySet()) {
            entry.setValue(Collections.unmodifiableList(entry.getValue()));
        }
        for (Map.Entry<FluidKey, List<MachineRecipe>> entry : byFluid.entrySet()) {
            entry.setValue(Collections.unmodifiableList(entry.getValue()));
        }
        return new MachineRecipeIndex(
            Collections.<ItemKey, List<CraftRecipe>>emptyMap(),
            Collections.<FluidKey, List<CraftRecipe>>emptyMap(),
            0,
            models,
            byItem,
            byFluid,
            targets);
    }

    private static <K> void addModel(Map<K, List<MachineRecipe>> map, K key, MachineRecipe model) {
        if (key == null) {
            return;
        }
        List<MachineRecipe> list = map.get(key);
        if (list == null) {
            list = new ArrayList<MachineRecipe>(2);
            map.put(key, list);
        }
        list.add(model);
    }

    public static MachineRecipeIndex empty() {
        return new MachineRecipeIndex(
            Collections.<ItemKey, List<CraftRecipe>>emptyMap(),
            Collections.<FluidKey, List<CraftRecipe>>emptyMap(),
            0,
            null,
            null,
            null,
            0);
    }

    @Override
    public Set<ItemKey> outputKeys() {
        return outputKeys;
    }

    /** Every recipe of this index, grouped by output in map order. */
    public List<CraftRecipe> allRecipes() {
        List<CraftRecipe> result = new ArrayList<CraftRecipe>(recipeCount());
        java.util.Set<CraftRecipe> seen = java.util.Collections
            .newSetFromMap(new java.util.IdentityHashMap<CraftRecipe, Boolean>());
        for (List<CraftRecipe> list : byOutput.values()) {
            for (CraftRecipe recipe : list) {
                if (seen.add(recipe)) {
                    result.add(recipe);
                }
            }
        }
        for (List<CraftRecipe> list : byFluidRecipe.values()) {
            for (CraftRecipe recipe : list) {
                if (recipe != null && recipe.getOutputKey() == null && seen.add(recipe)) {
                    result.add(recipe);
                }
            }
        }
        for (ItemKey output : modelsByOutput.keySet()) {
            result.addAll(modelViews(output));
        }
        for (MachineRecipe model : models) {
            if (model != null && !model.hasGuaranteedItemOutput()) {
                FluidKey fluid = firstGuaranteedFluid(model);
                if (fluid != null) {
                    result.addAll(MachineRecipeViews.craftFluidRecipes(model, fluid));
                }
            }
        }
        return result;
    }

    private static FluidKey firstGuaranteedFluid(MachineRecipe model) {
        for (MachineRecipe.FluidOutput output : model.fluidOutputs()) {
            if (output.guaranteed()) {
                return output.fluid();
            }
        }
        return null;
    }

    @Override
    public List<CraftRecipe> recipesForFluid(FluidKey fluid) {
        if (fluid == null) {
            return Collections.emptyList();
        }
        List<CraftRecipe> base = byFluidRecipe.get(fluid);
        List<CraftRecipe> built = null;
        List<MachineRecipe> modelsFor = modelsByFluid.get(fluid);
        if (modelsFor != null && !modelsFor.isEmpty()) {
            built = fluidMaterialized.get(fluid);
            if (built == null) {
                try {
                    built = fluidMaterialized.computeIfAbsent(fluid, key -> {
                        List<CraftRecipe> views = new ArrayList<CraftRecipe>();
                        for (MachineRecipe model : modelsFor) {
                            views.addAll(MachineRecipeViews.craftFluidRecipes(model, key));
                        }
                        return Collections.unmodifiableList(views);
                    });
                } catch (Throwable ignored) {
                    built = Collections.emptyList();
                }
            }
        }
        if ((base == null || base.isEmpty()) && (built == null || built.isEmpty())) {
            return Collections.emptyList();
        }
        List<CraftRecipe> result = new ArrayList<CraftRecipe>(
            (base == null ? 0 : base.size()) + (built == null ? 0 : built.size()));
        if (base != null) {
            result.addAll(base);
        }
        if (built != null) {
            result.addAll(built);
        }
        return result;
    }

    @Override
    public Set<FluidKey> fluidOutputKeys() {
        Set<FluidKey> keys = new LinkedHashSet<FluidKey>(byFluidRecipe.keySet());
        keys.addAll(modelsByFluid.keySet());
        return Collections.unmodifiableSet(keys);
    }

    @Override
    public List<CraftRecipe> recipesFor(ItemKey output) {
        if (output == null) {
            return Collections.emptyList();
        }
        List<CraftRecipe> base = byOutput.get(output);
        List<CraftRecipe> views = modelsByOutput.containsKey(output) ? modelViews(output) : null;
        if ((base == null || base.isEmpty()) && (views == null || views.isEmpty())) {
            return Collections.emptyList();
        }
        List<CraftRecipe> result = new ArrayList<CraftRecipe>(
            (base == null ? 0 : base.size()) + (views == null ? 0 : views.size()));
        if (base != null) {
            result.addAll(base);
        }
        if (views != null) {
            result.addAll(views);
        }
        return result;
    }

    private List<CraftRecipe> modelViews(final ItemKey output) {
        if (output == null) {
            return Collections.emptyList();
        }
        List<MachineRecipe> indexed = modelsByOutput.get(output);
        if (indexed == null || indexed.isEmpty()) {
            return Collections.emptyList();
        }
        List<CraftRecipe> cached = materialized.get(output);
        if (cached != null) {
            return cached;
        }
        List<CraftRecipe> built;
        try {
            built = materialized.computeIfAbsent(output, key -> {
                List<CraftRecipe> views = new ArrayList<CraftRecipe>();
                for (MachineRecipe model : indexed) {
                    views.addAll(MachineRecipeViews.craftRecipes(model, key));
                }
                return Collections.unmodifiableList(views);
            });
        } catch (Throwable ignored) {
            built = Collections.emptyList();
        }
        return built;
    }

    @Override
    public List<CraftRecipe> recipesMatchingOutput(ItemStack pattern) {
        if (pattern == null || pattern.getItem() == null) {
            return Collections.emptyList();
        }
        List<CraftRecipe> result = new ArrayList<CraftRecipe>();
        List<ItemKey> keys;
        if (pattern.getItemDamage() == net.minecraftforge.oredict.OreDictionary.WILDCARD_VALUE) {
            keys = keysByItem.get(pattern.getItem());
        } else {
            Map<Integer, List<ItemKey>> byDamage = keysByItemDamage.get(pattern.getItem());
            keys = byDamage == null ? null : byDamage.get(Integer.valueOf(pattern.getItemDamage()));
        }
        if (keys != null) {
            for (ItemKey key : keys) {
                if (RecipeSource.patternMatches(pattern, key)) {
                    result.addAll(recipesFor(key));
                }
            }
        }
        return result;
    }

    @Override
    public boolean isReady() {
        return true;
    }

    /** Number of planner target views (machine recipes converted to CraftRecipe). */
    public int recipeCount() {
        return baseSize + itemTargetCount;
    }

    /** Number of raw models stored by the compact path. */
    public int modelCount() {
        return models.size();
    }

    public int itemTargetCount() {
        return itemTargetCount;
    }

    /** All accepted models, including fluid-only and chance-only display models. */
    public List<MachineRecipe> models() {
        return models;
    }

    /** Models producing the given fluid, including item+fluid recipes and fluid-only recipes. */
    public List<MachineRecipe> modelsForFluid(FluidKey fluid) {
        if (fluid == null) {
            return Collections.emptyList();
        }
        List<MachineRecipe> found = modelsByFluid.get(fluid);
        return found == null ? Collections.<MachineRecipe>emptyList() : found;
    }

    public int outputCount() {
        return outputKeys.size();
    }
}
