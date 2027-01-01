/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Reads the hovered inventory slot or NEI item and detects text fields like the SCC Manual
 * shortcut (guide/client/GuideHover.java, GuideClientEvents.java). Port addition on top of Super
 * Cool Calculator 1.7.3 (MIT, XxRonaldxX): the calculator opens on the item under the cursor in
 * any inventory window and in NEI.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.calculator.client;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.ItemUnderMouse;

/** Finds the item under the mouse and tells whether a text field is taking the keys. */
@SideOnly(Side.CLIENT)
public final class CalculatorHover {

    private CalculatorHover() {}

    static ItemStack hovered(GuiScreen gui, int mouseX, int mouseY) {
        ItemStack nei = neiStack(mouseX, mouseY);
        if (nei != null) {
            return nei;
        }
        if (gui instanceof ItemUnderMouse) {
            try {
                ItemStack custom = ((ItemUnderMouse) gui).itemUnderMouse(mouseX, mouseY);
                if (custom != null && custom.getItem() != null) {
                    return custom.copy();
                }
            } catch (Throwable ignored) {
                // A screen with unusual state: fall back to the vanilla slot.
            }
        }
        return slotStack(gui);
    }

    private static ItemStack slotStack(GuiScreen gui) {
        if (!(gui instanceof GuiContainer)) {
            return null;
        }
        try {
            Field field = findField(GuiContainer.class, "theSlot", "field_147006_u", "field_75186_f");
            if (field == null) {
                return null;
            }
            Object value = field.get(gui);
            if (!(value instanceof Slot)) {
                return null;
            }
            ItemStack stack = ((Slot) value).getStack();
            return stack == null || stack.getItem() == null ? null : stack.copy();
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Optional NEI item list hover; NEI exposes the stack under the mouse through LayoutManager. */
    private static ItemStack neiStack(int mouseX, int mouseY) {
        try {
            Class<?> layout = Class.forName("codechicken.nei.LayoutManager");
            try {
                Method method = layout.getMethod("getStackUnderMouse");
                Object value = method.invoke(null);
                if (value instanceof ItemStack && ((ItemStack) value).getItem() != null) {
                    return ((ItemStack) value).copy();
                }
            } catch (NoSuchMethodException ignored) {
                // Older NEI builds only have the manager instance field.
            }
            Field field = layout.getField("instance");
            Object manager = field.get(null);
            if (manager != null) {
                Method method = manager.getClass()
                    .getMethod("getStackUnderMouse");
                Object value = method.invoke(manager);
                if (value instanceof ItemStack && ((ItemStack) value).getItem() != null) {
                    return ((ItemStack) value).copy();
                }
            }
        } catch (Throwable ignored) {
            // NEI is optional and may not be installed.
        }
        return null;
    }

    /** True when a search field or chat line would take the typed key. */
    public static boolean typing(GuiScreen gui) {
        if (gui == null || gui instanceof GuiChat) {
            return true;
        }
        for (Class<?> type = gui.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            Field[] fields;
            try {
                fields = type.getDeclaredFields();
            } catch (Throwable ignored) {
                continue;
            }
            for (Field field : fields) {
                if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                String fieldName = field.getName()
                    .toLowerCase(java.util.Locale.ROOT);
                String typeName = field.getType()
                    .getName();
                boolean likelyField = typeName.endsWith("GuiTextField") || typeName.endsWith("TextField")
                    || typeName.endsWith("SearchField")
                    || fieldName.contains("search")
                    || fieldName.contains("query");
                if (!likelyField) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    Object value = field.get(gui);
                    if (value == null) {
                        continue;
                    }
                    Method focused = findFocusedMethod(value.getClass());
                    if (focused != null && Boolean.TRUE.equals(focused.invoke(value))) {
                        return true;
                    }
                } catch (Throwable ignored) {
                    // a screen with unusual fields: assume not typing
                }
            }
        }
        return false;
    }

    private static Method findFocusedMethod(Class<?> type) {
        for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
            try {
                Method method = current.getDeclaredMethod("isFocused");
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException ignored) {
                // try superclass
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }

    private static Field findField(Class<?> type, String... names) {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            for (String name : names) {
                try {
                    Field field = current.getDeclaredField(name);
                    field.setAccessible(true);
                    return field;
                } catch (NoSuchFieldException ignored) {
                    // try the next name / superclass
                }
            }
        }
        return null;
    }
}
