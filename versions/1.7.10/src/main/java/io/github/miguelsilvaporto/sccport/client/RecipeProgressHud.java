/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Place, sizes, colours and texts of the bar follow client/AnalysisHud.java of Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX). See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.util.StatCollector;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.craft.RecipeProgress;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;

/** The bar in the upper left corner while the server reads the recipes, and the notice when it is done. */
@SideOnly(Side.CLIENT)
public final class RecipeProgressHud {

    public static final RecipeProgressState STATE = new RecipeProgressState();

    private static final int X = 6;
    private static final int Y = 6;
    private static final int WIDTH = 150;
    private static final int LEFT = X + 7;
    private static final int RIGHT = X + WIDTH - 6;
    private static final String OWN_SCREENS = "io.github.miguelsilvaporto.sccport.";

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Post event) {
        if (event.type == RenderGameOverlayEvent.ElementType.ALL && Minecraft.getMinecraft().currentScreen == null) {
            draw();
        }
    }

    @SubscribeEvent
    public void onScreen(GuiScreenEvent.DrawScreenEvent.Post event) {
        if (event.gui != null && Minecraft.getMinecraft().theWorld != null
            && !event.gui.getClass()
                .getName()
                .startsWith(OWN_SCREENS)) {
            draw();
        }
    }

    private static void draw() {
        RecipeProgress progress = STATE.visible(Minecraft.getSystemTime());
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        if (progress == null || font == null) {
            return;
        }
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glTranslatef(0.0F, 0.0F, 400.0F);
            boolean running = progress.state == RecipeProgress.RUNNING;
            boolean failed = progress.state == RecipeProgress.FAILED;
            int height = running ? 34 : 20;
            String notice = running ? null : tr(failed ? "scc.hud.analysis.failed" : "scc.hud.analysis.done");
            int width = running ? WIDTH : Math.max(WIDTH, font.getStringWidth(notice) + 13);
            int accent = running ? SccGui.ACCENT : failed ? SccGui.BAD : SccGui.GOOD;
            Gui.drawRect(X, Y, X + width, Y + height, SccGui.BORDER);
            Gui.drawRect(X + 1, Y + 1, X + width - 1, Y + height - 1, 0xFF000000 | SccGui.PANEL & 0xFFFFFF);
            Gui.drawRect(X, Y, X + 2, Y + height, accent);
            if (!running) {
                font.drawString(notice, LEFT, Y + 6, accent);
                return;
            }
            String percent = progress.permille / 10 + "%";
            int percentLeft = RIGHT - font.getStringWidth(percent);
            text(font, tr("scc.hud.analysis.running"), LEFT, Y + 5, SccGui.TEXT, percentLeft - LEFT - 3);
            font.drawString(percent, percentLeft, Y + 5, SccGui.ACCENT);
            Gui.drawRect(LEFT, Y + 16, RIGHT, Y + 19, SccGui.BAR_BG);
            Gui.drawRect(LEFT, Y + 16, LEFT + (RIGHT - LEFT) * progress.permille / 1000, Y + 19, SccGui.ACCENT);
            if (progress.total > 0) {
                text(
                    font,
                    tr("scc.hud.analysis.count", progress.done, progress.total),
                    LEFT,
                    Y + 23,
                    SccGui.MUTED,
                    RIGHT - LEFT);
            }
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private static void text(FontRenderer font, String text, int x, int y, int color, int room) {
        SccGui.fittedText(font, text, x, y, room, color);
    }

    private static String tr(String key, Object... arguments) {
        return StatCollector.translateToLocalFormatted(key, arguments);
    }
}
