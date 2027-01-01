/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Reflective NEI adapter for the own-recipe editor. Loaded only when NEI is present; all NEI
 * types stay as strings so the mod works without it and the dedicated server never loads this.
 */
package io.github.miguelsilvaporto.sccport.client;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.processing.CustomRecipeDraft;

@SideOnly(Side.CLIENT)
public final class NeiCustomRecipeAdapter {

    private NeiCustomRecipeAdapter() {}

    public static boolean install() throws Exception {
        Class<?> guiHandlerInterface = Class.forName("codechicken.nei.api.INEIGuiHandler");
        Object guiHandler = Proxy.newProxyInstance(
            NeiCustomRecipeAdapter.class.getClassLoader(),
            new Class<?>[] { guiHandlerInterface },
            new GuiHandler());
        Class<?> api = Class.forName("codechicken.nei.api.API");
        api.getMethod("registerNEIGuiHandler", guiHandlerInterface)
            .invoke(null, guiHandler);

        Class<?> overlayInterface = Class.forName("codechicken.nei.api.IOverlayHandler");
        Object overlay = Proxy.newProxyInstance(
            NeiCustomRecipeAdapter.class.getClassLoader(),
            new Class<?>[] { overlayInterface },
            new OverlayHandler());
        Method register = api.getMethod("registerGuiOverlayHandler", Class.class, overlayInterface, String.class);
        for (String identifier : new String[] { "crafting", "smelting", "brewing", "custom", "recipe" }) {
            try {
                register.invoke(null, CustomRecipeScreen.class, overlay, identifier);
            } catch (Throwable ignored) {
                // a different NEI version may not accept an identifier
            }
        }
        return true;
    }

