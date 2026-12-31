/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Bridges taught machine recipes ({@link TaughtRecipe}) and the planner's {@code CraftRecipe}
 * (machine type, kept tools, self-consuming net gain).
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Conversion and small NBT helpers for machine recipes. */
public final class MachineRecipes {

    private MachineRecipes() {}

    /** Converts a taught recipe into a planner machine recipe (tools kept, counts as slots). */
    public static CraftRecipe toCraftRecipe(TaughtRecipe recipe) {
        if (recipe == null) {
            return null;
        }
        List<Ingredient> tools = new ArrayList<Ingredient>();
        for (ItemKey tool : recipe.toolKeys()) {
            tools.add(Ingredient.of(tool.toStack(1)));
        }
        if (recipe.specialItem() != null) {
            tools.add(
                Ingredient.of(
                    recipe.specialItem()
                        .toStack(1)));
        }
        List<Ingredient> ingredients = new ArrayList<Ingredient>();
        for (RecipeIngredient ingredient : recipe.ingredients()) {
            if (ingredient.isTool()) {
                continue;
            }
            int count = Math.max(1, Math.min(64 * 4, ingredient.count()));
            List<ItemStack> accepted = acceptedStacks(ingredient);
            for (int i = 0; i < count; i++) {
                ingredients.add(Ingredient.of(accepted));
            }
        }
        java.util.Map<FluidKey, Long> fluids = new LinkedHashMap<FluidKey, Long>();
        for (RecipeFluid fluid : recipe.fluidIngredients()) {
            Long current = fluids.get(fluid.fluid());
            fluids.put(fluid.fluid(), Long.valueOf((current == null ? 0L : current.longValue()) + fluid.amount()));
        }
        if (ingredients.isEmpty() && fluids.isEmpty()) {
            return null;
        }
        java.util.Map<FluidKey, Long> fluidOutputs = new LinkedHashMap<FluidKey, Long>();
        for (RecipeFluid fluid : recipe.fluidOutputs()) {
            Long current = fluidOutputs.get(fluid.fluid());
            fluidOutputs
                .put(fluid.fluid(), Long.valueOf((current == null ? 0L : current.longValue()) + fluid.amount()));
        }
        String machineType = recipe.machineType() == null || recipe.machineType()
            .isEmpty() ? TaughtRecipe.ANY_MACHINE : recipe.machineType();
        ItemStack output = recipe.output()
            .toStack(Math.max(1, recipe.outputCount()));
        java.util.Map<ItemKey, Long> byproducts = new LinkedHashMap<ItemKey, Long>();
        for (RecipeByproduct byproduct : recipe.byproducts()) {
            Long current = byproducts.get(byproduct.item());
            byproducts
                .put(byproduct.item(), Long.valueOf((current == null ? 0L : current.longValue()) + byproduct.count()));
        }
        return CraftRecipe
            .machine(
                output,
                machineType,
                tools,
                ingredients,
                fluids,
                fluidOutputs,
                recipe.circuit() == null ? null
                    : recipe.circuit()
                        .toStack(1),
                recipe.specialItem() == null ? null
                    : recipe.specialItem()
                        .toStack(1),
                recipe.circuitGhostable(),
                recipe.gtEut(),
                recipe.gtDuration())
            .withByproducts(byproducts, null)
            .withFlow(recipe.flow());
    }

