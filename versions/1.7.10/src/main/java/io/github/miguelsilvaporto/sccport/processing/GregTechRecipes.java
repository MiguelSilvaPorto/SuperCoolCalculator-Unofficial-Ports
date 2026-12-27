/*
 * Part of Super Cool Calculator (Unofficial Port).
 * GregTech single block recipes as taught recipes; shapes, moulds and programmed circuits are
 * tools (never consumed), chance outputs are not promised. Adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX), calc/ViewerRecipeSource.java and docs/research/machine-crafting.md
 * (GT5U RecipeMap / GTRecipe). Uses reflection so GregTech stays optional at compile time.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Reads GregTech recipe maps into {@link TaughtRecipe} objects. */
public final class GregTechRecipes {

    private static volatile Method integratedCircuitCheck;
    private static volatile boolean integratedCircuitChecked;

    private GregTechRecipes() {}

    /** Stable machine type key shared by the recipe reader and the machine adapter. */
    public static String machineType(Object map) {
        if (map == null) {
            return "";
        }
        Object name = field(map, "unlocalizedName");
        if (name == null) {
            name = invoke(map, "getUnlocalizedName");
        }
        if (name == null) {
            return "";
        }
        String value = String.valueOf(name);
        return value.isEmpty() ? "" : "gregtech:" + value;
    }

    public static boolean isToolStack(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        if (stack.stackSize <= 0) {
            return true;
        }
        if (isIntegratedCircuit(stack)) {
            return true;
        }
        String name;
        try {
            name = stack.getItem()
                .getUnlocalizedName();
        } catch (Throwable ignored) {
            name = null;
        }
        if (name != null) {
            String lower = name.toLowerCase(Locale.ROOT);
            if (lower.contains("shape") || lower.contains("mold")
                || lower.contains("mould")
                || lower.contains("cast")) {
                return true;
            }
        }
        String cls = stack.getItem()
            .getClass()
            .getSimpleName()
            .toLowerCase(Locale.ROOT);
        return cls.contains("shape") || cls.contains("mold") || cls.contains("mould");
    }

