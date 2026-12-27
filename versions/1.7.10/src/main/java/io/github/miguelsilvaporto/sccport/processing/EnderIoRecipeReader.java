/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Reflection reader for the EnderIO machines whose recipes can be driven safely through an
 * inventory: Alloy Smelter, SAG Mill and Vat. Enchanter, Slice'N'Splice and Soul Binder need
 * XP, creature NBT or tool wear and are deliberately not exposed as targets.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Reads EnderIO Alloy Smelter, SAG Mill and Vat recipe lists through reflection. */
public final class EnderIoRecipeReader {

    public static final String ALLOY_SMELTER = "enderio:alloy_smelter";
    public static final String SAG_MILL = "enderio:sag_mill";
    public static final String VAT = "enderio:vat";

    private static final String ALLOY_MANAGER = "crazypants.enderio.machine.alloy.AlloyRecipeManager";
    private static final String CRUSHER_MANAGER = "crazypants.enderio.machine.crusher.CrusherRecipeManager";
    private static final String VAT_MANAGER = "crazypants.enderio.machine.vat.VatRecipeManager";

    private EnderIoRecipeReader() {}

    public static boolean isSupported(String machineType) {
        return ALLOY_SMELTER.equals(machineType) || SAG_MILL.equals(machineType) || VAT.equals(machineType);
    }

    public static int knownListCount() {
        return isClassPresent(ALLOY_MANAGER) || isClassPresent(CRUSHER_MANAGER) || isClassPresent(VAT_MANAGER) ? 3 : 0;
    }

    /** Reads one supported EnderIO list from the live mod registries. */
    public static MachineRecipeReadResult read(String machineType) {
        if (!isSupported(machineType)) {
            return new MachineRecipeReadResult(null, new MachineRecipeStats.Builder(machineType).build());
        }
        try {
            List<?> recipes;
            if (ALLOY_SMELTER.equals(machineType)) {
                recipes = managerRecipes(ALLOY_MANAGER);
            } else if (SAG_MILL.equals(machineType)) {
                recipes = managerRecipes(CRUSHER_MANAGER);
            } else {
                recipes = managerRecipes(VAT_MANAGER);
            }
            return readRecipes(machineType, recipes);
        } catch (Throwable ignored) {
            return new MachineRecipeReadResult(null, new MachineRecipeStats.Builder(machineType).build());
        }
    }

    /** Reads an already obtained list; package visible so tests need no game registry start. */
    static MachineRecipeReadResult readRecipes(String machineType, List<?> recipes) {
        String type = machineType == null ? "enderio:unknown" : machineType;
        String mapName = type.startsWith("enderio:") ? type.substring("enderio:".length()) : type;
        MachineRecipeStats.Builder stats = new MachineRecipeStats.Builder(type);
        List<MachineRecipe> models = new ArrayList<MachineRecipe>();
        int ordinal = 0;
        if (recipes != null) {
            for (Object recipe : recipes) {
                int current = ordinal++;
                if (recipe == null) {
                    stats.refused(MachineRecipeStats.Refusal.MALFORMED);
                    continue;
                }
                try {
                    if (VAT.equals(type)) {
                        readVatRecipe(recipe, type, mapName, current, stats, models);
                    } else {
                        MachineRecipe model = readItemRecipe(recipe, type, mapName, current, stats);
                        if (model != null) {
                            models.add(model);
                        }
                    }
                } catch (Throwable ignored) {
                    stats.refused(MachineRecipeStats.Refusal.MALFORMED);
                }
            }
        }
        return new MachineRecipeReadResult(models, stats.build());
    }

