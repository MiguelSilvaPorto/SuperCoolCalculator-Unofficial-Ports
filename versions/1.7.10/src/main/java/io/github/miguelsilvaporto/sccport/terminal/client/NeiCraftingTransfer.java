/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Optional NEI recipe transfer bridge. NEI is never a compile or runtime requirement; the API
 * is only touched by reflection after Loader.isModLoaded("NotEnoughItems") returns true.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.client.nei.NeiAnswers;
import io.github.miguelsilvaporto.sccport.terminal.CraftingGridState;
import io.github.miguelsilvaporto.sccport.terminal.GridFill;

/** Registers an NEI IOverlayHandler for {@link GuiCraftingTerminal} when NEI is installed. */
@SideOnly(Side.CLIENT)
public final class NeiCraftingTransfer {

    public static final String MOD_ID = "NotEnoughItems";
    private static boolean attempted;
    private static boolean installed;
    private static boolean warned;

    private NeiCraftingTransfer() {}

    public static boolean available() {
        try {
            return Loader.isModLoaded(MOD_ID);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void ensure() {
        if (attempted || !available()) {
            return;
        }
        attempted = true;
        try {
            Class<?> api = Class.forName("codechicken.nei.api.API");
            Class<?> overlayInterface = Class.forName("codechicken.nei.api.IOverlayHandler");
            Object handler = Proxy.newProxyInstance(
                NeiCraftingTransfer.class.getClassLoader(),
                new Class<?>[] { overlayInterface },
                new Handler());
            api.getMethod("registerGuiOverlayHandler", Class.class, overlayInterface, String.class)
                .invoke(null, GuiCraftingTerminal.class, handler, "crafting");
            installed = true;
        } catch (Throwable error) {
            if (!warned) {
                warned = true;
                SccPort.LOG
                    .warn("Could not register the crafting terminal recipe transfer with NEI: {}", error.toString());
            }
        }
    }

    public static boolean installed() {
        return installed;
    }

    private static final class Handler implements InvocationHandler {

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            String name = method.getName();
            if ("toString".equals(name)) {
                return "SccCraftingTerminalNeiTransfer";
            }
            if ("hashCode".equals(name)) {
                return Integer.valueOf(System.identityHashCode(proxy));
            }
            if ("equals".equals(name)) {
                return Boolean.valueOf(proxy == (args == null || args.length == 0 ? null : args[0]));
            }
            if ("overlayRecipe".equals(name)) {
                if (args != null && args.length >= 4 && args[0] instanceof GuiCraftingTerminal) {
                    transfer((GuiCraftingTerminal) args[0], args[1], args[2]);
                }
                return null;
            }
            if ("transferRecipe".equals(name)) {
                if (args != null && args.length >= 3 && args[0] instanceof GuiCraftingTerminal) {
                    boolean ok = transfer((GuiCraftingTerminal) args[0], args[1], args[2]);
                    if (args[3] instanceof Number) {
                        return Integer.valueOf(ok ? Math.max(1, ((Number) args[3]).intValue()) : 0);
                    }
                    return Integer.valueOf(ok ? 1 : 0);
                }
                return Integer.valueOf(0);
            }
            if ("canFillCraftingGrid".equals(name)) {
                return Boolean.valueOf(args != null && args.length > 0 && args[0] instanceof GuiCraftingTerminal);
            }
            if ("requireShiftForOverlayRecipe".equals(name)) {
                return Boolean.FALSE;
            }
            if ("presenceOverlay".equals(name) && args != null
                && args.length >= 3
                && args[0] instanceof GuiCraftingTerminal) {
                return present((GuiCraftingTerminal) args[0], args[1], args[2], method);
            }
            return NeiAnswers.unknown(method);
        }
    }

    /** Which ingredients are at hand: in the network, in the grid or with the player. Empty lets NEI look itself. */
    private static Object present(GuiCraftingTerminal gui, Object recipe, Object index, Method question) {
        try {
            List<?> slots = slots(recipe, index);
            GridFill fill = GridFill.choose(accepted(slots), gui.itemsAtHand());
            Constructor<?> state = null;
            for (Constructor<?> each : Class.forName("codechicken.nei.recipe.GuiOverlayButton$ItemOverlayState")
                .getConstructors()) {
                if (each.getParameterTypes().length == 2) {
                    state = each;
                }
            }
            if (state != null) {
                List<Object> found = new ArrayList<Object>();
                for (int i = 0; i < slots.size(); i++) {
                    if (fill.targets[i] != null) {
                        found.add(state.newInstance(slots.get(i), Boolean.valueOf(fill.present[i])));
                    }
                }
                return found;
            }
        } catch (Throwable error) {
            if (!warned) {
                warned = true;
                SccPort.LOG.warn("Could not tell NEI which ingredients are at hand", error);
            }
        }
        return NeiAnswers.unknown(question);
    }

    private static List<?> slots(Object recipe, Object index) throws ReflectiveOperationException {
        Object slots = Class.forName("codechicken.nei.recipe.IRecipeHandler")
            .getMethod("getIngredientStacks", int.class)
            .invoke(recipe, index);
        return slots instanceof List ? (List<?>) slots : Collections.emptyList();
    }

    private static List<List<ItemStack>> accepted(List<?> slots) {
        List<List<ItemStack>> result = new ArrayList<List<ItemStack>>(slots.size());
        for (Object slot : slots) {
            result.add(slot == null ? Collections.<ItemStack>emptyList() : stacksOf(slot));
        }
        return result;
    }

    private static boolean transfer(GuiCraftingTerminal gui, Object recipe, Object recipeIndexObject) {
        if (gui == null || recipe == null || !(recipeIndexObject instanceof Number)) {
            return false;
        }
        try {
            Integer index = Integer.valueOf(((Number) recipeIndexObject).intValue());
            if (GuiScreen.isShiftKeyDown()) {
                Object result = Class.forName("codechicken.nei.recipe.IRecipeHandler")
                    .getMethod("getResultStack", int.class)
                    .invoke(recipe, index);
                List<ItemStack> made = result == null ? Collections.<ItemStack>emptyList() : stacksOf(result);
                if (!made.isEmpty()) {
                    gui.orderFromRecipe(made.get(0));
                    return true;
                }
            }
            List<?> slots = slots(recipe, index);
            GridFill fill = GridFill.choose(accepted(slots), gui.itemsAtHand());
            ItemStack[] targets = new ItemStack[CraftingGridState.SLOTS];
            boolean any = false;
            for (int i = 0; i < slots.size(); i++) {
                if (fill.targets[i] == null) {
                    continue;
                }
                int x = fieldInt(slots.get(i), "relx");
                int y = fieldInt(slots.get(i), "rely");
                int col = Math.max(0, Math.min(2, (x - 25 + 9) / 18));
                int row = Math.max(0, Math.min(2, (y - 6 + 9) / 18));
                targets[row * 3 + col] = fill.targets[i];
                any = true;
            }
            if (!any) {
                return false;
            }
            gui.requestRecipeTransfer(targets);
            return true;
        } catch (Throwable error) {
            if (!warned) {
                warned = true;
                SccPort.LOG.warn("Could not transfer an NEI recipe to the crafting terminal", error);
            }
            return false;
        }
    }

    private static int fieldInt(Object target, String name) {
        try {
            Field field = target.getClass()
                .getField(name);
            return field.getInt(target);
        } catch (Throwable ignored) {
            return name.equals("relx") ? 25 : 6;
        }
    }

    /** Everything that NEI accepts in one place, the shown one first. */
    private static List<ItemStack> stacksOf(Object positioned) {
        List<ItemStack> result = new ArrayList<ItemStack>();
        for (String name : new String[] { "item", "items" }) {
            try {
                Object value = positioned.getClass()
                    .getField(name)
                    .get(positioned);
                for (ItemStack stack : value instanceof ItemStack[] ? (ItemStack[]) value
                    : new ItemStack[] { (ItemStack) value }) {
                    if (stack != null && stack.getItem() != null && stack.stackSize > 0) {
                        result.add(stack);
                    }
                }
            } catch (ReflectiveOperationException | ClassCastException ignored) {
                // Another NEI version may have only one of the two.
            }
        }
        return result;
    }
}
