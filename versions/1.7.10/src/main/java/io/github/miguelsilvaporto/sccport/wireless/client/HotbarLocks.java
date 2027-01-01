/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), client/HotbarLocks.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wireless.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.ReflectionHelper;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.calculator.client.CalculatorHover;
import io.github.miguelsilvaporto.sccport.client.SccIcons;
import io.github.miguelsilvaporto.sccport.notice.SccNotices;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPreferences;
import io.github.miguelsilvaporto.sccport.terminal.client.TerminalClientConfig;

/** Hotbar slots that picking from the network leaves alone. */
@SideOnly(Side.CLIENT)
public final class HotbarLocks {

    private static final int SIZE = 9;

    private boolean keyDown;

    static void toggle(int slot) {
        if (slot < 0 || slot >= 9) {
            return;
        }
        TerminalPreferences preferences = TerminalClientConfig.get();
        preferences.setPickLockedSlots(preferences.getPickLockedSlots() ^ 1 << slot);
        TerminalClientConfig.save();
        boolean locked = (preferences.getPickLockedSlots() & 1 << slot) != 0;
        SccNotices.actionBar(
            Minecraft.getMinecraft().thePlayer,
            new ChatComponentTranslation(locked ? "scc.msg.hotbar.locked" : "scc.msg.hotbar.unlocked", slot + 1));
    }

    static void tick(Minecraft mc) {
        while (WirelessKeys.LOCK_SLOT.isPressed()) {
            if (mc.currentScreen == null) {
                toggle(mc.thePlayer.inventory.currentItem);
            }
        }
    }

    @SubscribeEvent
    public void hotbar(RenderGameOverlayEvent.Post event) {
        int locked = TerminalClientConfig.get()
            .getPickLockedSlots();
        if (event.type != RenderGameOverlayEvent.ElementType.HOTBAR || locked == 0) {
            return;
        }
        int left = event.resolution.getScaledWidth() / 2 - 91;
        int top = event.resolution.getScaledHeight() - 22;
        for (int slot = 0; slot < 9; slot++) {
            if ((locked & 1 << slot) != 0) {
                mark(left + 11 + slot * 20, top + 2);
            }
        }
    }

    /** Marks the locked slots of every window; there the key works on the slot under the mouse. */
    @SubscribeEvent
    public void window(GuiScreenEvent.DrawScreenEvent.Post event) {
        int code = WirelessKeys.LOCK_SLOT.getKeyCode();
        boolean down = code > 0 && Keyboard.isKeyDown(code);
        boolean pressed = down && !keyDown;
        keyDown = down;
        int locked = TerminalClientConfig.get()
            .getPickLockedSlots();
        if (!pressed && locked == 0 || !(event.gui instanceof GuiContainer)) {
            return;
        }
        GuiContainer screen = (GuiContainer) event.gui;
        int left = ReflectionHelper.<Integer, GuiContainer>getPrivateValue(
            GuiContainer.class,
            screen,
            "guiLeft",
            "field_147003_i");
        int top = ReflectionHelper
            .<Integer, GuiContainer>getPrivateValue(GuiContainer.class, screen, "guiTop", "field_147009_r");
        for (Object each : screen.inventorySlots.inventorySlots) {
            Slot slot = (Slot) each;
            int index = slot.getSlotIndex();
            if (!(slot.inventory instanceof InventoryPlayer) || index < 0 || index >= 9) {
                continue;
            }
            int x = left + slot.xDisplayPosition;
            int y = top + slot.yDisplayPosition;
            if (pressed && event.mouseX >= x
                && event.mouseX < x + 16
                && event.mouseY >= y
                && event.mouseY < y + 16
                && !CalculatorHover.typing(screen)) {
                toggle(index);
            }
            if ((locked & 1 << index) != 0) {
                mark(x + 8, y - 1);
            }
        }
    }

    private static void mark(int x, int y) {
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        GL11.glPushMatrix();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        SccIcons.draw("lock", x, y, SIZE, SIZE);
        GL11.glPopMatrix();
        GL11.glPopAttrib();
    }
}
