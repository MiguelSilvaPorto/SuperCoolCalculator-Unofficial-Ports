/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Reflection reader for Railcraft Coke Oven and Blast Furnace, the two Railcraft machines
 * that are both enabled in GTNH and safe to drive through their normal inventory slots.
 * The Rock Crusher is disabled in GTNH, the Steam Oven duplicates the furnace and the
 * Rolling Machine uses a 3x3 crafting grid, so they are deliberately not wrapped.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Reads Railcraft Coke Oven and Blast Furnace recipes through the public crafting API. */
public final class RailcraftRecipeReader {

    public static final String COKE_OVEN = "railcraft:coke_oven";
    public static final String BLAST_FURNACE = "railcraft:blast_furnace";

    private static final String RAILCRAFT_MANAGER = "mods.railcraft.api.crafting.RailcraftCraftingManager";

    private RailcraftRecipeReader() {}

    public static boolean isSupported(String machineType) {
        return COKE_OVEN.equals(machineType) || BLAST_FURNACE.equals(machineType);
    }

    public static int knownListCount() {
        return isClassPresent(RAILCRAFT_MANAGER) ? 2 : 0;
    }

    public static MachineRecipeReadResult read(String machineType) {
        if (!isSupported(machineType)) {
            return new MachineRecipeReadResult(null, new MachineRecipeStats.Builder(machineType).build());
        }
        try {
            Class<?> managerClass = Class.forName(RAILCRAFT_MANAGER);
            String fieldName = COKE_OVEN.equals(machineType) ? "cokeOven" : "blastFurnace";
            Field field = managerClass.getField(fieldName);
            Object manager = field.get(null);
            if (manager == null) {
                return new MachineRecipeReadResult(null, new MachineRecipeStats.Builder(machineType).build());
            }
            Method getRecipes = manager.getClass()
                .getMethod("getRecipes");
            Object value = getRecipes.invoke(manager);
            return readRecipes(machineType, value instanceof List ? (List<?>) value : null);
        } catch (Throwable ignored) {
            return new MachineRecipeReadResult(null, new MachineRecipeStats.Builder(machineType).build());
        }
    }