    private static MachineRecipe readItemRecipe(Object recipe, String machineType, String mapName, int ordinal,
        MachineRecipeStats.Builder stats) {
        Object valid = invoke(recipe, "isValid");
        if (valid instanceof Boolean && !((Boolean) valid).booleanValue()) {
            stats.refused(MachineRecipeStats.Refusal.DISABLED);
            return null;
        }
        List<MachineRecipe.ItemInput> itemInputs = new ArrayList<MachineRecipe.ItemInput>();
        List<MachineRecipe.FluidInput> fluidInputs = new ArrayList<MachineRecipe.FluidInput>();
        int consumedItems = 0;
        int consumedFluids = 0;
        boolean alternatives = false;
        Object rawInputs = invoke(recipe, "getInputs");
        if (rawInputs != null && rawInputs.getClass()
            .isArray()) {
            int length = Array.getLength(rawInputs);
            for (int i = 0; i < length; i++) {
                Object input = Array.get(rawInputs, i);
                if (input == null) {
                    continue;
                }
                Object fluid = invoke(input, "isFluid");
                if (fluid instanceof Boolean && ((Boolean) fluid).booleanValue()) {
                    Object value = invoke(input, "getFluidInput");
                    if (value instanceof FluidStack) {
                        FluidStack stack = (FluidStack) value;
                        if (validFluid(stack)) {
                            if (stack.amount > RecipeFluid.MAX_AMOUNT) {
                                stats.refused(MachineRecipeStats.Refusal.FLUID_AMOUNT);
                                return null;
                            }
                            FluidKey key = FluidKey.of(stack);
                            if (key != null) {
                                fluidInputs.add(
                                    new MachineRecipe.FluidInput(
                                        new FluidKey[] { key },
                                        new int[] { stack.amount },
                                        -1));
                                consumedFluids++;
                            }
                        }
                    }
                    continue;
                }
                Object value = invoke(input, "getInput");
                if (!(value instanceof ItemStack)) {
                    continue;
                }
                ItemStack representative = (ItemStack) value;
                if (!validStack(representative)) {
                    continue;
                }
                boolean tool = false;
                int count = Math.max(1, representative.stackSize);
                Map<String, Choice> choices = new LinkedHashMap<String, Choice>();
                addChoice(choices, representative, count);
                Object equivalents = invoke(input, "getEquivelentInputs");
                if (equivalents instanceof ItemStack[]) {
                    for (ItemStack equivalent : (ItemStack[]) equivalents) {
                        if (validStack(equivalent)) {
                            addChoice(choices, equivalent, equivalent.stackSize > 0 ? equivalent.stackSize : count);
                        }
                    }
                } else if (equivalents != null && equivalents.getClass()
                    .isArray()) {
                        int altLength = Array.getLength(equivalents);
                        for (int j = 0; j < altLength; j++) {
                            Object element = Array.get(equivalents, j);
                            if (element instanceof ItemStack && validStack((ItemStack) element)) {
                                ItemStack alt = (ItemStack) element;
                                addChoice(choices, alt, alt.stackSize > 0 ? alt.stackSize : count);
                            }
                        }
                    }
                if (choices.isEmpty()) {
                    continue;
                }
                ItemKey[] keys = new ItemKey[choices.size()];
                int[] counts = new int[choices.size()];
                int index = 0;
                for (Choice choice : choices.values()) {
                    keys[index] = choice.key;
                    counts[index] = choice.count;
                    index++;
                }
                int slot = intValue(invoke(input, "getSlotNumber"), -1);
                MachineRecipe.ItemInput itemInput = new MachineRecipe.ItemInput(keys, counts, tool, slot);
                itemInputs.add(itemInput);
                if (!tool) {
                    consumedItems++;
                }
                if (itemInput.choiceCount() > 1) {
                    alternatives = true;
                }
            }
        }
        List<MachineRecipe.ItemOutput> itemOutputs = new ArrayList<MachineRecipe.ItemOutput>();
        List<MachineRecipe.FluidOutput> fluidOutputs = new ArrayList<MachineRecipe.FluidOutput>();
        boolean chanceOutput = false;
        Object rawOutputs = invoke(recipe, "getOutputs");
        if (rawOutputs != null && rawOutputs.getClass()
            .isArray()) {
            int length = Array.getLength(rawOutputs);
            for (int i = 0; i < length; i++) {
                Object output = Array.get(rawOutputs, i);
                if (output == null) {
                    continue;
                }
                float chance = floatValue(invoke(output, "getChance"), 1.0F);
                if (chance <= 0.0F) {
                    continue;
                }
                int encoded = chance >= 1.0F ? RecipeByproduct.FULL_CHANCE
                    : Math.max(
                        1,
                        Math.min(RecipeByproduct.FULL_CHANCE, Math.round(chance * RecipeByproduct.FULL_CHANCE)));
                if (encoded < RecipeByproduct.FULL_CHANCE) {
                    chanceOutput = true;
                }
                Object fluid = invoke(output, "isFluid");
                if (fluid instanceof Boolean && ((Boolean) fluid).booleanValue()) {
                    Object value = invoke(output, "getFluidOutput");
                    if (value instanceof FluidStack) {
                        FluidStack stack = (FluidStack) value;
                        if (!validFluid(stack)) {
                            continue;
                        }
                        if (stack.amount > RecipeFluid.MAX_AMOUNT) {
                            stats.refused(MachineRecipeStats.Refusal.FLUID_AMOUNT);
                            return null;
                        }
                        FluidKey key = FluidKey.of(stack);
                        if (key != null) {
                            fluidOutputs.add(new MachineRecipe.FluidOutput(key, stack.amount, encoded));
                        }
                    }
                } else {
                    Object value = invoke(output, "getOutput");
                    if (!(value instanceof ItemStack)) {
                        continue;
                    }
                    ItemStack stack = (ItemStack) value;
                    if (!validStack(stack)) {
                        continue;
                    }
                    ItemKey key = ItemKey.of(stack);
                    if (key != null) {
                        itemOutputs.add(new MachineRecipe.ItemOutput(key, Math.max(1, stack.stackSize), encoded));
                    }
                }
            }
        }
        if (consumedItems == 0 && consumedFluids == 0) {
            stats.refused(MachineRecipeStats.Refusal.NO_INPUT);
            return null;
        }
        if (itemOutputs.isEmpty() && fluidOutputs.isEmpty()) {
            stats.refused(MachineRecipeStats.Refusal.NO_OUTPUT);
            return null;
        }
        MachineRecipe model = new MachineRecipe(
            machineType,
            mapName,
            ordinal,
            itemInputs.toArray(new MachineRecipe.ItemInput[0]),
            fluidInputs.toArray(new MachineRecipe.FluidInput[0]),
            itemOutputs.toArray(new MachineRecipe.ItemOutput[0]),
            fluidOutputs.toArray(new MachineRecipe.FluidOutput[0]),
            false,
            0,
            0,
            0);
        if (model.hasAlternatives() && model.variantCount() > MachineRecipeViews.MAX_VARIANTS) {
            stats.refused(MachineRecipeStats.Refusal.ALTERNATIVE_LIMIT);
            return null;
        }
        recordAccepted(model, stats, alternatives, chanceOutput, false);
        return model;
    }

