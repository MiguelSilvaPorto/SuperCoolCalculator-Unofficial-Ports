/*
 * Part of Super Cool Calculator (Unofficial Port).
 * GregTech recipe validation through its own RecipeMap/FindRecipeQuery lookup.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Runs GregTech's own recipe lookup before anything is inserted into a machine. */
final class GregTechValidation {

    private GregTechValidation() {}

    /**
     * Returns null when GregTech finds and returns the same recipe (or when the map does not
     * support FindRecipeQuery, as with the small test fakes), otherwise a player-facing reason.
     */
    static String validate(Object map, TaughtRecipe recipe, long queryVoltage, long maxPower, boolean ghostCircuit,
        boolean specialInItems) {
        if (map == null || recipe == null) {
            return null;
        }
        if (maxPower > 0 && recipe.gtEut() > maxPower) {
            return "GregTech needs " + recipe.gtEut() + " EU/t, but the machine only provides " + maxPower + " EU/t";
        }
        Object query;
        try {
            query = queryFor(map);
        } catch (NoSuchMethodException ignored) {
            return null;
        } catch (Throwable error) {
            return "GregTech recipe lookup is unavailable: " + safeMessage(error);
        }
        if (query == null) {
            return null;
        }
        try {
            ItemStack[] items = buildItems(recipe, ghostCircuit, specialInItems);
            FluidStack[] fluids = buildFluids(recipe);
            Method itemsMethod = query.getClass()
                .getMethod("items", ItemStack[].class);
            Method fluidsMethod = query.getClass()
                .getMethod("fluids", FluidStack[].class);
            Method specialMethod = query.getClass()
                .getMethod("specialSlot", ItemStack.class);
            Method voltageMethod = query.getClass()
                .getMethod("voltage", Long.TYPE);
            Method findMethod = query.getClass()
                .getMethod("find");
            invoke(itemsMethod, query, (Object) items);
            invoke(fluidsMethod, query, (Object) fluids);
            ItemStack querySpecial = specialInItems || recipe.specialItem() == null ? null
                : recipe.specialItem()
                    .toStack(1);
            invoke(specialMethod, query, querySpecial);
            long voltage = queryVoltage > 0 ? queryVoltage : Long.MAX_VALUE / Math.max(1, mapAmperage(map));
            invoke(voltageMethod, query, Long.valueOf(voltage));
            Object found = invoke(findMethod, query);
            if (found == null) {
                return notFoundReason(recipe);
            }
            MachineRecipeReadResult read = GregTechRecipeReader
                .readRecipes(Collections.singletonList(found), recipe.machineType(), mapName(map));
            if (read.models()
                .isEmpty()) {
                String reason = firstRefusal(read.stats());
                return "GregTech found a recipe that cannot be planned" + (reason == null ? "" : " (" + reason + ")");
            }
            for (MachineRecipe model : read.models()) {
                if (matchesModel(recipe, model)) {
                    return null;
                }
            }
            return "GregTech finds a different recipe (" + describeModel(
                read.models()
                    .get(0))
                + ") for these inputs";
        } catch (NoSuchMethodException ignored) {
            return null;
        } catch (Throwable error) {
            return "GregTech recipe lookup failed: " + safeMessage(error);
        }
    }

    private static Object queryFor(Object map) throws NoSuchMethodException {
        Method method = map.getClass()
            .getMethod("findRecipeQuery");
        try {
            return invoke(method, map);
        } catch (NoSuchMethodException ignored) {
            throw ignored;
        } catch (Throwable error) {
            throw new IllegalStateException(error);
        }
    }