    private static final class GuiHandler implements InvocationHandler {

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            String name = method.getName();
            if ("toString".equals(name)) {
                return "SccCustomRecipeNeiHandler";
            }
            if ("hashCode".equals(name)) {
                return Integer.valueOf(System.identityHashCode(proxy));
            }
            if ("equals".equals(name)) {
                return Boolean.valueOf(proxy == (args == null || args.length == 0 ? null : args[0]));
            }
            if ("handleDragNDrop".equals(name) && args != null && args.length >= 4) {
                ProcessingCalculatorScreen supply = args[0] instanceof ProcessingCalculatorScreen
                    ? (ProcessingCalculatorScreen) args[0]
                    : null;
                for (int i = 3; supply != null && i < args.length; i++) {
                    Object dragged = draggedOf(args[i]);
                    if (dragged != null) {
                        return Boolean.valueOf(supply.dropFuelAt(intArg(args, 1, -1), intArg(args, 2, -1), dragged));
                    }
                }
                CustomRecipeScreen screen = screenOf(args[0]);
                if (screen != null) {
                    int mouseX = intArg(args, 1, -1);
                    int mouseY = intArg(args, 2, -1);
                    if (mouseX >= 0 && mouseY >= 0) {
                        for (int i = 3; i < args.length; i++) {
                            Object dragged = draggedOf(args[i]);
                            if (dragged != null) {
                                return Boolean.valueOf(screen.dropGhostAt(mouseX, mouseY, dragged));
                            }
                        }
                    }
                }
                return Boolean.FALSE;
            }
            Class<?> returnType = method.getReturnType();
            if ("hideItemPanelSlot".equals(name) || "handleClick".equals(name)
                || "handleScroll".equals(name)
                || "handleKeyPress".equals(name)) {
                return Boolean.FALSE;
            }
            if (returnType == boolean.class) {
                return Boolean.FALSE;
            }
            if (returnType == int.class) {
                return Integer.valueOf(0);
            }
            if (List.class.isAssignableFrom(returnType)) {
                return new ArrayList<Object>();
            }
            return null;
        }
    }

    private static final class OverlayHandler implements InvocationHandler {

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            String name = method.getName();
            if ("toString".equals(name)) {
                return "SccCustomRecipeNeiOverlay";
            }
            if ("hashCode".equals(name)) {
                return Integer.valueOf(System.identityHashCode(proxy));
            }
            if ("equals".equals(name)) {
                return Boolean.valueOf(proxy == (args == null || args.length == 0 ? null : args[0]));
            }
            if (("overlayRecipe".equals(name) || "transferRecipe".equals(name)) && args != null && args.length >= 3) {
                CustomRecipeScreen screen = screenOf(args[0]);
                if (screen != null) {
                    Object recipe = args[1];
                    int recipeIndex = intArg(args, 2, 0);
                    if (!transfer(screen, recipe, recipeIndex)) {
                        return Integer.valueOf(0);
                    }
                    return method.getReturnType() == boolean.class ? Boolean.TRUE : Integer.valueOf(1);
                }
            }
            if (method.getReturnType() == boolean.class) {
                return Boolean.FALSE;
            }
            if (method.getReturnType() == int.class) {
                return Integer.valueOf(0);
            }
            return null;
        }
    }

    private static boolean transfer(CustomRecipeScreen screen, Object recipe, int recipeIndex) {
        return screen != null && screen.applyViewerRecipe(recipe, recipeIndex);
    }

    /** Fills the draft with a recipe of the viewer; false when there is nothing in it. */
    static boolean fill(CustomRecipeDraft draft, Object recipe, int recipeIndex) {
        if (draft == null || recipe == null) {
            return false;
        }
        try {
            List<ItemStack> inputs = new ArrayList<ItemStack>();
            Object stacks = call(recipe, "getIngredientStacks", Integer.valueOf(recipeIndex));
            if (stacks instanceof List) {
                for (Object positioned : (List<?>) stacks) {
                    ItemStack stack = firstStack(positioned);
                    if (stack != null) {
                        inputs.add(stack);
                    }
                }
            }
            List<ItemStack> outputs = new ArrayList<ItemStack>();
            Object result = call(recipe, "getResultStack", Integer.valueOf(recipeIndex));
            if (result instanceof ItemStack) {
                outputs.add((ItemStack) result);
            } else if (result instanceof ItemStack[]) {
                for (ItemStack stack : (ItemStack[]) result) {
                    if (stack != null) {
                        outputs.add(stack);
                    }
                }
            }
            // GregTech names no result and lists what it gives here; for others it is fuel and the like.
            boolean results = outputs.isEmpty();
            Object others = call(recipe, "getOtherStacks", Integer.valueOf(recipeIndex));
            if (others instanceof List) {
                for (Object positioned : (List<?>) others) {
                    ItemStack stack = firstStack(positioned);
                    if (stack != null) {
                        (results ? outputs : inputs).add(stack);
                    }
                }
            }
            if (inputs.isEmpty() && outputs.isEmpty()) {
                return false;
            }
            draft.applyViewer(outputs, inputs);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static CustomRecipeScreen screenOf(Object value) {
        return value instanceof CustomRecipeScreen ? (CustomRecipeScreen) value : null;
    }

    private static int intArg(Object[] args, int index, int fallback) {
        if (args == null || index < 0 || index >= args.length || !(args[index] instanceof Number)) {
            return fallback;
        }
        return ((Number) args[index]).intValue();
    }

    private static Object draggedOf(Object value) {
        if (value instanceof ItemStack || value instanceof ItemStack[] || value instanceof FluidStack) {
            return value;
        }
        if (value == null) {
            return null;
        }
        try {
            Field items = value.getClass()
                .getField("items");
            Object found = items.get(value);
            if (found instanceof ItemStack[] && ((ItemStack[]) found).length > 0) {
                return found;
            }
        } catch (Throwable ignored) {
            // try the next shape
        }
        try {
            Field item = value.getClass()
                .getField("item");
            Object found = item.get(value);
            if (found instanceof ItemStack) {
                return found;
            }
        } catch (Throwable ignored) {
            // not a positioned stack
        }
        try {
            Field fluid = value.getClass()
                .getField("fluid");
            Object found = fluid.get(value);
            if (found instanceof FluidStack) {
                return found;
            }
        } catch (Throwable ignored) {
            // not a fluid drag
        }
        return null;
    }

    private static ItemStack firstStack(Object positioned) {
        if (positioned == null) {
            return null;
        }
        if (positioned instanceof ItemStack) {
            return (ItemStack) positioned;
        }
        try {
            Field items = positioned.getClass()
                .getField("items");
            Object value = items.get(positioned);
            if (value instanceof ItemStack[]) {
                for (ItemStack stack : (ItemStack[]) value) {
                    if (stack != null && stack.getItem() != null && stack.stackSize > 0) {
                        return stack;
                    }
                }
            }
        } catch (Throwable ignored) {
            // try legacy item field
        }
        try {
            Field item = positioned.getClass()
                .getField("item");
            Object value = item.get(positioned);
            if (value instanceof ItemStack) {
                return (ItemStack) value;
            }
        } catch (Throwable ignored) {
            // no single item
        }
        return null;
    }

    private static Object call(Object target, String name, Object... args) {
        if (target == null) {
            return null;
        }
        for (Method method : target.getClass()
            .getMethods()) {
            if (!method.getName()
                .equals(name) || method.getParameterTypes().length != args.length) {
                continue;
            }
            try {
                method.setAccessible(true);
                return method.invoke(target, args);
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }
}