    private static void readVatRecipe(Object recipe, String machineType, String mapName, int ordinal,
        MachineRecipeStats.Builder stats, List<MachineRecipe> models) {
        Object valid = invoke(recipe, "isValid");
        if (valid instanceof Boolean && !((Boolean) valid).booleanValue()) {
            stats.refused(MachineRecipeStats.Refusal.DISABLED);
            return;
        }
        Object rawInputs = invoke(recipe, "getInputs");
        Object rawOutputs = invoke(recipe, "getOutputs");
        if (rawInputs == null || !rawInputs.getClass()
            .isArray()
            || rawOutputs == null
            || !rawOutputs.getClass()
                .isArray()) {
            stats.refused(MachineRecipeStats.Refusal.MALFORMED);
            return;
        }
        FluidStack fluidInputTemplate = null;
        float fluidInputMultiplier = 1.0F;
        Map<Integer, List<ItemSlotChoice>> slots = new LinkedHashMap<Integer, List<ItemSlotChoice>>();
        int inputLength = Array.getLength(rawInputs);
        for (int i = 0; i < inputLength; i++) {
            Object input = Array.get(rawInputs, i);
            if (input == null) {
                continue;
            }
            Object fluid = invoke(input, "isFluid");
            if (fluid instanceof Boolean && ((Boolean) fluid).booleanValue()) {
                Object value = invoke(input, "getFluidInput");
                if (value instanceof FluidStack && validFluid((FluidStack) value)) {
                    fluidInputTemplate = (FluidStack) value;
                    fluidInputMultiplier = floatValue(invoke(input, "getMulitplier"), 1.0F);
                }
                continue;
            }
            Object value = invoke(input, "getInput");
            if (!(value instanceof ItemStack) || !validStack((ItemStack) value)) {
                continue;
            }
            int slot = intValue(invoke(input, "getSlotNumber"), 0);
            float multiplier = floatValue(invoke(input, "getMulitplier"), 1.0F);
            List<ItemSlotChoice> choices = slots.get(Integer.valueOf(slot));
            if (choices == null) {
                choices = new ArrayList<ItemSlotChoice>();
                slots.put(Integer.valueOf(slot), choices);
            }
            ItemStack representative = (ItemStack) value;
            int count = Math.max(1, representative.stackSize);
            addVatChoice(choices, representative, count, multiplier);
            Object equivalents = invoke(input, "getEquivelentInputs");
            if (equivalents instanceof ItemStack[]) {
                for (ItemStack equivalent : (ItemStack[]) equivalents) {
                    if (validStack(equivalent)) {
                        addVatChoice(
                            choices,
                            equivalent,
                            equivalent.stackSize > 0 ? equivalent.stackSize : count,
                            multiplier);
                    }
                }
            }
        }
        FluidStack outputTemplate = null;
        int outputChance = RecipeByproduct.FULL_CHANCE;
        int outputLength = Array.getLength(rawOutputs);
        for (int i = 0; i < outputLength; i++) {
            Object output = Array.get(rawOutputs, i);
            if (output == null) {
                continue;
            }
            Object fluid = invoke(output, "isFluid");
            if (fluid instanceof Boolean && ((Boolean) fluid).booleanValue()) {
                Object value = invoke(output, "getFluidOutput");
                if (value instanceof FluidStack && validFluid((FluidStack) value)) {
                    outputTemplate = (FluidStack) value;
                    float chance = floatValue(invoke(output, "getChance"), 1.0F);
                    outputChance = chance >= 1.0F ? RecipeByproduct.FULL_CHANCE
                        : Math.max(
                            1,
                            Math.min(RecipeByproduct.FULL_CHANCE, Math.round(chance * RecipeByproduct.FULL_CHANCE)));
                    break;
                }
            }
        }
        if (outputTemplate == null) {
            stats.refused(MachineRecipeStats.Refusal.NO_OUTPUT);
            return;
        }
        if (slots.isEmpty() && fluidInputTemplate == null) {
            stats.refused(MachineRecipeStats.Refusal.NO_INPUT);
            return;
        }

        List<Integer> slotOrder = new ArrayList<Integer>(slots.keySet());
        int totalCombinations = 1;
        for (Integer slot : slotOrder) {
            int size = Math.max(
                1,
                slots.get(slot)
                    .size());
            if (totalCombinations > MachineRecipeViews.MAX_VARIANTS / size) {
                stats.refused(MachineRecipeStats.Refusal.ALTERNATIVE_LIMIT);
                return;
            }
            totalCombinations *= size;
        }
        int[] indices = new int[slotOrder.size()];
        boolean alternatives = totalCombinations > 1;
        boolean anyModel = false;
        int limit = totalCombinations;
        for (int combination = 0; combination < limit; combination++) {
            List<MachineRecipe.ItemInput> itemInputs = new ArrayList<MachineRecipe.ItemInput>();
            float multiplierProduct = 1.0F;
            for (int s = 0; s < slotOrder.size(); s++) {
                List<ItemSlotChoice> choices = slots.get(slotOrder.get(s));
                ItemSlotChoice choice = choices.get(indices[s]);
                itemInputs.add(
                    new MachineRecipe.ItemInput(
                        new ItemKey[] { choice.key },
                        new int[] { choice.count },
                        false,
                        slotOrder.get(s)
                            .intValue()));
                multiplierProduct *= choice.multiplier;
            }
            float fluidMultiplier = fluidInputTemplate == null ? 1.0F : fluidInputMultiplier;
            int inputAmount = fluidInputTemplate == null ? 0 : Math.max(1, Math.round(1000.0F * multiplierProduct));
            int outputAmount = Math.max(1, Math.round(1000.0F * multiplierProduct * fluidMultiplier));
            if (inputAmount > RecipeFluid.MAX_AMOUNT || outputAmount > RecipeFluid.MAX_AMOUNT) {
                stats.refused(MachineRecipeStats.Refusal.FLUID_AMOUNT);
                return;
            }
            List<MachineRecipe.FluidInput> fluidInputs = new ArrayList<MachineRecipe.FluidInput>();
            if (fluidInputTemplate != null) {
                FluidKey inKey = FluidKey.of(fluidInputTemplate);
                if (inKey != null) {
                    fluidInputs
                        .add(new MachineRecipe.FluidInput(new FluidKey[] { inKey }, new int[] { inputAmount }, -1));
                }
            }
            FluidKey outKey = FluidKey.of(outputTemplate);
            if (outKey == null) {
                stats.refused(MachineRecipeStats.Refusal.MALFORMED);
                return;
            }
            List<MachineRecipe.FluidOutput> fluidOutputs = new ArrayList<MachineRecipe.FluidOutput>();
            fluidOutputs.add(new MachineRecipe.FluidOutput(outKey, outputAmount, outputChance));
            models.add(
                new MachineRecipe(
                    machineType,
                    mapName,
                    ordinal * 100000 + combination,
                    itemInputs.toArray(new MachineRecipe.ItemInput[0]),
                    fluidInputs.toArray(new MachineRecipe.FluidInput[0]),
                    null,
                    fluidOutputs.toArray(new MachineRecipe.FluidOutput[0]),
                    false,
                    0,
                    0,
                    0));
            anyModel = true;
            for (int s = slotOrder.size() - 1; s >= 0; s--) {
                indices[s]++;
                if (indices[s] < slots.get(slotOrder.get(s))
                    .size()) {
                    break;
                }
                indices[s] = 0;
            }
        }
        if (!anyModel) {
            stats.refused(MachineRecipeStats.Refusal.MALFORMED);
            return;
        }
        boolean chanceOnly = outputChance < RecipeByproduct.FULL_CHANCE;
        stats.acceptedFluidOnly(chanceOnly, alternatives, chanceOnly, false);
    }

