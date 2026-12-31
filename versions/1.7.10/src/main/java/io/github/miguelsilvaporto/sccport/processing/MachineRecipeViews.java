/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Turns one compact {@link MachineRecipe} into planner/engine views. A recipe with several
 * guaranteed outputs gives one target view per output over the same model; item/fluid
 * alternatives become concrete combinations so the engine receives exactly the chosen stacks.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Converts compact machine recipe models into concrete CraftRecipe and TaughtRecipe views. */
public final class MachineRecipeViews {

    /** Guard against pathological alternative grids; recipes above this stay out and are refused. */
    public static final long MAX_VARIANTS = 4096L;

    private MachineRecipeViews() {}

    public static List<CraftRecipe> craftRecipes(MachineRecipe model, ItemKey targetOutput) {
        if (model == null || targetOutput == null) {
            return new ArrayList<CraftRecipe>();
        }
        int outputCount = model.guaranteedOutputCount(targetOutput);
        if (outputCount <= 0) {
            return new ArrayList<CraftRecipe>();
        }
        return buildCraftRecipes(model, targetOutput, outputCount, null, 0L);
    }

    /** Planner views whose main output is one guaranteed fluid of the model. */
    public static List<CraftRecipe> craftFluidRecipes(MachineRecipe model, FluidKey targetFluid) {
        if (model == null || targetFluid == null) {
            return new ArrayList<CraftRecipe>();
        }
        long outputAmount = 0L;
        for (MachineRecipe.FluidOutput output : model.fluidOutputs()) {
            if (output.guaranteed() && targetFluid.equals(output.fluid())) {
                outputAmount += output.amount();
            }
        }
        if (outputAmount <= 0L) {
            return new ArrayList<CraftRecipe>();
        }
        return buildCraftRecipes(model, null, 0, targetFluid, outputAmount);
    }

    /** All guaranteed output targets of one model, as TaughtRecipe views for the legacy helper. */
    public static List<TaughtRecipe> taughtRecipes(MachineRecipe model) {
        List<TaughtRecipe> result = new ArrayList<TaughtRecipe>();
        if (model == null) {
            return result;
        }
        Set<ItemKey> targets = model.guaranteedItemOutputs();
        int targetOrdinal = 0;
        for (ItemKey target : targets) {
            int outputCount = model.guaranteedOutputCount(target);
            if (outputCount <= 0) {
                targetOrdinal++;
                continue;
            }
            List<CraftRecipe> concrete = buildCraftRecipes(model, target, outputCount, null, 0L);
            int variant = 0;
            for (CraftRecipe recipe : concrete) {
                result.add(toTaught(model, recipe, target, outputCount, targetOrdinal, variant++));
            }
            targetOrdinal++;
        }
        return result;
    }

