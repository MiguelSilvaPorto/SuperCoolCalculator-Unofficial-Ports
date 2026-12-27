/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Shared monitor drawing helpers adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/MonitorScreen.java, client/StorageMonitorRenderer.java and
 * client/CalculatorMonitorRenderer.java. Crafting Monitor renderers can reuse this class.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.nio.FloatBuffer;
import java.util.ArrayDeque;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraftforge.fluids.Fluid;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.terminal.fluid.client.TerminalFluidIcons;

/**
 * Draws a monitor screen in the world in the original 64-logical-pixel-per-block coordinate
 * system. Call {@link #beginFace(int, float, float)} after translating the modelview to the
 * master block origin, then use the drawing methods, then {@link #endFace()}. Matrix, lighting,
 * depth, blend, alpha and texture binding are restored on {@code endFace}.
 */
@SideOnly(Side.CLIENT)
public final class MonitorDraw {

    public static final float FACE = 0.503F;
    public static final float UNIT = 0.015625F;
    public static final float FLAT_Z = 0.001F;
    public static final float ITEM_LIFT = 0.002F;
    public static final float EASE = 2.5F;
    public static final long COUNT_FLASH = 700L;
    public static final long SHEEN = 2300L;
    public static final float FLASH_STRENGTH = 0.85F;
    public static final int IDLE_STORAGE = 0;
    public static final int IDLE_CALC = 1;
    public static final int IDLE_CRAFT = 2;
    public static final int SCREEN_BG = 0xFF080B10;
    public static final int TEXT = 0xFFE8EDF5;
    public static final int MUTED = 0xFF8D97AB;
    public static final int ACCENT_RGB = 0x5FC9F8;
    public static final int GOOD = 0xFF7BD88F;
    public static final int WARN = 0xFFF2C14E;
    public static final int BAD = 0xFFF07178;
    public static final int BAR_BG = 0xFF11161F;
    public static final int BAR_FILL = 0xFF4A9CC4;
    public static final int FLASH_TO = 0xFFFFFFFF;

    private static final String[][] IDLE_ART = new String[][] {
        { "XXXXXXXX", "X......X", "X......X", "XXXXXXXX", "X..HH..X", "X......X", "X......X", "XXXXXXXX" },
        { "XXXXXXXX", ".X....X.", "..XHHX..", "...HH...", "...HH...", "..X..X..", ".X.HH.X.", "XXXXXXXX" },
        { "XX.XX.XX", "XX.XX.XX", "........", "XX.XX.XX", "XX.XX.XX", "........", "XX.XX.XX", "XX.XX.XX" } };

    private static final float[][] NORMAL = { { 0, -1, 0 }, { 0, 1, 0 }, { 0, 0, -1 }, { 0, 0, 1 }, { -1, 0, 0 },
        { 1, 0, 0 } };
    private static final float[][] RIGHT = { { -1, 0, 0 }, { -1, 0, 0 }, { -1, 0, 0 }, { 1, 0, 0 }, { 0, 0, 1 },
        { 0, 0, -1 } };
    private static final float[][] UP = { { 0, 0, -1 }, { 0, 0, 1 }, { 0, 1, 0 }, { 0, 1, 0 }, { 0, 1, 0 },
        { 0, 1, 0 } };

    private static final ArrayDeque<Integer> PREVIOUS_TEXTURE = new ArrayDeque<Integer>();

    private MonitorDraw() {}

    private static int boundTexture() {
        try {
            java.nio.IntBuffer buffer = BufferUtils.createIntBuffer(16);
            GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D, buffer);
            return buffer.get(0);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static void restoreTexture(int id) {
        try {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);
        } catch (Throwable ignored) {}
    }