    /**
     * Rebuilds the taught recipe used by the processing engine for one plan step. Counts are
     * merged back into {@link RecipeIngredient} entries; tools stay tools.
     */
    public static TaughtRecipe fromCraftRecipe(CraftRecipe recipe) {
        if (recipe == null || !recipe.isMachineRecipe()) {
            return null;
        }
        TaughtRecipe original = originalRecipe(recipe);
        if (original != null) {
            return original;
        }
        Map<ItemKey, Long> consumed = new LinkedHashMap<ItemKey, Long>();
        for (Ingredient ingredient : recipe.getIngredients()) {
            List<ItemStack> accepted = ingredient.getAccepted();
            if (accepted.isEmpty()) {
                continue;
            }
            ItemKey key = ItemKey.of(accepted.get(0));
            if (key == null) {
                continue;
            }
            Long current = consumed.get(key);
            consumed.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + 1L));
        }
        List<RecipeIngredient> list = new ArrayList<RecipeIngredient>();
        for (Map.Entry<ItemKey, Long> entry : consumed.entrySet()) {
            long count = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            while (count > 0L) {
                int chunk = (int) Math.min(Integer.MAX_VALUE, count);
                list.add(new RecipeIngredient(entry.getKey(), chunk, false));
                count -= chunk;
            }
        }
        ItemKey circuit = RecipeKey.of(recipe.getCircuit());
        ItemKey special = RecipeKey.of(recipe.getSpecialItem());
        List<ItemKey> toolKeys = new ArrayList<ItemKey>();
        for (Ingredient tool : recipe.getTools()) {
            List<ItemStack> accepted = tool.getAccepted();
            if (accepted.isEmpty()) {
                continue;
            }
            ItemKey key = ItemKey.of(accepted.get(0));
            if (key == null || toolKeys.contains(key) || key.equals(circuit) || key.equals(special)) {
                continue;
            }
            toolKeys.add(key);
            list.add(RecipeIngredient.tool(key));
        }
        List<RecipeFluid> fluids = new ArrayList<RecipeFluid>();
        for (java.util.Map.Entry<FluidKey, Long> entry : recipe.getFluidInputs()
            .entrySet()) {
            long amount = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            while (amount > 0L) {
                int chunk = (int) Math.min(RecipeFluid.MAX_AMOUNT, amount);
                fluids.add(new RecipeFluid(entry.getKey(), chunk));
                amount -= chunk;
            }
        }
        if (list.isEmpty() && fluids.isEmpty()) {
            return null;
        }
        // Fluids made by chance are collected when they are there, like the sure ones.
        Map<FluidKey, Long> fluidLimits = new LinkedHashMap<FluidKey, Long>(recipe.getFluidOutputs());
        for (Map.Entry<FluidKey, Long> entry : recipe.getChanceFluidOutputs()
            .entrySet()) {
            Long sure = fluidLimits.get(entry.getKey());
            fluidLimits.put(
                entry.getKey(),
                Long.valueOf(
                    (sure == null ? 0L : sure.longValue()) + entry.getValue()
                        .longValue()));
        }
        List<RecipeByproduct> byproducts = new ArrayList<RecipeByproduct>();
        for (Map.Entry<ItemKey, Long> entry : recipe.getByproducts()
            .entrySet()) {
            byproducts.add(
                new RecipeByproduct(
                    entry.getKey(),
                    (int) Math.max(
                        1L,
                        Math.min(
                            RecipeByproduct.MAX_COUNT,
                            entry.getValue()
                                .longValue())),
                    RecipeByproduct.FULL_CHANCE));
        }
        List<RecipeFluid> fluidOutputs = new ArrayList<RecipeFluid>();
        for (java.util.Map.Entry<FluidKey, Long> entry : fluidLimits.entrySet()) {
            long amount = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            while (amount > 0L) {
                int chunk = (int) Math.min(RecipeFluid.MAX_AMOUNT, amount);
                fluidOutputs.add(new RecipeFluid(entry.getKey(), chunk));
                amount -= chunk;
            }
        }
        ItemStack output = recipe.getOutput();
        ItemKey outputKey = ItemKey.of(output);
        if (outputKey == null) {
            return null;
        }
        String id = "machine:" + recipe.getMachineType() + ":" + outputKey;
        return new TaughtRecipe(
            id,
            recipe.getMachineType(),
            outputKey,
            output.stackSize,
            list,
            fluids,
            byproducts,
            fluidOutputs,
            false,
            circuit,
            special,
            recipe.getGtEut(),
            recipe.getGtDuration(),
            0,
            recipe.getFlow());
    }

    /**
     * Recovers the original machine recipe with its slot order, alternatives and special value
     * when it came from the machine recipe catalog. Plans only carry CraftRecipe, which merges
     * equal unit ingredients; looking the original up keeps assembly line slots separate.
     */
    private static TaughtRecipe originalRecipe(CraftRecipe recipe) {
        String machineType = recipe.getMachineType();
        if (machineType == null || machineType.isEmpty()) {
            return null;
        }
        try {
            List<TaughtRecipe> originals = MachineRecipeCatalog.taughtRecipesFor(machineType);
            if (originals == null || originals.isEmpty()) {
                return null;
            }
            ItemKey output = ItemKey.of(recipe.getOutput());
            for (TaughtRecipe candidate : originals) {
                // The cheap comparison first: a map has thousands of recipes to convert.
                if (candidate == null || !Objects.equals(candidate.output(), output) || !candidate.usable()) {
                    continue;
                }
                CraftRecipe converted = toCraftRecipe(candidate);
                if (converted != null && samePlanRecipe(converted, recipe)) {
                    return candidate;
                }
            }
        } catch (Throwable ignored) {
            // fall back to the merged recipe below
        }
        return null;
    }

    private static boolean samePlanRecipe(CraftRecipe first, CraftRecipe second) {
        if (first == null || second == null) {
            return false;
        }
        if (!Objects.equals(ItemKey.of(first.getOutput()), ItemKey.of(second.getOutput()))
            || first.getOutputCount() != second.getOutputCount()) {
            return false;
        }
        if (!Objects.equals(first.getMachineType(), second.getMachineType())) {
            return false;
        }
        if (!first.getFluidInputs()
            .equals(second.getFluidInputs())
            || !first.getFluidOutputs()
                .equals(second.getFluidOutputs())) {
            return false;
        }
        if (first.getGtEut() != second.getGtEut() || first.getGtDuration() != second.getGtDuration()) {
            return false;
        }
        if (!sameStack(first.getCircuit(), second.getCircuit())
            || !sameStack(first.getSpecialItem(), second.getSpecialItem())
            || first.isCircuitFree() != second.isCircuitFree()) {
            return false;
        }
        if (!sameIngredients(first.getIngredients(), second.getIngredients())) {
            return false;
        }
        return sameIngredients(first.getTools(), second.getTools());
    }

    private static boolean sameIngredients(List<Ingredient> first, List<Ingredient> second) {
        if (first == null || second == null) {
            return first == second;
        }
        if (first.size() != second.size()) {
            return false;
        }
        for (int i = 0; i < first.size(); i++) {
            List<ItemStack> aAccepted = first.get(i)
                .getAccepted();
            List<ItemStack> bAccepted = second.get(i)
                .getAccepted();
            if (aAccepted.size() != bAccepted.size()) {
                return false;
            }
            for (int j = 0; j < aAccepted.size(); j++) {
                if (!Objects.equals(ItemKey.of(aAccepted.get(j)), ItemKey.of(bAccepted.get(j)))) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean sameStack(ItemStack first, ItemStack second) {
        if (first == null || second == null) {
            return first == second;
        }
        return Objects.equals(ItemKey.of(first), ItemKey.of(second));
    }

    private static List<ItemStack> acceptedStacks(RecipeIngredient ingredient) {
        List<ItemStack> accepted = new ArrayList<ItemStack>();
        ItemStack primary = ingredient.item()
            .toStack(1);
        if (primary != null) {
            accepted.add(primary);
        }
        for (RecipeIngredient alternative : ingredient.alternatives()) {
            ItemStack stack = alternative.item()
                .toStack(1);
            if (stack == null) {
                continue;
            }
            boolean duplicate = false;
            for (ItemStack existing : accepted) {
                if (ItemKey.of(existing)
                    .equals(ItemKey.of(stack))) {
                    duplicate = true;
                    break;
                }
            }
            if (!duplicate) {
                accepted.add(stack);
            }
        }
        return accepted;
    }

    /** Converts an optional ItemStack into an ItemKey. */
    private static final class RecipeKey {

        private RecipeKey() {}

        static ItemKey of(ItemStack stack) {
            return stack == null ? null : ItemKey.of(stack);
        }
    }

}