    private static TaughtRecipe toTaught(MachineRecipe model, CraftRecipe recipe, ItemKey target, int outputCount,
        int targetOrdinal, int variant) {
        List<RecipeIngredient> ingredients = new ArrayList<RecipeIngredient>();
        Set<ItemKey> tools = new LinkedHashSet<ItemKey>();
        ItemKey special = ItemKey.of(recipe.getSpecialItem());
        for (Ingredient ingredient : recipe.getTools()) {
            List<ItemStack> accepted = ingredient.getAccepted();
            if (!accepted.isEmpty()) {
                ItemKey key = ItemKey.of(accepted.get(0));
                if (key != null && !key.equals(special) && tools.add(key)) {
                    ingredients.add(RecipeIngredient.tool(key));
                }
            }
        }
        for (Ingredient ingredient : recipe.getIngredients()) {
            List<ItemStack> accepted = ingredient.getAccepted();
            if (accepted.isEmpty()) {
                continue;
            }
            ItemKey key = ItemKey.of(accepted.get(0));
            if (key != null) {
                ingredients.add(RecipeIngredient.of(key, 1));
            }
        }
        List<RecipeFluid> fluidInputs = new ArrayList<RecipeFluid>();
        for (Map.Entry<FluidKey, Long> entry : recipe.getFluidInputs()
            .entrySet()) {
            long amount = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            while (amount > 0L) {
                int chunk = (int) Math.min(RecipeFluid.MAX_AMOUNT, amount);
                fluidInputs.add(new RecipeFluid(entry.getKey(), chunk));
                amount -= chunk;
            }
        }
        List<RecipeFluid> fluidOutputs = new ArrayList<RecipeFluid>();
        if (!recipe.getChanceFluidOutputs()
            .isEmpty()) {
            for (CraftRecipe.FluidOutput output : recipe.getChanceFluidOutputs()) {
                long amount = output.getAmount();
                while (amount > 0L) {
                    int chunk = (int) Math.min(RecipeFluid.MAX_AMOUNT, amount);
                    fluidOutputs.add(new RecipeFluid(output.getFluid(), chunk, output.getChance()));
                    amount -= chunk;
                }
            }
        } else {
            for (Map.Entry<FluidKey, Long> entry : recipe.getFluidOutputs()
                .entrySet()) {
                long amount = entry.getValue() == null ? 0L
                    : entry.getValue()
                        .longValue();
                while (amount > 0L) {
                    int chunk = (int) Math.min(RecipeFluid.MAX_AMOUNT, amount);
                    fluidOutputs.add(new RecipeFluid(entry.getKey(), chunk));
                    amount -= chunk;
                }
            }
        }
        List<RecipeByproduct> byproducts = new ArrayList<RecipeByproduct>();
        for (CraftRecipe.ItemOutput output : recipe.getChanceOutputs()) {
            if (byproducts.size() >= RecipeByproduct.MAX_COUNT) {
                break;
            }
            byproducts.add(
                new RecipeByproduct(
                    output.getItem(),
                    Math.max(1, Math.min(RecipeByproduct.MAX_COUNT, output.getCount())),
                    Math.max(1, Math.min(RecipeByproduct.FULL_CHANCE, output.getChance()))));
        }
        String id = "gt:" + model.mapName() + ":" + model.ordinal() + ":" + targetOrdinal + ":" + variant;
        return new TaughtRecipe(
            id,
            model.machineType(),
            target,
            outputCount,
            ingredients,
            fluidInputs,
            byproducts,
            fluidOutputs,
            false,
            ItemKey.of(recipe.getCircuit()),
            special,
            recipe.getGtEut(),
            recipe.getGtDuration());
    }