    private static ItemStack[] buildItems(TaughtRecipe recipe, boolean ghostCircuit, boolean specialInItems) {
        List<ItemStack> stacks = new ArrayList<ItemStack>();
        for (Map.Entry<ItemKey, Long> entry : recipe.consumedPerRun()
            .entrySet()) {
            long count = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            if (count > 0L) {
                int stackCount = (int) Math.min(Integer.MAX_VALUE, count);
                ItemStack stack = entry.getKey()
                    .toStack(stackCount);
                if (stack != null) {
                    stacks.add(stack);
                }
            }
        }
        for (ItemKey tool : recipe.toolKeys()) {
            ItemStack stack = tool.toStack(1);
            if (stack != null) {
                stacks.add(stack);
            }
        }
        if (recipe.circuit() != null) {
            ItemStack stack = recipe.circuit()
                .toStack(1);
            if (stack != null) {
                if (ghostCircuit && recipe.circuitGhostable()) {
                    stack.stackSize = 0;
                }
                stacks.add(stack);
            }
        }
        if (specialInItems && recipe.specialItem() != null) {
            ItemStack stack = recipe.specialItem()
                .toStack(1);
            if (stack != null) {
                stacks.add(stack);
            }
        }
        return stacks.toArray(new ItemStack[0]);
    }

    private static FluidStack[] buildFluids(TaughtRecipe recipe) {
        Map<FluidKey, Long> amounts = new LinkedHashMap<FluidKey, Long>();
        for (RecipeFluid fluid : recipe.fluidIngredients()) {
            Long current = amounts.get(fluid.fluid());
            amounts.put(fluid.fluid(), Long.valueOf((current == null ? 0L : current.longValue()) + fluid.amount()));
        }
        List<FluidStack> stacks = new ArrayList<FluidStack>();
        for (Map.Entry<FluidKey, Long> entry : amounts.entrySet()) {
            long amount = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            if (amount > 0L) {
                FluidStack stack = FluidStacks.create(entry.getKey(), amount);
                if (stack != null) {
                    stacks.add(stack);
                }
            }
        }
        return stacks.toArray(new FluidStack[0]);
    }

    private static String notFoundReason(TaughtRecipe recipe) {
        if (recipe.circuit() != null) {
            return "GregTech cannot find this recipe for circuit " + describe(recipe.circuit())
                + " with these inputs, fluids and special slot";
        }
        return "GregTech cannot find this recipe with these inputs, fluids and special slot";
    }

    private static String firstRefusal(MachineRecipeStats.ListStats stats) {
        if (stats == null) {
            return null;
        }
        for (MachineRecipeStats.Refusal refusal : MachineRecipeStats.Refusal.values()) {
            if (stats.refused(refusal) > 0L) {
                return refusal.name()
                    .toLowerCase(java.util.Locale.ROOT);
            }
        }
        return null;
    }

    private static String describeModel(MachineRecipe model) {
        for (MachineRecipe.ItemOutput output : model.itemOutputs()) {
            if (output.guaranteed()) {
                return model.guaranteedOutputCount(output.item()) + "x " + describe(output.item());
            }
        }
        for (MachineRecipe.FluidOutput output : model.fluidOutputs()) {
            if (output.guaranteed()) {
                return output.amount() + "mB "
                    + output.fluid()
                        .getName();
            }
        }
        return "nothing";
    }

