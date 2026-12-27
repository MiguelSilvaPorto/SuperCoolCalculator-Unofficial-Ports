/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client-side entry points for the SCC Manual: tooltip search hint, key binding and item hover
 * shortcuts added by the port on top of Super Cool Calculator 1.7.3's GuideItem.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.guide.client;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;

import org.lwjgl.input.Keyboard;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.guide.GuideIndex;
import io.github.miguelsilvaporto.sccport.guide.GuideMod;
import io.github.miguelsilvaporto.sccport.guide.GuideText;

/** Item tooltip hint and the key that opens the manual page of the hovered item. */
@SideOnly(Side.CLIENT)
public final class GuideClientEvents {

    private boolean menuKeyDown;
    private boolean tickKeyDown;

    @SubscribeEvent
    public void onItemTooltip(ItemTooltipEvent event) {
        if (event == null || event.itemStack == null || event.toolTip == null) {
            return;
        }
        if (GuideIndex.location(event.itemStack) == null) {
            return;
        }
        String line = GuideText.trFormatted("scc.guide.item.open_hint", GuideKeys.keyName());
        if (!line.isEmpty()) {
            event.toolTip.add(EnumChatFormatting.DARK_GRAY + line);
        }
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event == null || event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null || mc.theWorld == null || mc.currentScreen != null) {
            tickKeyDown = false;
            return;
        }
        int key = GuideKeys.keyCode();
        boolean down = key > 0 && Keyboard.isKeyDown(key);
        if (down && !tickKeyDown && GuideMod.proxy != null) {
            GuideMod.proxy.openGuide("", "");
        }
        tickKeyDown = down;
    }

    @SubscribeEvent
    public void onGuiDraw(GuiScreenEvent.DrawScreenEvent.Post event) {
        if (event == null || event.gui == null) {
            return;
        }
        int key = GuideKeys.keyCode();
        boolean down = key > 0 && Keyboard.isKeyDown(key);
        if (event.gui instanceof GuideScreen || textFieldFocused(event.gui)) {
            menuKeyDown = down;
            return;
        }
        if (down && !menuKeyDown) {
            ItemStack stack = GuideHover.hovered(event.gui, event.mouseX, event.mouseY);
            GuideIndex.Location location = GuideIndex.location(stack);
            if (location != null) {
                Minecraft mc = Minecraft.getMinecraft();
                if (mc != null) {
                    mc.displayGuiScreen(new GuideScreen(location.chapterId(), location.head()));
                }
            }
        }
        menuKeyDown = down;
    }

    private static boolean textFieldFocused(GuiScreen gui) {
        if (gui == null || gui instanceof GuiChat) {
            return true;
        }
        if (gui instanceof GuideScreen) {
            return ((GuideScreen) gui).isSearchFocused();
        }
        try {
            Field field = findField(gui.getClass(), "searchField");
            if (field != null) {
                Object value = field.get(gui);
                if (value != null) {
                    Method focused = value.getClass()
                        .getMethod("isFocused");
                    return Boolean.TRUE.equals(focused.invoke(value));
                }
            }
        } catch (Throwable ignored) {
            // Another screen has no search field.
        }
        return false;
    }

    private static Field findField(Class<?> type, String name) {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                Field field = current.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                // try superclass
            }
        }
        return null;
    }
}
