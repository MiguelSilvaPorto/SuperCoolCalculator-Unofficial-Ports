/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client side key handling of the cost calculator: the open key on the item under the cursor in
 * any inventory window or NEI, and the item search key. Input is ignored while a text field is
 * focused or inside the calculator's own windows.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.calculator.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.GuiScreenEvent;

import org.lwjgl.input.Keyboard;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Opens the calculator and item picker from any screen and from NEI. */
@SideOnly(Side.CLIENT)
public final class CalculatorClientEvents {

    private boolean openDown;
    private boolean searchDown;
    private boolean worldSearchDown;

    @SubscribeEvent
    public void onScreenDraw(GuiScreenEvent.DrawScreenEvent.Post event) {
        if (event == null || event.gui == null) {
            return;
        }
        GuiScreen gui = event.gui;
        boolean open = down(CalculatorKeys.openKeyCode());
        boolean search = down(CalculatorKeys.searchKeyCode());
        boolean openPressed = open && !openDown;
        boolean searchPressed = search && !searchDown;
        openDown = open;
        searchDown = search;
        if (ownScreen(gui)) {
            return;
        }
        if (!openPressed && !searchPressed) {
            return;
        }
        if (CalculatorHover.typing(gui)) {
            return;
        }
        if (searchPressed) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc != null) {
                mc.displayGuiScreen(new ItemPickerScreen(gui));
            }
            return;
        }
        if (openPressed) {
            ItemStack stack = CalculatorHover.hovered(gui, event.mouseX, event.mouseY);
            if (stack != null && stack.getItem() != null) {
                CalculatorClient.openCalculator(stack, gui);
            }
        }
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event == null || event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.currentScreen != null || mc.thePlayer == null || mc.theWorld == null) {
            worldSearchDown = false;
            return;
        }
        int code = CalculatorKeys.searchKeyCode();
        boolean down = code > 0 && Keyboard.isKeyDown(code);
        if (down && !worldSearchDown) {
            mc.displayGuiScreen(new ItemPickerScreen(null));
        }
        worldSearchDown = down;
    }

    private static boolean ownScreen(GuiScreen gui) {
        return gui instanceof CalculatorScreen || gui instanceof ItemPickerScreen || gui instanceof AnalysisScreen;
    }

    private static boolean down(int keyCode) {
        try {
            return keyCode > 0 && Keyboard.isKeyDown(keyCode);
        } catch (Throwable ignored) {
            return false;
        }
    }
}