    private static boolean matchesModel(TaughtRecipe expected, MachineRecipe model) {
        if (expected == null || model == null) {
            return false;
        }
        if (expected.output() != null) {
            if (model.guaranteedOutputCount(expected.output()) != expected.outputCount()) {
                return false;
            }
        } else {
            FluidKey main = expected.mainFluid();
            if (main == null) {
                return false;
            }
            long amount = 0L;
            for (MachineRecipe.FluidOutput output : model.fluidOutputs()) {
                if (output.guaranteed() && main.equals(output.fluid())) {
                    amount += output.amount();
                }
            }
            if (amount != expected.mainFluidAmount()) {
                return false;
            }
        }
        if (!fluidMap(expected.fluidOutputs()).equals(modelFluidOutputs(model))) {
            return false;
        }
        Set<ItemKey> modelTools = new HashSet<ItemKey>();
        ItemKey modelCircuit = null;
        List<MachineRecipe.ItemInput> consumed = new ArrayList<MachineRecipe.ItemInput>();
        for (int i = 0; i < model.itemInputCount(); i++) {
            MachineRecipe.ItemInput input = model.itemInput(i);
            if (input.tool()) {
                ItemKey key = input.item(0);
                if (modelCircuit == null && GregTechRecipes.isCircuitStack(key.toStack(1))) {
                    modelCircuit = key;
                } else if (model.specialItem() == null || !model.specialItem()
                    .equals(key)) {
                        modelTools.add(key);
                    }
            } else {
                consumed.add(input);
            }
        }
        if (!modelTools.equals(new HashSet<ItemKey>(expected.toolKeys()))) {
            return false;
        }
        if (!Objects.equals(modelCircuit, expected.circuit())
            || !Objects.equals(model.specialItem(), expected.specialItem())) {
            return false;
        }
        if (!assignItemInputs(consumed, 0, new LinkedHashMap<ItemKey, Long>(expected.consumedPerRun()))) {
            return false;
        }
        List<MachineRecipe.FluidInput> fluidSlots = new ArrayList<MachineRecipe.FluidInput>();
        for (int i = 0; i < model.fluidInputCount(); i++) {
            fluidSlots.add(model.fluidInput(i));
        }
        if (!assignFluidInputs(fluidSlots, 0, fluidMap(expected.fluidIngredients()))) {
            return false;
        }
        if (expected.gtEut() >= 0 && model.euT() >= 0 && expected.gtEut() != model.euT()) {
            return false;
        }
        if (expected.gtDuration() >= 0 && model.duration() >= 0 && expected.gtDuration() != model.duration()) {
            return false;
        }
        return true;
    }

    private static boolean assignItemInputs(List<MachineRecipe.ItemInput> slots, int index,
        Map<ItemKey, Long> remaining) {
        if (index >= slots.size()) {
            return allZero(remaining);
        }
        MachineRecipe.ItemInput slot = slots.get(index);
        for (int choice = 0; choice < slot.choiceCount(); choice++) {
            ItemKey key = slot.item(choice);
            int count = slot.count(choice);
            Long have = remaining.get(key);
            if (have == null || have.longValue() < count) {
                continue;
            }
            long left = have.longValue() - count;
            if (left > 0L) {
                remaining.put(key, Long.valueOf(left));
            } else {
                remaining.remove(key);
            }
            if (assignItemInputs(slots, index + 1, remaining)) {
                return true;
            }
            remaining.put(key, have);
        }
        return false;
    }

    private static boolean assignFluidInputs(List<MachineRecipe.FluidInput> slots, int index,
        Map<FluidKey, Long> remaining) {
        if (index >= slots.size()) {
            return allZero(remaining);
        }
        MachineRecipe.FluidInput slot = slots.get(index);
        for (int choice = 0; choice < slot.choiceCount(); choice++) {
            FluidKey key = slot.fluid(choice);
            int amount = slot.amount(choice);
            Long have = remaining.get(key);
            if (have == null || have.longValue() < amount) {
                continue;
            }
            long left = have.longValue() - amount;
            if (left > 0L) {
                remaining.put(key, Long.valueOf(left));
            } else {
                remaining.remove(key);
            }
            if (assignFluidInputs(slots, index + 1, remaining)) {
                return true;
            }
            remaining.put(key, have);
        }
        return false;
    }

    private static <K> boolean allZero(Map<K, Long> remaining) {
        for (Long value : remaining.values()) {
            if (value != null && value.longValue() > 0L) {
                return false;
            }
        }
        return true;
    }

    private static Map<FluidKey, Long> modelFluidOutputs(MachineRecipe model) {
        Map<FluidKey, Long> result = new LinkedHashMap<FluidKey, Long>();
        for (MachineRecipe.FluidOutput output : model.fluidOutputs()) {
            Long current = result.get(output.fluid());
            result.put(output.fluid(), Long.valueOf((current == null ? 0L : current.longValue()) + output.amount()));
        }
        return result;
    }