    /** Reads an already obtained list; package visible so tests need no mod start. */
    static MachineRecipeReadResult readRecipes(String machineType, List<?> recipes) {
        String type = machineType == null ? "railcraft:unknown" : machineType;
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
                    MachineRecipe model = COKE_OVEN.equals(type) ? readCoke(recipe, type, current, stats)
                        : readBlast(recipe, type, current, stats);
                    if (model != null) {
                        models.add(model);
                    }
                } catch (Throwable ignored) {
                    stats.refused(MachineRecipeStats.Refusal.MALFORMED);
                }
            }
        }
        return new MachineRecipeReadResult(models, stats.build());
    }

    private static MachineRecipe readCoke(Object recipe, String machineType, int ordinal,
        MachineRecipeStats.Builder stats) {
        Object inputValue = invoke(recipe, "getInput");
        if (!(inputValue instanceof ItemStack) || !valid((ItemStack) inputValue)) {
            stats.refused(MachineRecipeStats.Refusal.NO_INPUT);
            return null;
        }
        ItemKey inputKey = ItemKey.of((ItemStack) inputValue);
        if (inputKey == null) {
            stats.refused(MachineRecipeStats.Refusal.MALFORMED);
            return null;
        }
        List<MachineRecipe.ItemOutput> itemOutputs = new ArrayList<MachineRecipe.ItemOutput>();
        Object outputValue = invoke(recipe, "getOutput");
        if (outputValue instanceof ItemStack) {
            ItemStack output = (ItemStack) outputValue;
            if (valid(output)) {
                ItemKey key = ItemKey.of(output);
                if (key != null) {
                    itemOutputs.add(new MachineRecipe.ItemOutput(key, Math.max(1, output.stackSize), 10000));
                }
            }
        }
        List<MachineRecipe.FluidOutput> fluidOutputs = new ArrayList<MachineRecipe.FluidOutput>();
        Object fluidValue = invoke(recipe, "getFluidOutput");
        if (fluidValue instanceof FluidStack) {
            FluidStack fluid = (FluidStack) fluidValue;
            if (fluid.getFluid() != null && fluid.amount > 0) {
                if (fluid.amount > RecipeFluid.MAX_AMOUNT) {
                    stats.refused(MachineRecipeStats.Refusal.FLUID_AMOUNT);
                    return null;
                }
                FluidKey key = FluidKey.of(fluid);
                if (key != null) {
                    fluidOutputs.add(new MachineRecipe.FluidOutput(key, fluid.amount, 10000));
                }
            }
        }
        if (itemOutputs.isEmpty() && fluidOutputs.isEmpty()) {
            stats.refused(MachineRecipeStats.Refusal.NO_OUTPUT);
            return null;
        }
        MachineRecipe model = new MachineRecipe(
            machineType,
            COKE_OVEN,
            ordinal,
            new MachineRecipe.ItemInput[] {
                new MachineRecipe.ItemInput(new ItemKey[] { inputKey }, new int[] { 1 }, false, 0) },
            null,
            itemOutputs.toArray(new MachineRecipe.ItemOutput[0]),
            fluidOutputs.toArray(new MachineRecipe.FluidOutput[0]),
            false,
            intValue(invoke(recipe, "getCookTime"), 0),
            0,
            0);
        if (model.hasGuaranteedItemOutput()) {
            stats.acceptedItem(
                model.guaranteedItemOutputs()
                    .size(),
                false,
                false,
                model.hasAnyFluidOutput(),
                false,
                false);
        } else {
            stats.acceptedFluidOnly(!model.hasGuaranteedFluidOutput(), false, false, false);
        }
        return model;
    }

    private static MachineRecipe readBlast(Object recipe, String machineType, int ordinal,
        MachineRecipeStats.Builder stats) {
        Object inputValue = invoke(recipe, "getInput");
        if (!(inputValue instanceof ItemStack) || !valid((ItemStack) inputValue)) {
            stats.refused(MachineRecipeStats.Refusal.NO_INPUT);
            return null;
        }
        ItemKey inputKey = ItemKey.of((ItemStack) inputValue);
        if (inputKey == null) {
            stats.refused(MachineRecipeStats.Refusal.MALFORMED);
            return null;
        }
        Object outputValue = invoke(recipe, "getOutput");
        if (!(outputValue instanceof ItemStack) || !valid((ItemStack) outputValue)) {
            stats.refused(MachineRecipeStats.Refusal.NO_OUTPUT);
            return null;
        }
        ItemStack output = (ItemStack) outputValue;
        ItemKey outputKey = ItemKey.of(output);
        if (outputKey == null) {
            stats.refused(MachineRecipeStats.Refusal.MALFORMED);
            return null;
        }
        int count = intValue(invoke(recipe, "getOutputStackSize"), output.stackSize);
        if (count <= 0) {
            count = output.stackSize;
        }
        MachineRecipe model = new MachineRecipe(
            machineType,
            BLAST_FURNACE,
            ordinal,
            new MachineRecipe.ItemInput[] {
                new MachineRecipe.ItemInput(new ItemKey[] { inputKey }, new int[] { 1 }, false, 0) },
            null,
            new MachineRecipe.ItemOutput[] { new MachineRecipe.ItemOutput(outputKey, Math.max(1, count), 10000) },
            null,
            false,
            intValue(invoke(recipe, "getCookTime"), 0),
            0,
            0);
        stats.acceptedItem(1, false, false, false, false, false);
        return model;
    }

    private static boolean isClassPresent(String name) {
        try {
            Class.forName(name, false, RailcraftRecipeReader.class.getClassLoader());
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean valid(ItemStack stack) {
        return stack != null && stack.getItem() != null && stack.stackSize > 0;
    }

    private static int intValue(Object value, int fallback) {
        return value instanceof Number ? ((Number) value).intValue() : fallback;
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
