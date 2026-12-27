/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Fluid slot drawing adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file client/screen/SccGui.java (fluidIcon).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.fluid.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.util.IIcon;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;

/** Draws a fluid slot (tinted still icon or fallback, amount) and the empty fluid state. */
@SideOnly(Side.CLIENT)
public final class TerminalFluidDrawer extends Gui {

    public static final int FLUID_FALLBACK = -12882016;
    public static final int BORDER_COLOR = 0x40000000;
    public static final TerminalFluidDrawer INSTANCE = new TerminalFluidDrawer();

    private TerminalFluidDrawer() {}

    public void drawSlot(FontRenderer font, TerminalFluidKey key, long amount, int x, int y) {
        int color = colorOf(key);
        IIcon icon = key == null ? null : TerminalFluidIcons.iconFor(key.getFluid());
        boolean drawn = false;
        if (icon != null) {
            try {
                int alpha = (color >>> 24) & 0xFF;
                float a = alpha == 0 ? 1.0F : alpha / 255.0F;
                float r = ((color >> 16) & 0xFF) / 255.0F;
                float g = ((color >> 8) & 0xFF) / 255.0F;
                float b = (color & 0xFF) / 255.0F;
                // whatever was drawn before left its own texture behind
                Minecraft.getMinecraft()
                    .getTextureManager()
                    .bindTexture(TextureMap.locationBlocksTexture);
                GL11.glEnable(GL11.GL_TEXTURE_2D);
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                GL11.glColor4f(r, g, b, a);
                drawTexturedModelRectFromIcon(x, y, icon, 16, 16);
                drawn = true;
            } catch (RuntimeException e) {
                drawn = false;
            } catch (LinkageError e) {
                drawn = false;
            } catch (Throwable e) {
                drawn = false;
            } finally {
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            }
        }
        if (!drawn) {
            drawRect(x, y, x + 16, y + 16, FLUID_FALLBACK);
        }
        drawRect(x, y, x + 16, y + 1, BORDER_COLOR);
        drawRect(x, y + 15, x + 16, y + 16, BORDER_COLOR);
        if (amount > 0L && font != null) {
            SccGui.count(font, x - 1, y - 1, TerminalFluidFormat.shortAmount(amount), true);
        }
    }

    public void drawEmpty(FontRenderer font, String text, int centerX, int y, int color) {
        if (font == null || text == null || text.isEmpty()) {
            return;
        }
        drawCenteredString(font, text, centerX, y, color);
    }

    public static int colorOf(TerminalFluidKey key) {
        if (key != null && key.getFluid() != null) {
            try {
                return key.getFluid()
                    .getColor();
            } catch (RuntimeException e) {
                return FLUID_FALLBACK;
            } catch (LinkageError e) {
                return FLUID_FALLBACK;
            } catch (Throwable e) {
                return FLUID_FALLBACK;
            }
        }
        return FLUID_FALLBACK;
    }
}