    static boolean sameRecipe(TaughtRecipe expected, TaughtRecipe actual) {
        if (expected == null || actual == null) {
            return false;
        }
        if (!Objects.equals(expected.output(), actual.output()) || expected.outputCount() != actual.outputCount()) {
            return false;
        }
        if (!expected.consumedPerRun()
            .equals(actual.consumedPerRun())) {
            return false;
        }
        if (!fluidMap(expected.fluidIngredients()).equals(fluidMap(actual.fluidIngredients()))) {
            return false;
        }
        if (!fluidMap(expected.fluidOutputs()).equals(fluidMap(actual.fluidOutputs()))) {
            return false;
        }
        Set<ItemKey> expectedTools = new HashSet<ItemKey>(expected.toolKeys());
        Set<ItemKey> actualTools = new HashSet<ItemKey>(actual.toolKeys());
        if (!expectedTools.equals(actualTools)) {
            return false;
        }
        if (!Objects.equals(expected.circuit(), actual.circuit())
            || !Objects.equals(expected.specialItem(), actual.specialItem())) {
            return false;
        }
        if (expected.gtEut() >= 0 && actual.gtEut() >= 0 && expected.gtEut() != actual.gtEut()) {
            return false;
        }
        if (expected.gtDuration() >= 0 && actual.gtDuration() >= 0 && expected.gtDuration() != actual.gtDuration()) {
            return false;
        }
        return true;
    }

    private static Map<FluidKey, Long> fluidMap(List<RecipeFluid> fluids) {
        Map<FluidKey, Long> result = new LinkedHashMap<FluidKey, Long>();
        for (RecipeFluid fluid : fluids) {
            Long current = result.get(fluid.fluid());
            result.put(fluid.fluid(), Long.valueOf((current == null ? 0L : current.longValue()) + fluid.amount()));
        }
        return result;
    }

    static String describe(ItemKey key) {
        if (key == null) {
            return "nothing";
        }
        ItemStack stack = key.toStack(1);
        String name = itemDisplayName(stack);
        if (key.getDamage() != 0) {
            name = name + " (damage " + key.getDamage() + ")";
        }
        return name;
    }

    private static String itemDisplayName(ItemStack stack) {
        if (stack == null) {
            return "?";
        }
        try {
            String name = stack.getDisplayName();
            if (name != null && !name.trim()
                .isEmpty()) {
                return name;
            }
        } catch (Throwable ignored) {
            // fall through
        }
        try {
            String name = stack.getItem()
                .getUnlocalizedName();
            if (name != null && !name.trim()
                .isEmpty()) {
                return name;
            }
        } catch (Throwable ignored) {
            // fall through
        }
        return "?";
    }

    private static String mapName(Object map) {
        Object name = GregTechRecipes.field(map, "unlocalizedName");
        if (name == null) {
            try {
                name = GregTechRecipes.invoke(map, "getLocalizedName");
            } catch (Throwable ignored) {
                name = null;
            }
        }
        return name == null ? "map" : String.valueOf(name);
    }

    private static int mapAmperage(Object map) {
        try {
            Object value = GregTechRecipes.invoke(map, "getAmperage");
            if (value instanceof Number) {
                return Math.max(1, ((Number) value).intValue());
            }
        } catch (Throwable ignored) {
            // default 1
        }
        return 1;
    }

    private static Object invoke(Method method, Object target, Object... args) throws Throwable {
        try {
            if (!method.isAccessible()) {
                method.setAccessible(true);
            }
            return method.invoke(target, args);
        } catch (java.lang.reflect.InvocationTargetException error) {
            Throwable cause = error.getCause();
            if (cause instanceof NoSuchMethodException) {
                throw (NoSuchMethodException) cause;
            }
            throw cause == null ? error : cause;
        }
    }

    private static String safeMessage(Throwable error) {
        String message = error.getMessage();
        return message == null || message.trim()
            .isEmpty() ? error.getClass()
                .getSimpleName() : message;
    }
}
