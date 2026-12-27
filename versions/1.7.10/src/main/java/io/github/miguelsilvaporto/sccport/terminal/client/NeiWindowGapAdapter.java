/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Optional Not Enough Items adapter: registered only when the NEI mod is present.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt for the original window rules.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Collections;

import net.minecraft.client.gui.inventory.GuiContainer;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Reflective NEI adapter. Loaded by {@link NeiWindowGap} after NEI is found. */
@SideOnly(Side.CLIENT)
public final class NeiWindowGapAdapter {

    private NeiWindowGapAdapter() {}

    public static boolean install() throws Exception {
        Class<?> handlerInterface = Class.forName("codechicken.nei.api.INEIGuiHandler");
        Object handler = Proxy.newProxyInstance(
            NeiWindowGapAdapter.class.getClassLoader(),
            new Class<?>[] { handlerInterface },
            new InvocationHandler() {

                @Override
                public Object invoke(Object proxy, Method method, Object[] args) {
                    String name = method.getName();
                    if ("hideItemPanelSlot".equals(name) && args != null
                        && args.length == 5
                        && args[0] instanceof GuiContainer) {
                        GuiContainer gui = (GuiContainer) args[0];
                        if (gui instanceof SccContainerScreen) {
                            return Boolean.valueOf(
                                ((SccContainerScreen<?>) gui).hidesNeiArea(
                                    intValue(args[1]),
                                    intValue(args[2]),
                                    intValue(args[3]),
                                    intValue(args[4])));
                        }
                        return Boolean.FALSE;
                    }
                    if ("modifyVisiblity".equals(name) && args != null && args.length >= 2) {
                        if (args[0] instanceof SccContainerScreen && args[1] != null
                            && ((SccContainerScreen<?>) args[0]).hidesNeiPanel()) {
                            hideNei(args[1]);
                        }
                        return args[1];
                    }
                    if ("getItemSpawnSlots".equals(name)) {
                        return Collections.emptyList();
                    }
                    if ("getInventoryAreas".equals(name)) {
                        return null;
                    }
                    if ("handleDragNDrop".equals(name) || "handleClick".equals(name)
                        || "handleScroll".equals(name)
                        || "handleKeyPress".equals(name)) {
                        return Boolean.FALSE;
                    }
                    Class<?> returnType = method.getReturnType();
                    if (returnType == boolean.class) {
                        return Boolean.FALSE;
                    }
                    if (returnType == int.class) {
                        return Integer.valueOf(0);
                    }
                    return null;
                }
            });
        Class<?> api = Class.forName("codechicken.nei.api.API");
        api.getMethod("registerNEIGuiHandler", handlerInterface)
            .invoke(null, handler);
        return true;
    }

    public static boolean mouseClicked(GuiContainer gui, int mouseX, int mouseY, int mouseButton) throws Exception {
        Class<?> managerClass = Class.forName("codechicken.nei.guihook.GuiContainerManager");
        Object manager = managerClass.getMethod("getManager", GuiContainer.class)
            .invoke(null, gui);
        if (manager == null) {
            return false;
        }
        Object result = managerClass.getMethod("mouseClicked", int.class, int.class, int.class)
            .invoke(manager, Integer.valueOf(mouseX), Integer.valueOf(mouseY), Integer.valueOf(mouseButton));
        return Boolean.TRUE.equals(result);
    }

    private static void hideNei(Object visibility) {
        try {
            visibility.getClass()
                .getField("showNEI")
                .setBoolean(visibility, false);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // Another NEI version can omit the flag; the slot handler still keeps the window clear.
        }
    }

    private static int intValue(Object value) {
        return value instanceof Number ? ((Number) value).intValue() : 0;
    }
}