    /** Sets up the wall logical coordinate system: x right, y down, 64 logical pixels per block. */
    public static void beginFace(int facing, float width, float height) {
        int safe = facing >= 0 && facing < 6 ? facing : 2;
        PREVIOUS_TEXTURE.addLast(Integer.valueOf(boundTexture()));
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_CURRENT_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_TEXTURE_BIT
                | GL11.GL_LIGHTING_BIT
                | GL11.GL_POLYGON_BIT);
        GL11.glPushMatrix();
        float[] n = NORMAL[safe];
        float[] r = RIGHT[safe];
        float[] u = UP[safe];
        GL11.glTranslatef(0.5F + n[0] * FACE, 0.5F + n[1] * FACE, 0.5F + n[2] * FACE);
        FloatBuffer matrix = BufferUtils.createFloatBuffer(16);
        matrix.put(r[0])
            .put(r[1])
            .put(r[2])
            .put(0.0F)
            .put(u[0])
            .put(u[1])
            .put(u[2])
            .put(0.0F)
            .put(n[0])
            .put(n[1])
            .put(n[2])
            .put(0.0F)
            .put(0.0F)
            .put(0.0F)
            .put(0.0F)
            .put(1.0F);
        matrix.flip();
        GL11.glMultMatrix(matrix);
        GL11.glTranslatef(-0.5F, 0.5F, 0.0F);
        GL11.glScalef(UNIT, -UNIT, UNIT);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.05F);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(true);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Restores the GL state saved by {@link #beginFace(int, float, float)}. */
    public static void endFace() {
        GL11.glPopMatrix();
        GL11.glPopAttrib();
        Integer previous = PREVIOUS_TEXTURE.pollLast();
        restoreTexture(previous == null ? 0 : previous.intValue());
    }

    /** Restricts drawing to the centered square of min(width,height) blocks in 0..64 virtual pixels. */
    public static void pushContent(float width, float height) {
        GL11.glPushMatrix();
        GL11.glTranslatef(32.0F * width, 32.0F * height, 0.0F);
        float scale = Math.min(width, height);
        GL11.glScalef(scale, scale, scale);
        GL11.glTranslatef(-32.0F, -32.0F, 0.0F);
    }

    public static void popContent() {
        GL11.glPopMatrix();
    }

    /** Full-wall dark screen rectangle, inset 7 logical pixels as in the original. */
    public static void background(float width, float height) {
        GL11.glPushMatrix();
        GL11.glTranslatef(0.0F, 0.0F, -0.064F);
        rect(7.0F, 7.0F, 64.0F * width - 7.0F, 64.0F * height - 7.0F, SCREEN_BG);
        GL11.glPopMatrix();
    }

    /** Draws a solid rectangle in the current coordinate system (virtual pixels by default). */
    public static void rect(float left, float top, float right, float bottom, int color) {
        if (right <= left || bottom <= top) {
            return;
        }
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        float a = (color >>> 24 & 255) / 255.0F;
        float r = (color >> 16 & 255) / 255.0F;
        float g = (color >> 8 & 255) / 255.0F;
        float b = (color & 255) / 255.0F;
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.setColorRGBA_F(r, g, b, a);
        tessellator.addVertex(right, bottom, 0.0D);
        tessellator.addVertex(left, bottom, 0.0D);
        tessellator.addVertex(left, top, 0.0D);
        tessellator.addVertex(right, top, 0.0D);
        tessellator.draw();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    public static int alpha(int rgb, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(Math.max(0.0F, Math.min(1.0F, alpha)) * 255.0F)));
        return a << 24 | rgb & 0xFFFFFF;
    }

    public static int mix(int from, int to, float amount) {
        if (amount <= 0.0F) {
            return from;
        }
        if (amount >= 1.0F) {
            return to;
        }
        int result = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int a = from >> shift & 255;
            int b = to >> shift & 255;
            int value = Math.max(0, Math.min(255, Math.round(a + (b - a) * amount)));
            result |= value << shift;
        }
        return result;
    }

    public static float fitScale(FontRenderer font, String text, float scale, float maxWidth) {
        if (font == null || text == null) {
            return scale;
        }
        int width = font.getStringWidth(text);
        if (width <= 0 || width * scale <= maxWidth) {
            return scale;
        }
        return Math.max(scale * 0.7F, maxWidth / width);
    }

    /** Centered text at virtual x=centerX, maxWidth=48 and the original fit-shrink rule. */
    public static void small(FontRenderer font, String text, float centerX, float top, int color, float scale) {
        if (font == null || text == null || text.isEmpty()) {
            return;
        }
        float actual = fitScale(font, text, scale, 48.0F);
        String shown = text;
        int width = font.getStringWidth(shown);
        if (width * actual > 48.0F) {
            shown = font.trimStringToWidth(shown, (int) (48.0F / actual));
            width = font.getStringWidth(shown);
        }
        float drawnWidth = width * actual;
        text(font, shown, centerX - drawnWidth / 2.0F, top, color, actual, 0.2F, false, 48.0F);
    }

    /** Left or centered text with an optional width clip; z is in logical pixels. */
    public static void text(FontRenderer font, String text, float x, float y, int color, float scale, float z,
        boolean centered, float maxWidth) {
        if (font == null || text == null || text.isEmpty()) {
            return;
        }
        float actual = scale;
        String shown = text;
        if (maxWidth > 0.0F) {
            actual = fitScale(font, shown, scale, maxWidth);
            if (font.getStringWidth(shown) * actual > maxWidth) {
                shown = font.trimStringToWidth(shown, (int) (maxWidth / actual));
            }
        }
        float width = font.getStringWidth(shown) * actual;
        float drawX = centered ? x - width / 2.0F : x;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT | GL11.GL_TEXTURE_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(drawX, y, z);
            GL11.glScalef(actual, actual, 1.0F);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            font.drawString(shown, 0, 0, color, false);
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    /** Draws a GUI-style item icon in the center of a virtual pixel box. */
    public static void item(FontRenderer font, ItemStack stack, float centerX, float centerY, float sizePx,
        boolean display3d) {
        if (stack == null || stack.getItem() == null || font == null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.getTextureManager() == null) {
            return;
        }
        float lift = display3d ? 0.0F : ITEM_LIFT / UNIT;
        float depth = display3d ? 1.0F : FLAT_Z / UNIT;
        float scale = sizePx / 16.0F;
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_CURRENT_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_LIGHTING_BIT
                | GL11.GL_TEXTURE_BIT
                | GL11.GL_POLYGON_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(centerX - 8.0F * scale, centerY - 8.0F * scale, lift);
            GL11.glScalef(scale, scale, scale * depth);
            // The face is painted without textures; the item needs them again.
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            RenderItem.getInstance()
                .renderItemAndEffectIntoGUI(font, mc.getTextureManager(), stack, 0, 0);
        } catch (RuntimeException ignored) {
            // A broken item renderer must not crash the world renderer.
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    /** Draws the still fluid icon with its tint in the center of a virtual pixel box. */
    public static void fluid(Fluid fluid, float centerX, float centerY, float sizePx) {
        if (fluid == null) {
            return;
        }
        IIcon icon = TerminalFluidIcons.iconFor(fluid);
        if (icon == null) {
            return;
        }
        int color = 0xFFFFFFFF;
        try {
            int raw = fluid.getColor();
            int alpha = raw >>> 24 & 255;
            color = (alpha == 0 ? 0xFF000000 : raw & 0xFF000000) | raw & 0xFFFFFF;
        } catch (RuntimeException ignored) {
            color = 0xFFFFFFFF;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.getTextureManager() == null) {
            return;
        }
        float x = centerX - sizePx / 2.0F;
        float y = centerY - sizePx / 2.0F;
        float z = ITEM_LIFT / UNIT;
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_CURRENT_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_TEXTURE_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(x, y, z);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glColor4f(
                (color >> 16 & 255) / 255.0F,
                (color >> 8 & 255) / 255.0F,
                (color & 255) / 255.0F,
                (color >>> 24 & 255) / 255.0F);
            mc.getTextureManager()
                .bindTexture(TextureMap.locationBlocksTexture);
            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawingQuads();
            tessellator.addVertexWithUV(0.0D, sizePx, 0.0D, icon.getMinU(), icon.getMaxV());
            tessellator.addVertexWithUV(sizePx, sizePx, 0.0D, icon.getMaxU(), icon.getMaxV());
            tessellator.addVertexWithUV(sizePx, 0.0D, 0.0D, icon.getMaxU(), icon.getMinV());
            tessellator.addVertexWithUV(0.0D, 0.0D, 0.0D, icon.getMinU(), icon.getMinV());
            tessellator.draw();
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    /** Idle animation and caption in virtual 64x64 coordinates. */
    public static void idle(FontRenderer font, int kind, String caption, double timeTicks) {
        int safeKind = kind < 0 || kind >= IDLE_ART.length ? 0 : kind;
        int base = safeKind == IDLE_STORAGE ? ACCENT_RGB : 0xE0C25A;
        float wave = 0.5F + 0.5F * (float) Math.sin(timeTicks * 0.07D);
        int low = alpha(base, 0.4F + 0.25F * wave);
        int high = alpha(mix(base, 0xFFFFFF, 0.35F), 0.75F + 0.25F * wave);
        String[] art = IDLE_ART[safeKind];
        float size = 3.0F;
        float startX = 32.0F - 4.0F * size;
        float startY = 13.0F;
        int beat = (int) (timeTicks / 10.0D) % 9;
        for (int row = 0; row < 8; row++) {
            for (int col = 0; col < 8; col++) {
                char mark = art[row].charAt(col);
                if (mark == '.') {
                    continue;
                }
                int color = mark == 'H' ? high : low;
                if (safeKind == IDLE_CRAFT && col / 3 + 3 * (row / 3) == beat) {
                    color = high;
                }
                rect(
                    startX + col * size,
                    startY + row * size,
                    startX + (col + 1) * size,
                    startY + (row + 1) * size,
                    color);
            }
        }
        float sweepY = 9.0F + (float) (timeTicks * 0.25D % 46.0D);
        rect(9.0F, sweepY, 55.0F, sweepY + 0.8F, alpha(base, 0.1F));
        if (font != null && caption != null && !caption.isEmpty()) {
            float scale = 0.42F;
            float maxWidth = 46.0F;
            while (scale > 0.25F && font.getStringWidth(caption) * scale > maxWidth) {
                scale -= 0.02F;
            }
            String shown = caption;
            if (font.getStringWidth(shown) * scale > maxWidth) {
                shown = font.trimStringToWidth(shown, (int) (maxWidth / scale));
            }
            float width = font.getStringWidth(shown) * scale;
            text(font, shown, 32.0F - width / 2.0F, 43.0F, MUTED, scale, 0.2F, false, 0.0F);
        }
    }

    /** Draws a horizontal bar in virtual pixels at the given depth. */
    public static void bar(float left, float top, float width, float height, float fill, int backgroundColor,
        int fillColor) {
        if (width <= 0.0F || height <= 0.0F) {
            return;
        }
        rect(left, top, left + width, top + height, backgroundColor);
        float filled = Math.max(0.0F, Math.min(1.0F, fill)) * width;
        if (filled > 0.05F) {
            GL11.glPushMatrix();
            GL11.glTranslatef(0.0F, 0.0F, 0.3F);
            rect(left, top, left + filled, top + height, fillColor);
            GL11.glPopMatrix();
        }
    }

    /** Repeats the original fluid amount formatting for screen text. */
    public static String fluidAmount(long amount) {
        if (amount < 1000L) {
            return amount + " mB";
        }
        double buckets = amount / 1000.0D;
        if (buckets < 100.0D) {
            return String.format(java.util.Locale.ROOT, buckets < 10.0D ? "%.2f B" : "%.1f B", buckets)
                .replace(".00 B", " B");
        }
        long whole = (long) buckets;
        if (whole < 100000L) {
            return whole + " B";
        }
        return whole < 100000000L ? whole / 1000L + "K B" : whole / 1000000L + "M B";
    }

}