    private static List<CraftRecipe> buildCraftRecipes(MachineRecipe model, ItemKey targetOutput, int outputCount,
        FluidKey targetFluid, long targetFluidAmount) {
        List<CraftRecipe> result = new ArrayList<CraftRecipe>();
        boolean gregTech = model.machineType()
            .startsWith("gregtech:");
        List<CraftRecipe.ItemOutput> extraOutputs = new ArrayList<CraftRecipe.ItemOutput>();
        for (MachineRecipe.ItemOutput output : model.itemOutputs()) {
            if (targetOutput != null && output.guaranteed()
                && output.item()
                    .equals(targetOutput)) {
                continue;
            }
            extraOutputs.add(new CraftRecipe.ItemOutput(output.item(), output.count(), output.chance()));
        }
        List<CraftRecipe.FluidOutput> fluidOutputChances = new ArrayList<CraftRecipe.FluidOutput>();
        for (MachineRecipe.FluidOutput output : model.fluidOutputs()) {
            fluidOutputChances.add(new CraftRecipe.FluidOutput(output.fluid(), output.amount(), output.chance()));
        }
        if (model.hasAlternatives() && model.variantCount() > MAX_VARIANTS) {
            return result;
        }
        ItemInputCursor[] itemCursors = new ItemInputCursor[model.itemInputCount()];
        for (int i = 0; i < itemCursors.length; i++) {
            itemCursors[i] = new ItemInputCursor(model.itemInput(i));
        }
        FluidInputCursor[] fluidCursors = new FluidInputCursor[model.fluidInputCount()];
        for (int i = 0; i < fluidCursors.length; i++) {
            fluidCursors[i] = new FluidInputCursor(model.fluidInput(i));
        }
        while (true) {
            List<Ingredient> ingredients = new ArrayList<Ingredient>();
            List<Ingredient> tools = new ArrayList<Ingredient>();
            Set<ItemKey> toolSeen = new LinkedHashSet<ItemKey>();
            ItemStack circuit = null;
            for (ItemInputCursor cursor : itemCursors) {
                ItemKey key = cursor.item();
                if (key == null) {
                    break;
                }
                if (cursor.tool()) {
                    ItemStack tool = key.toStack(1);
                    if (circuit == null && gregTech && GregTechRecipes.isCircuitStack(tool)) {
                        circuit = tool;
                    } else if (toolSeen.add(key)) {
                        tools.add(Ingredient.of(tool));
                    }
                } else {
                    int count = cursor.count();
                    for (int i = 0; i < count; i++) {
                        ingredients.add(Ingredient.of(key.toStack(1)));
                    }
                }
            }
            Map<FluidKey, Long> fluidInputs = new LinkedHashMap<FluidKey, Long>();
            for (FluidInputCursor cursor : fluidCursors) {
                FluidKey key = cursor.fluid();
                if (key == null) {
                    continue;
                }
                addAmount(fluidInputs, key, cursor.amount());
            }
            Map<FluidKey, Long> fluidOutputs = new LinkedHashMap<FluidKey, Long>();
            if (targetFluid != null) {
                addAmount(fluidOutputs, targetFluid, targetFluidAmount);
            }
            for (MachineRecipe.FluidOutput output : model.fluidOutputs()) {
                if (output.guaranteed() && (targetFluid == null || !targetFluid.equals(output.fluid()))) {
                    addAmount(fluidOutputs, output.fluid(), output.amount());
                }
            }
            ItemStack special = model.specialItem() == null ? null
                : model.specialItem()
                    .toStack(1);
            if (special != null && toolSeen.add(model.specialItem())) {
                tools.add(Ingredient.of(special));
            }
            if (!ingredients.isEmpty() || !fluidInputs.isEmpty()) {
                ItemStack output = targetOutput == null ? null : targetOutput.toStack(outputCount);
                result.add(
                    CraftRecipe.machine(
                        output,
                        model.machineType(),
                        tools,
                        ingredients,
                        fluidInputs,
                        fluidOutputs,
                        circuit,
                        special,
                        circuit != null && GregTechRecipes.isGhostCircuitKey(ItemKey.of(circuit)),
                        model.euT(),
                        model.duration(),
                        extraOutputs,
                        fluidOutputChances));
            }
            if (!advance(itemCursors, fluidCursors)) {
                break;
            }
        }
        return result;
    }

    private static void addAmount(Map<FluidKey, Long> map, FluidKey key, long amount) {
        if (key == null || amount <= 0L) {
            return;
        }
        Long current = map.get(key);
        map.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + amount));
    }

    private static boolean advance(ItemInputCursor[] items, FluidInputCursor[] fluids) {
        for (FluidInputCursor fluid : fluids) {
            if (fluid.next()) {
                return true;
            }
        }
        for (ItemInputCursor item : items) {
            if (item.next()) {
                return true;
            }
        }
        return false;
    }

    private static final class ItemInputCursor {

        private final MachineRecipe.ItemInput input;
        private int index;

        ItemInputCursor(MachineRecipe.ItemInput input) {
            this.input = input;
        }

        ItemKey item() {
            return input.item(index);
        }

        int count() {
            return input.count(index);
        }

        boolean tool() {
            return input.tool();
        }

        boolean next() {
            index++;
            if (index < input.choiceCount()) {
                return true;
            }
            index = 0;
            return false;
        }
    }

    private static final class FluidInputCursor {

        private final MachineRecipe.FluidInput input;
        private int index;

        FluidInputCursor(MachineRecipe.FluidInput input) {
            this.input = input;
        }

        FluidKey fluid() {
            return input.fluid(index);
        }

        int amount() {
            return input.amount(index);
        }

        boolean next() {
            index++;
            if (index < input.choiceCount()) {
                return true;
            }
            index = 0;
            return false;
        }
    }
}
