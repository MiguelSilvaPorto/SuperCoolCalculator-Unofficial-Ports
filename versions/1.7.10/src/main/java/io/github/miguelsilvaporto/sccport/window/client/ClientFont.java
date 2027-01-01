/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Adapter from Minecraft's FontRenderer to the pure text fitting helper.
 */
package io.github.miguelsilvaporto.sccport.window.client;

import net.minecraft.client.gui.FontRenderer;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.window.TextFit;

/** Binds {@link TextFit} to the game font and draws the fitted text. */
@SideOnly(Side.CLIENT)
public final class ClientFont {

    private ClientFont() {}

    public static TextFit.Width width(final FontRenderer font) {
        return new TextFit.Width() {

            @Override
            public int of(String text) {
                return font == null ? 0 : font.getStringWidth(text);
            }
        };
    }

    /** Draws already fitted text; scaled text stays vertically centred on its line. */
    public static void draw(FontRenderer font, TextFit.Fit fit, int x, int y, int color, boolean shadow) {
        if (font == null || fit == null || fit.shown.isEmpty()) {
            return;
        }
        if (fit.scale >= 0.999F) {
            if (shadow) {
                font.drawStringWithShadow(fit.shown, x, y, color);
            } else {
                font.drawString(fit.shown, x, y, color, false);
            }
            return;
        }
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(x, y + (1.0F - fit.scale) * 4.0F, 0.0F);
            GL11.glScalef(fit.scale, fit.scale, 1.0F);
            if (shadow) {
                font.drawStringWithShadow(fit.shown, 0, 0, color);
            } else {
                font.drawString(fit.shown, 0, 0, color, false);
            }
        } finally {
            GL11.glPopMatrix();
        }
    }

    /** A name in a row of 18 pixels: one line in the middle, two lines when it is too long for one. */
    public static void drawInRow(FontRenderer font, String text, int x, int rowY, int maxWidth, int color) {
        if (font == null || text == null) {
            return;
        }
        if (width(font).of(text) <= maxWidth) {
            font.drawString(text, x, rowY + 5, color, false);
        } else {
            drawWrapped(font, TextFit.wrap(text, maxWidth, 2, width(font)), x, rowY + 1, 8, color);
        }
    }

    public static void drawWrapped(FontRenderer font, TextFit.Wrapped wrapped, int x, int y, int lineHeight,
        int color) {
        if (font == null || wrapped == null) {
            return;
        }
        int lineY = y;
        for (String line : wrapped.lines) {
            font.drawString(line, x, lineY, color, false);
            lineY += lineHeight;
        }
    }
}
