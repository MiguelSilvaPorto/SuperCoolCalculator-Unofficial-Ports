/*
 * Part of Super Cool Calculator (Unofficial Port).
 * AE2 Inscriber recipes read through the public AE2 API so no compile-time AE2 dependency is
 * needed. Adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * calc/ViewerRecipeSource.java / compat/jei recipe handling.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Reads the registered Inscriber recipes (inputs, top/bottom press tools, output). */
public final class Ae2InscriberRecipes {

    private Ae2InscriberRecipes() {}

    /** Returns the taught recipes of the running AE2 instance, or an empty list when absent. */
    public static List<TaughtRecipe> recipes() {
        Object registry = inscriberRegistry();
        if (registry == null) {
            return Collections.emptyList();
        }
        try {
            Method getRecipes = registry.getClass()
                .getMethod("getRecipes");
            Object value = getRecipes.invoke(registry);
            if (!(value instanceof Collection)) {
                return Collections.emptyList();
            }
            List<TaughtRecipe> result = new ArrayList<TaughtRecipe>();
            int index = 0;
            for (Object recipe : (Collection<?>) value) {
                TaughtRecipe taught = convert(recipe, "ae2:" + (index++));
                if (taught != null) {
                    result.add(taught);
                }
            }
            return result;
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
    }

    private static Object inscriberRegistry() {
        try {
            Class<?> apiClass = Class.forName("appeng.api.AEApi");
            Method instance = apiClass.getMethod("instance");
            Object api = instance.invoke(null, (Object[]) null);
            if (api == null) {
                return null;
            }
            Method registries = api.getClass()
                .getMethod("registries");
            Object container = registries.invoke(api);
            if (container == null) {
                return null;
            }
            Method inscriber = container.getClass()
                .getMethod("inscriber");
            return inscriber.invoke(container);
        } catch (Throwable ignored) {
            return null;
        }
    }

    static TaughtRecipe convert(Object recipe, String id) {
        if (recipe == null) {
            return null;
        }
        try {
            ItemStack output = stack(recipe, "getOutput");
            if (output == null || output.stackSize <= 0) {
                return null;
            }
            List<RecipeIngredient> ingredients = new ArrayList<RecipeIngredient>();
            Object inputs = call(recipe, "getInputs");
            if (inputs instanceof Iterable) {
                for (Object each : (Iterable<?>) inputs) {
                    if (each instanceof ItemStack) {
                        ItemStack stack = (ItemStack) each;
                        if (stack.getItem() != null && stack.stackSize > 0) {
                            ingredients.add(new RecipeIngredient(ItemKey.of(stack), stack.stackSize, false));
                        }
                    }
                }
            }
            addOptionalTool(recipe, "getTopOptional", ingredients);
            addOptionalTool(recipe, "getBottomOptional", ingredients);
            if (ingredients.isEmpty()) {
                return null;
            }
            return new TaughtRecipe(
                id,
                Ae2InscriberTarget.MACHINE_TYPE,
                ItemKey.of(output),
                output.stackSize,
                ingredients);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void addOptionalTool(Object recipe, String methodName, List<RecipeIngredient> ingredients) {
        Object optional = call(recipe, methodName);
        if (optional == null) {
            return;
        }
        try {
            Method isPresent = optional.getClass()
                .getMethod("isPresent");
            isPresent.setAccessible(true);
            if (!Boolean.TRUE.equals(isPresent.invoke(optional))) {
                return;
            }
            Method get = optional.getClass()
                .getMethod("get");
            get.setAccessible(true);
            Object value = get.invoke(optional);
            if (!(value instanceof ItemStack)) {
                return;
            }
            ItemStack stack = (ItemStack) value;
            if (stack.getItem() == null) {
                return;
            }
            ItemKey key = ItemKey.of(stack);
            if (key == null) {
                return;
            }
            for (RecipeIngredient existing : ingredients) {
                if (existing.isTool() && existing.item()
                    .equals(key)) {
                    return;
                }
            }
            ingredients.add(new RecipeIngredient(key, 1, true));
        } catch (Throwable ignored) {
            // no optional tool in this recipe
        }
    }

    private static ItemStack stack(Object target, String name) {
        Object value = call(target, name);
        return value instanceof ItemStack ? (ItemStack) value : null;
    }

    private static Object call(Object target, String name) {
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
