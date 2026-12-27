/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Reads the hovered inventory and NEI item for the SCC Manual item-page shortcut, a port addition
 * on top of Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.guide.client;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Finds the item under the mouse in container screens and in the optional NEI item list. */
@SideOnly(Side.CLIENT)
final class GuideHover {

    private GuideHover() {}

    static ItemStack hovered(GuiScreen gui, int mouseX, int mouseY) {
        ItemStack slot = slotStack(gui);
        if (slot != null) {
            return slot;
        }
        return neiStack();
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

    private static ItemStack neiStack() {
        try {
            Class<?> layout = Class.forName("codechicken.nei.LayoutManager");
            Method method = layout.getMethod("getStackUnderMouse");
            Object value = method.invoke(null);
            if (value instanceof ItemStack) {
                ItemStack stack = (ItemStack) value;
                if (stack.getItem() != null) {
                    return stack.copy();
                }
            }
        } catch (Throwable ignored) {
            // NEI is optional and may not be installed.
        }
        return null;
    }
}