    private static void recordAccepted(MachineRecipe model, MachineRecipeStats.Builder stats, boolean alternatives,
        boolean chanceOutput, boolean hidden) {
        boolean guaranteedItem = model.hasGuaranteedItemOutput();
        if (guaranteedItem) {
            int sureSlots = 0;
            for (MachineRecipe.ItemOutput output : model.itemOutputs()) {
                if (output.guaranteed()) {
                    sureSlots++;
                }
            }
            stats.acceptedItem(
                model.guaranteedItemOutputs()
                    .size(),
                sureSlots > 1,
                alternatives,
                model.hasAnyFluidOutput(),
                chanceOutput,
                hidden);
        } else if (model.hasAnyFluidOutput()) {
            stats.acceptedFluidOnly(!model.hasGuaranteedFluidOutput(), alternatives, chanceOutput, hidden);
        } else {
            stats.acceptedChanceOnly(alternatives, hidden);
        }
    }

    private static void addChoice(Map<String, Choice> choices, ItemStack stack, int count) {
        ItemKey key = ItemKey.of(stack);
        if (key == null || count <= 0) {
            return;
        }
        String id = key.hashCode() + ":" + key.getDamage() + ":" + count + ":" + key;
        if (!choices.containsKey(id)) {
            choices.put(id, new Choice(key, count));
        }
    }

