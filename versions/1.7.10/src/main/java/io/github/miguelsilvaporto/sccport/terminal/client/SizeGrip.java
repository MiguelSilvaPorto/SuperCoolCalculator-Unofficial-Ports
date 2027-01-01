/*
 * Part of Super Cool Calculator (Unofficial Port).
 * The corner grip is adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file client/screen/SccPanelScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.Collections;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.terminal.TerminalLayout;

/** The three dots in the lower right corner of a window: dragging them changes its size. */
@SideOnly(Side.CLIENT)
public final class SizeGrip {

    private static final int GRIP = 6;
    /** So many pixels of dragging are one step of the size. */
    private static final double STEP = 50.0D;

    private boolean sizing;
    private double fromX;
    private double fromY;
    private int from;
    private int want;

    static boolean over(int[] window, double x, double y) {
        double right = window[0] + window[2];
        double bottom = window[1] + window[3];
        return x >= right - GRIP && x < right && y >= bottom - GRIP && y < bottom;
    }

    /** @return true when this mouse event belongs to the grip and the window must not see it */
    public boolean takesInput(GuiScreen screen, SizedWindow window) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.displayWidth <= 0 || mc.displayHeight <= 0) {
            return false;
        }
        int x = Mouse.getEventX() * screen.width / mc.displayWidth;
        int y = screen.height - Mouse.getEventY() * screen.height / mc.displayHeight - 1;
        int button = Mouse.getEventButton();
        if (!sizing) {
            if (button != 0 || !Mouse.getEventButtonState() || !over(window.windowBounds(), x, y)) {
                return false;
            }
            sizing = true;
            fromX = x;
            fromY = y;
            from = SccGuiScale.current();
            want = from;
            return true;
        }
        want = SccGuiScale.clamp(from + (int) Math.round((x - fromX + (y - fromY)) / 2.0D / STEP));
        if (button == 0 && !Mouse.getEventButtonState()) {
            sizing = false;
            if (want != SccGuiScale.current()) {
                SccButton.clickSound();
                TerminalClientConfig.get()
                    .setWindowGuiScale(window.windowKey(), want);
                TerminalClientConfig.save();
            }
        }
        return true;
    }

    void draw(GuiScreen screen, SizedWindow window, int mouseX, int mouseY) {
        int[] at = window.windowBounds();
        if (at == null || at[2] <= 0 || at[3] <= 0) {
            return;
        }
        boolean active = sizing || over(at, mouseX, mouseY);
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glTranslatef(0.0F, 0.0F, 300.0F);
            int color = active ? SccGui.ACCENT : SccGui.BORDER;
            for (int[] dot : TerminalLayout.gripDots(at[0] + at[2] - GRIP, at[1] + at[3] - GRIP)) {
                SccGui.rect(dot[0], dot[1], dot[0] + 2, dot[1] + 2, color);
            }
            if (sizing) {
                float factor = (float) want / Math.max(1, SccGuiScale.current());
                preview(font, at[0], at[1], Math.round(at[2] * factor), Math.round(at[3] * factor), "x" + want);
            } else if (active) {
                SccGui.tooltip(
                    font,
                    Collections.singletonList(
                        I18n.format(
                            "scc.gui.window.size",
                            Integer.valueOf(SccGuiScale.current()),
                            Integer.valueOf(SccGuiScale.max()))),
                    mouseX,
                    mouseY,
                    screen.width,
                    screen.height);
            }
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private static void preview(FontRenderer font, int left, int top, int width, int height, String label) {
        int color = SccGui.ACCENT;
        SccGui.rect(left, top, left + width, top + 1, color);
        SccGui.rect(left, top + height - 1, left + width, top + height, color);
        SccGui.rect(left, top, left + 1, top + height, color);
        SccGui.rect(left + width - 1, top, left + width, top + height, color);
        int wide = font.getStringWidth(label);
        SccGui.rect(left + width - wide - 7, top + height - 13, left + width - 2, top + height - 2, SccGui.PLATE_BG);
        font.drawString(label, left + width - wide - 4, top + height - 11, color);
    }
}