    private static boolean isIntegratedCircuit(ItemStack stack) {
        if (!integratedCircuitChecked) {
            synchronized (GregTechRecipes.class) {
                if (!integratedCircuitChecked) {
                    try {
                        Class<?> utility = Class.forName("gregtech.api.util.GTUtility");
                        Method method = utility.getMethod("isAnyIntegratedCircuit", ItemStack.class);
                        integratedCircuitCheck = method;
                    } catch (Throwable ignored) {
                        integratedCircuitCheck = null;
                    }
                    integratedCircuitChecked = true;
                }
            }
        }
        Method method = integratedCircuitCheck;
        if (method == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(method.invoke(null, stack));
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** All deterministic item-only recipes of one map. */
    public static List<TaughtRecipe> recipes(Object map) {
        if (map == null) {
            return Collections.emptyList();
        }
        Collection<?> all;
        try {
            Object value = invoke(map, "getAllRecipes");
            if (!(value instanceof Collection)) {
                return Collections.emptyList();
            }
            all = (Collection<?>) value;
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
        List<TaughtRecipe> result = new ArrayList<TaughtRecipe>();
        String type = machineType(map);
        Object mapNameValue = field(map, "unlocalizedName");
        String mapName = mapNameValue == null ? "map" : String.valueOf(mapNameValue);
        for (Object recipe : all) {
            TaughtRecipe taught = convert(recipe, type, mapName);
            if (taught != null) {
                result.add(taught);
            }
        }
        return result;
    }

    public static TaughtRecipe convert(Object recipe, String machineType, String mapName) {
        if (recipe == null) {
            return null;
        }
        try {
            if (boolField(recipe, "mFakeRecipe") || boolField(recipe, "mHidden")
                || !boolFieldDefaultTrue(recipe, "mEnabled")) {
                return null;
            }
            if (hasFluid(recipe, "mFluidInputs") || hasFluid(recipe, "mFluidOutputs")) {
                return null;
            }
            int special = intField(recipe, "mSpecialValue", 0);
            if (special == -100 || special == -200 || special == -300) {
                return null;
            }
            Object outputs = field(recipe, "mOutputs");
            Object chances = field(recipe, "mOutputChances");
            if (outputs == null || !outputs.getClass()
                .isArray()) {
                return null;
            }
            int outputIndex = -1;
            ItemStack output = null;
            int outputLength = Array.getLength(outputs);
            for (int i = 0; i < outputLength; i++) {
                Object value = Array.get(outputs, i);
                if (!(value instanceof ItemStack)) {
                    continue;
                }
                ItemStack candidate = (ItemStack) value;
                if (candidate.getItem() == null || candidate.stackSize <= 0) {
                    continue;
                }
                if (!deterministic(chances, i)) {
                    continue;
                }
                outputIndex = i;
                output = candidate;
                break;
            }
            if (output == null) {
                return null;
            }
            Object inputs = field(recipe, "mInputs");
            if (inputs == null || !inputs.getClass()
                .isArray()) {
                return null;
            }
            List<RecipeIngredient> ingredients = new ArrayList<RecipeIngredient>();
            boolean consumed = false;
            int inputLength = Array.getLength(inputs);
            for (int i = 0; i < inputLength; i++) {
                Object value = Array.get(inputs, i);
                if (!(value instanceof ItemStack)) {
                    continue;
                }
                ItemStack input = (ItemStack) value;
                if (input.getItem() == null) {
                    continue;
                }
                ItemKey key = ItemKey.of(input);
                if (key == null) {
                    continue;
                }
                if (isToolStack(input)) {
                    if (!containsTool(ingredients, key)) {
                        ingredients.add(new RecipeIngredient(key, 1, true));
                    }
                } else if (input.stackSize > 0) {
                    ingredients.add(new RecipeIngredient(key, input.stackSize, false));
                    consumed = true;
                }
            }
            if (!consumed || ingredients.isEmpty()) {
                return null;
            }
            String id = "gt:" + mapName
                + ":"
                + Integer.toHexString(System.identityHashCode(recipe))
                + ":"
                + outputIndex;
            return new TaughtRecipe(id, machineType, ItemKey.of(output), output.stackSize, ingredients);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean deterministic(Object chances, int index) {
        if (chances == null || !chances.getClass()
            .isArray() || index >= Array.getLength(chances)) {
            return true;
        }
        Object value = Array.get(chances, index);
        if (!(value instanceof Number)) {
            return true;
        }
        return ((Number) value).intValue() >= 10000;
    }

    private static boolean hasFluid(Object recipe, String fieldName) {
        Object fluids = field(recipe, fieldName);
        if (fluids == null || !fluids.getClass()
            .isArray()) {
            return false;
        }
        int length = Array.getLength(fluids);
        for (int i = 0; i < length; i++) {
            Object value = Array.get(fluids, i);
            if (value instanceof FluidStack) {
                FluidStack stack = (FluidStack) value;
                if (stack.getFluid() != null && stack.amount > 0) {
                    return true;
                }
            } else if (value != null && !value.getClass()
                .isArray()) {
                    return true;
                }
        }
        return false;
    }

    private static boolean containsTool(List<RecipeIngredient> ingredients, ItemKey key) {
        for (RecipeIngredient ingredient : ingredients) {
            if (ingredient.isTool() && ingredient.item()
                .equals(key)) {
                return true;
            }
        }
        return false;
    }

    static Object field(Object target, String name) {
        if (target == null) {
            return null;
        }
        Class<?> type = target.getClass();
        while (type != null && type != Object.class) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(target);
            } catch (NoSuchFieldException ignored) {
                type = type.getSuperclass();
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }

    static boolean boolField(Object target, String name) {
        Object value = field(target, name);
        return value instanceof Boolean && ((Boolean) value).booleanValue();
    }

    static boolean boolFieldDefaultTrue(Object target, String name) {
        Object value = field(target, name);
        return !(value instanceof Boolean) || ((Boolean) value).booleanValue();
    }

    static int intField(Object target, String name, int fallback) {
        Object value = field(target, name);
        return value instanceof Number ? ((Number) value).intValue() : fallback;
    }

    static Object invoke(Object target, String name) {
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