    private static void addVatChoice(List<ItemSlotChoice> choices, ItemStack stack, int count, float multiplier) {
        ItemKey key = ItemKey.of(stack);
        if (key == null || count <= 0) {
            return;
        }
        for (ItemSlotChoice existing : choices) {
            if (existing.key.equals(key) && existing.count == count && existing.multiplier == multiplier) {
                return;
            }
        }
        choices.add(new ItemSlotChoice(key, count, multiplier));
    }

    private static final class Choice {

        final ItemKey key;
        final int count;

        Choice(ItemKey key, int count) {
            this.key = key;
            this.count = count;
        }
    }

    private static final class ItemSlotChoice {

        final ItemKey key;
        final int count;
        final float multiplier;

        ItemSlotChoice(ItemKey key, int count, float multiplier) {
            this.key = key;
            this.count = count;
            this.multiplier = multiplier;
        }
    }

    private static List<?> managerRecipes(String managerClass) throws Exception {
        Class<?> type = Class.forName(managerClass);
        Method getInstance = type.getMethod("getInstance");
        Object manager = getInstance.invoke(null);
        if (manager == null) {
            return null;
        }
        Method getRecipes = manager.getClass()
            .getMethod("getRecipes");
        Object value = getRecipes.invoke(manager);
        return value instanceof List ? (List<?>) value : null;
    }

    private static boolean isClassPresent(String name) {
        try {
            Class.forName(name, false, EnderIoRecipeReader.class.getClassLoader());
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean validStack(ItemStack stack) {
        return stack != null && stack.getItem() != null && stack.stackSize > 0;
    }

    private static boolean validFluid(FluidStack stack) {
        return stack != null && stack.getFluid() != null && stack.amount > 0;
    }

    private static int intValue(Object value, int fallback) {
        return value instanceof Number ? ((Number) value).intValue() : fallback;
    }

    private static float floatValue(Object value, float fallback) {
        return value instanceof Number ? ((Number) value).floatValue() : fallback;
    }

    private static Object invoke(Object target, String name) {
        if (target == null) {
            return null;
        }
        try {
            Method method = target.getClass()
                .getMethod(name);
            if (method.getParameterTypes().length != 0) {
                return null;
            }
            method.setAccessible(true);
            return method.invoke(target);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
