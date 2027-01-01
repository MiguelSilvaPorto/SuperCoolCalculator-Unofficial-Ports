/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Contains code adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * files client/screen/SccGui.java, StarFx.java, SccButton.java, SccTooltipColors.java
 * and SearchBox.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.item.ItemStack;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.ItemLight;
import io.github.miguelsilvaporto.sccport.window.TextFit;
import io.github.miguelsilvaporto.sccport.window.client.ClientFont;
import io.github.miguelsilvaporto.sccport.window.client.ClientLanguage;

/** Drawing primitives and palette of the original 1.7.3 interface, adapted to 1.7.10. */
@SideOnly(Side.CLIENT)
public final class SccGui {

    public static final int BG = 0xFF0E1219;
    public static final int PANEL = 0xFF161C27;
    public static final int HEADER = 0xFF1E2634;
    public static final int BORDER = 0xFF33405A;
    public static final int ROW_ALT = 0x14FFFFFF;
    public static final int ROW_HOVER = 0x30FFFFFF;
    public static final int TEXT = 0xFFE8EDF5;
    public static final int MUTED = 0xFF8D97AB;
    public static final int ACCENT = 0xFF5FC9F8;
    public static final int GOOD = 0xFF7BD88F;
    public static final int WARN = 0xFFF2C14E;
    public static final int BAD = 0xFFF07178;
    public static final int BASE_COLOR = 0xFFFFD479;
    public static final int MODAL_VEIL = 0xE6000000;
    public static final int FLASH_TO = 0xFFFFFFFF;
    public static final int CHASSIS_TOP = 0xFF2C3441;
    public static final int CHASSIS_BOT = 0xFF1C222B;
    public static final int CHASSIS_HI = 0xFF3E495B;
    public static final int CHASSIS_LO = 0xFF13181F;
    public static final int CHASSIS_EDGE = 0xFF0D1117;
    public static final int CHASSIS_PANEL = 0xFF0F141B;
    public static final int CHASSIS_PANEL_SHADE = 0xFF080B10;
    public static final int GLYPH = 0xFF63C8F0;
    public static final int GLYPH_ON = 0xFFA9E7FF;
    public static final int GLYPH_OFF = 0xFF4A5364;
    public static final int PANEL_SHADOW = 0xFF090C11;
    public static final int PANEL_INNER_HI = 0xFF232B3B;
    public static final int PANEL_INNER_LO = 0xFF0C0F15;
    public static final int WELL_LO = 0xFF0C1017;
    public static final int WELL_HI = 0xFF2A3346;
    public static final int TAB_SEL_FLAT = 0xFF255068;
    public static final int TAB_SEL_EDGE = 0xFF2E7EA3;
    public static final int TAB_SEL_HI = 0xFF4EA6CE;
    public static final int TAB_SEL_WASH = 0x2663C8F0;
    public static final int RAISED_SHADOW = 0xFF10141C;
    public static final int INSET_BG = 0xFF0D1218;
    public static final int HEADER_TOP = 0xFF242E3E;
    public static final int HEADER_BOT = 0xFF1A2230;
    public static final int HEADER_EDGE = 0xFF283246;
    public static final int HEADER_LINE = 0xFF2A3346;
    public static final int GRID_HOVER = 0x33FFFFFF;
    public static final int FLUID_FALLBACK = 0xFF3B6FA0;
    public static final int SCROLL_TRACK = 0xFF171D26;
    public static final int SCROLL_THUMB = 0xFF4A5568;
    public static final int COUNT_BG = 0xC00E1219;
    public static final int COUNT_TEXT = 0xFFF2F6FF;
    public static final int RESERVED = 0xFFFFB347;
    public static final int RESERVED_DIM = 0xFFA87A45;
    public static final int BADGE_BG = 0xD00E1219;
    public static final int BADGE_FLUID = 0xFF6FD4FF;
    public static final int BADGE_CHEM = 0xFF7CE38B;
    public static final int BADGE_CHEM_HI = 0xFFE6FFEA;
    public static final int BADGE_SOURCE = 0xFFD64DFF;
    public static final int BADGE_EXACT = 0xFFFFC24A;
    public static final int BTN_TOP = 0xFF2A3345;
    public static final int BTN_BOT = 0xFF1B2130;
    public static final int BTN_HOVER_TOP = 0xFF35405A;
    public static final int BTN_HOVER_BOT = 0xFF232A3A;
    public static final int BTN_SEL_TOP = 0xFF3A7CA5;
    public static final int BTN_SEL_BOT = 0xFF23516B;
    public static final int BTN_SEL_HOVER_TOP = 0xFF4791BE;
    public static final int BTN_SEL_HOVER_BOT = 0xFF2C6187;
    public static final int BTN_OFF_TOP = 0xFF1E2432;
    public static final int BTN_OFF_BOT = 0xFF171C27;
    public static final int BTN_SEL_TEXT = 0xFFFFFFFF;
    public static final int BTN_ALERT_BASE = 0x00161C27;
    public static final int SEARCH_SEL = 0xFF3C6BD0;
    public static final int SEARCH_SEL_TEXT = 0xFFFFFFFF;
    public static final int ROW_SELECTED = 0x2A5FC9F8;
    public static final int ROW_BTN = 0xFF232B3B;
    public static final int ROW_BTN_HOVER = 0xFF2E3849;
    public static final int BAD_HOVER = 0xFFFF9AA2;
    public static final int TREE_LINE = 0xFF2A3345;
    public static final int TREE_CRAFT = 0xFF4A7FB5;
    public static final int BAR_BG = 0xFF11161F;
    public static final int BAR_FILL = 0xFF4A9CC4;
    public static final int BAR_IDLE = 0xFF8A5A3A;
    public static final int BAR_TIGHT = 0xFFD86A5A;
    public static final int INFINITE = 0xFFE07BF0;
    public static final int SCREEN_BG = 0xF0080B10;
    public static final int PLATE_BG = 0xCC101620;
    public static final int PLATE_GOOD = 0xCC1E4A2A;
    public static final int ITEM_VEIL = 0x50FFFFFF;
    public static final int ITEM_SHADE = 0xD8000000;
    public static final int CHECK_ON = 0xFF14313F;
    public static final int CHECK_OFF = 0xFF1A2029;
    public static final int SLOT_BG = 0xFF161C25;
    public static final int SLOT_HI = 0xFF303A49;
    public static final int SLOT_LO = 0xFF0C1017;
    public static final int LIGHT_BG = 0xFF0A0E14;
    public static final int LIGHT_HI = 0xFF33405A;
    public static final int LIGHT_LO = 0xFF05070B;
    public static final int LIGHT_TEXT = 0xFFE8EDF5;
    public static final int HINT_TEXT = 0xFF7D879A;
    public static final int SLOT_FACE = 0xFF39414E;
    public static final int SLOT_EDGE_HI = 0xFF4E5867;
    public static final int SLOT_EDGE_LO = 0xFF20262E;
    public static final int TOOLTIP_WIDTH = 0x000000C8;
    public static final int BADGE_SOUL = 0xFF2DE0F0;
    public static final int AE2_TEXT = 0xFFC9A9FF;
    public static final int RS_TEXT = 0xFF8FD3FF;

    /** GUI item icons are drawn at this depth by the item renderer. */
    public static final float ITEM_Z = 200.0F;
    /**
     * Depth of overlays above an icon. The item renderer adds 50 to zLevel and a block model reaches
     * about 16 further, so 280 clears a block icon at 200 while staying behind tooltips and the
     * dialog window layer at 300 and the modal job window translated to 400.
     */
    public static final float ITEM_OVERLAY_Z = 280.0F;
    /** Icon depth inside the modal order dialog and recipe tree windows. */
    public static final float DIALOG_ITEM_Z = 300.0F;
    private static final float OVERLAY_LIFT = ITEM_OVERLAY_Z - ITEM_Z;

    /**
     * Narrow receiver for the GL calls needed while an overlay is drawn over an item. Production uses
     * {@link GlLayer}; tests replace it to record the depth of every call without touching a GL context.
     */
    public interface Layer {

        void save();

        void restore();

        void push();

        void translateZ(float z);

        void pop();

        void lighting(boolean enabled);

        void pushMatrix();

        void translate(float x, float y, float z);

        void scale(float x, float y, float z);

        void popMatrix();

        void saveEnable();

        void alphaTest(boolean enabled);

        void restoreEnable();

        void drawRect(int left, int top, int right, int bottom, int color);

        void standardLighting(boolean enabled);

        void depthTest(boolean enabled);

        void color(float r, float g, float b, float a);
    }

    private static final class GlLayer implements Layer {

        @Override
        public void save() {
            GL11.glPushAttrib(
                GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_LIGHTING_BIT);
        }

        @Override
        public void restore() {
            GL11.glPopAttrib();
        }

        @Override
        public void push() {
            GL11.glPushMatrix();
        }

        @Override
        public void translateZ(float z) {
            GL11.glTranslatef(0.0F, 0.0F, z);
        }

        @Override
        public void pop() {
            GL11.glPopMatrix();
        }

        @Override
        public void lighting(boolean enabled) {
            if (enabled) {
                GL11.glEnable(GL11.GL_LIGHTING);
            } else {
                GL11.glDisable(GL11.GL_LIGHTING);
            }
        }

        @Override
        public void pushMatrix() {
            GL11.glPushMatrix();
        }

        @Override
        public void translate(float x, float y, float z) {
            GL11.glTranslatef(x, y, z);
        }

        @Override
        public void scale(float x, float y, float z) {
            GL11.glScalef(x, y, z);
        }

        @Override
        public void popMatrix() {
            GL11.glPopMatrix();
        }

        @Override
        public void saveEnable() {
            GL11.glPushAttrib(GL11.GL_ENABLE_BIT);
        }

        @Override
        public void alphaTest(boolean enabled) {
            if (enabled) {
                GL11.glEnable(GL11.GL_ALPHA_TEST);
            } else {
                GL11.glDisable(GL11.GL_ALPHA_TEST);
            }
        }

        @Override
        public void restoreEnable() {
            GL11.glPopAttrib();
        }

        @Override
        public void drawRect(int left, int top, int right, int bottom, int color) {
            Gui.drawRect(left, top, right, bottom, color);
        }

        @Override
        public void standardLighting(boolean enabled) {
            if (enabled) {
                ItemLight.gui();
            } else {
                RenderHelper.disableStandardItemLighting();
            }
        }

        @Override
        public void depthTest(boolean enabled) {
            if (enabled) {
                GL11.glEnable(GL11.GL_DEPTH_TEST);
            } else {
                GL11.glDisable(GL11.GL_DEPTH_TEST);
            }
        }

        @Override
        public void color(float r, float g, float b, float a) {
            GL11.glColor4f(r, g, b, a);
        }
    }

    private static final Layer GL_LAYER = new GlLayer();
    private static Layer layer = GL_LAYER;

    static void setLayerForTests(Layer value) {
        layer = value == null ? GL_LAYER : value;
    }

    static Layer layerForTests() {
        return layer;
    }

    /**
     * Runs drawing code above icons drawn at {@link #ITEM_Z}: same matrix, lighting off, colour and depth state
     * restored afterwards. This is the single overlay helper used by every window that paints bars, veils,
     * marks or text over an item.
     */
    public static void aboveItem(Runnable draw) {
        aboveItem(ITEM_Z, draw);
    }

    public static void aboveItem(float itemZ, Runnable draw) {
        if (draw == null) {
            return;
        }
        Layer target = layer;
        target.save();
        target.push();
        target.translateZ(itemZ + OVERLAY_LIFT);
        try {
            target.lighting(false);
            draw.run();
        } finally {
            target.pop();
            target.restore();
        }
    }

    /** Draws one item icon with the exact GL state restored afterwards. */
    public static void item(RenderItem itemRender, FontRenderer font, TextureManager textureManager, ItemStack stack,
        int x, int y) {
        item(itemRender, font, textureManager, stack, x, y, ITEM_Z);
    }

    public static void item(RenderItem itemRender, FontRenderer font, TextureManager textureManager, ItemStack stack,
        int x, int y, float itemZ) {
        if (itemRender == null || textureManager == null || stack == null || stack.getItem() == null) {
            return;
        }
        Layer target = layer;
        target.save();
        float oldZ = itemRender.zLevel;
        try {
            target.standardLighting(true);
            target.depthTest(true);
            target.color(1.0F, 1.0F, 1.0F, 1.0F);
            itemRender.zLevel = itemZ;
            itemRender.renderItemAndEffectIntoGUI(font, textureManager, stack, x, y);
        } finally {
            itemRender.zLevel = oldZ;
            target.standardLighting(false);
            target.restore();
        }
    }

    public static void rect(int left, int top, int right, int bottom, int color) {
        int alpha = color >>> 24;
        if (alpha > 0 && alpha < 26) {
            // The game leaves out everything fainter than a tenth: row bands and soft edges would not be there at all.
            Layer target = layer;
            target.saveEnable();
            target.alphaTest(false);
            target.drawRect(left, top, right, bottom, color);
            target.restoreEnable();
            return;
        }
        layer.drawRect(left, top, right, bottom, color);
    }

    /**
     * A rectangle between items. With the item light on its colour would follow whatever was drawn before, and with
     * the depth test on the icons of a window behind would cut holes into it.
     */
    public static void rectAmongItems(int x1, int y1, int x2, int y2, int color) {
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        rect(x1, y1, x2, y2, color);
        GL11.glPopAttrib();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    public static void outlineAmongItems(int x, int y, int w, int h, int color) {
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        outline(x, y, w, h, color);
        GL11.glPopAttrib();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    public static void panel(int x, int y, int width, int height, int color) {
        rect(x, y, x + width, y + height, color);
        rect(x, y, x + width, y + 1, BORDER);
        rect(x, y + height - 1, x + width, y + height, PANEL_SHADOW);
        rect(x, y, x + 1, y + height, BORDER);
        rect(x + width - 1, y, x + width, y + height, PANEL_SHADOW);
        if (width > 4 && height > 4) {
            rect(x + 1, y + 1, x + width - 1, y + 2, PANEL_INNER_HI);
            rect(x + 1, y + 1, x + 2, y + height - 1, PANEL_INNER_HI);
            rect(x + 1, y + height - 2, x + width - 1, y + height - 1, PANEL_INNER_LO);
            rect(x + width - 2, y + 1, x + width - 1, y + height - 1, PANEL_INNER_LO);
        }
    }

    public static void header(int x, int y, int width, int height) {
        for (int row = 0; row < height; row++) {
            float f = height <= 1 ? 0.0F : (float) row / (height - 1);
            rect(x, y + row, x + width, y + row + 1, blend(HEADER_TOP, HEADER_BOT, f));
        }
        rect(x, y, x + width, y + 1, HEADER_EDGE);
        rect(x, y + height - 1, x + width, y + height, HEADER_LINE);
        rect(x, y + height - 1, x + 48, y + height, ACCENT);
    }

    public static void well(int x, int y, int columns, int rows) {
        int width = columns * 18;
        int height = rows * 18;
        rect(x - 2, y - 2, x + width + 2, y, WELL_LO);
        rect(x - 2, y + height, x + width + 2, y + height + 2, WELL_HI);
        rect(x - 2, y - 2, x, y + height + 2, WELL_LO);
        rect(x + width, y - 2, x + width + 2, y + height + 2, WELL_HI);
    }

    public static void slot(int x, int y) {
        rect(x, y, x + 18, y + 18, SLOT_BG);
        rect(x, y, x + 18, y + 1, SLOT_LO);
        rect(x, y, x + 1, y + 18, SLOT_LO);
        rect(x, y + 17, x + 18, y + 18, SLOT_HI);
        rect(x + 17, y, x + 18, y + 18, SLOT_HI);
    }

    /** Small craftable badge at the bottom right corner of a slot, as in the original. */
    public static void craftBadge(int slotX, int slotY) {
        craftBadgeAt(slotX + 9, slotY + 9);
    }

    /** The 7x7 craftable badge at an arbitrary position. */
    public static void craftBadgeAt(int x, int y) {
        craftBadgeAt(x, y, ITEM_Z);
    }

    public static void craftBadgeAt(final int x, final int y, float itemZ) {
        aboveItem(itemZ, new Runnable() {

            @Override
            public void run() {
                rect(x, y, x + 7, y + 7, BADGE_BG);
                rect(x + 1, y + 3, x + 6, y + 4, ACCENT);
                rect(x + 3, y + 1, x + 4, y + 6, ACCENT);
            }
        });
    }

    public static void slotGrid(int x, int y, int columns, int rows) {
        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                slot(x + column * 18, y + row * 18);
            }
        }
    }

    public static void slotLight(int x, int y) {
        rect(x, y, x + 18, y + 18, SLOT_FACE);
        rect(x, y, x + 18, y + 1, SLOT_EDGE_LO);
        rect(x, y, x + 1, y + 18, SLOT_EDGE_LO);
        rect(x, y + 17, x + 18, y + 18, SLOT_EDGE_HI);
        rect(x + 17, y, x + 18, y + 18, SLOT_EDGE_HI);
    }

    public static void slotGridLight(int x, int y, int columns, int rows) {
        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                slotLight(x + column * 18, y + row * 18);
            }
        }
    }

    public static void slotsAround(int x, int y, int columns, int rows) {
        slotGridLight(x - 1, y - 1, columns, rows);
    }

    public static void inset(int x, int y, int width, int height) {
        rect(x, y, x + width, y + height, INSET_BG);
        rect(x, y, x + width, y + 1, SLOT_LO);
        rect(x, y, x + 1, y + height, SLOT_LO);
        rect(x, y + height - 1, x + width, y + height, SLOT_HI);
        rect(x + width - 1, y, x + width, y + height, SLOT_HI);
    }

    public static void lightInset(int x, int y, int width, int height) {
        rect(x, y, x + width, y + height, LIGHT_BG);
        rect(x, y, x + width, y + 1, LIGHT_LO);
        rect(x, y, x + 1, y + height, LIGHT_LO);
        rect(x, y + height - 1, x + width, y + height, LIGHT_HI);
        rect(x + width - 1, y, x + width, y + height, LIGHT_HI);
    }

    public static void outline(int x, int y, int width, int height, int color) {
        rect(x, y, x + width, y + 1, color);
        rect(x, y + height - 1, x + width, y + height, color);
        rect(x, y + 1, x + 1, y + height - 1, color);
        rect(x + width - 1, y + 1, x + width, y + height - 1, color);
    }

    public static void raised(int x, int y, int width, int height, int top, int bottom, int edge) {
        boolean inset = width >= 4 && height >= 4;
        for (int row = 0; row < height; row++) {
            int border = !inset || row != 0 && row != height - 1 ? 0 : 1;
            float f = height <= 1 ? 0.0F : (float) row / (height - 1);
            rect(x + border, y + row, x + width - border, y + row + 1, blend(top, bottom, f));
        }
        int border = inset ? 1 : 0;
        rect(x + border, y, x + width - border, y + 1, edge);
        rect(x + border, y + height - 1, x + width - border, y + height, RAISED_SHADOW);
        rect(x, y + border, x + 1, y + height - border, edge);
        rect(x + width - 1, y + border, x + width, y + height - border, RAISED_SHADOW);
        rect(x + 1, y + 1, x + width - 1, y + 2, lighten(top, 0.25F));
    }

    public static int lighten(int color, float amount) {
        int result = color & 0xFF000000;
        for (int shift = 0; shift < 24; shift += 8) {
            int channel = color >> shift & 0xFF;
            result |= Math.min(255, (int) (channel + (255 - channel) * amount)) << shift;
        }
        return result;
    }

    public static int blend(int from, int to, float amount) {
        int result = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int a = from >> shift & 0xFF;
            int b = to >> shift & 0xFF;
            result |= (int) (a + (b - a) * amount) << shift;
        }
        return result;
    }

    public static int argb(int rgb, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));
        return a << 24 | rgb & 0xFFFFFF;
    }

    public static void frame(int x, int y, int width, int height, int rgb) {
        StarFx.frame(x, y, width, height, rgb);
    }

    /** Draws a vertical gradient with the tooltip colours, saving and restoring the GL state. */
    public static void gradient(int left, int top, int right, int bottom, int topColor, int bottomColor) {
        float topAlpha = (topColor >>> 24) / 255.0F;
        float topRed = (topColor >> 16 & 255) / 255.0F;
        float topGreen = (topColor >> 8 & 255) / 255.0F;
        float topBlue = (topColor & 255) / 255.0F;
        float bottomAlpha = (bottomColor >>> 24) / 255.0F;
        float bottomRed = (bottomColor >> 16 & 255) / 255.0F;
        float bottomGreen = (bottomColor >> 8 & 255) / 255.0F;
        float bottomBlue = (bottomColor & 255) / 255.0F;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glShadeModel(GL11.GL_SMOOTH);
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.setColorRGBA_F(topRed, topGreen, topBlue, topAlpha);
        tessellator.addVertex(right, top, 0.0D);
        tessellator.addVertex(left, top, 0.0D);
        tessellator.setColorRGBA_F(bottomRed, bottomGreen, bottomBlue, bottomAlpha);
        tessellator.addVertex(left, bottom, 0.0D);
        tessellator.addVertex(right, bottom, 0.0D);
        tessellator.draw();
        GL11.glShadeModel(GL11.GL_FLAT);
        GL11.glPopAttrib();
    }

    /**
     * Draws a tooltip with the original SccTooltipColors background and border. Lines are
     * wrapped to the original 200 px limit and kept inside the screen.
     */
    public static void tooltip(FontRenderer font, List<String> lines, int mouseX, int mouseY, int screenWidth,
        int screenHeight) {
        if (font == null || lines == null || lines.isEmpty()) {
            return;
        }
        int maxWidth = Math.max(120, Math.min(200, screenWidth / 2 - 16));
        List<String> wrapped = new ArrayList<String>();
        for (String line : lines) {
            if (line == null) {
                continue;
            }
            List<String> parts = font.listFormattedStringToWidth(line, maxWidth);
            if (parts == null || parts.isEmpty()) {
                wrapped.add("");
            } else {
                wrapped.addAll(parts);
            }
        }
        if (wrapped.isEmpty()) {
            return;
        }
        int width = 0;
        for (String line : wrapped) {
            width = Math.max(width, font.getStringWidth(line));
        }
        int height = wrapped.size() * 10;
        int left = mouseX + 12;
        int top = mouseY - 12;
        if (left + width + 6 > screenWidth) {
            left = mouseX - width - 12;
        }
        if (left < 2) {
            left = 2;
        }
        if (top + height + 6 > screenHeight) {
            top = screenHeight - height - 6;
        }
        if (top < 2) {
            top = 2;
        }
        int bgLeft = left - 3;
        int bgTop = top - 4;
        int bgRight = left + width + 3;
        int bgBottom = top + height + 4;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        try {
            gradient(bgLeft, bgTop, bgRight, bgBottom, SccTooltipColors.BG_TOP, SccTooltipColors.BG_BOTTOM);
            gradient(bgLeft, bgTop, bgRight, bgTop + 1, SccTooltipColors.BORDER_TOP, SccTooltipColors.BORDER_TOP);
            gradient(
                bgLeft,
                bgBottom - 1,
                bgRight,
                bgBottom,
                SccTooltipColors.BORDER_BOTTOM,
                SccTooltipColors.BORDER_BOTTOM);
            gradient(
                bgLeft,
                bgTop + 1,
                bgLeft + 1,
                bgBottom - 1,
                SccTooltipColors.BORDER_TOP,
                SccTooltipColors.BORDER_BOTTOM);
            gradient(
                bgRight - 1,
                bgTop + 1,
                bgRight,
                bgBottom - 1,
                SccTooltipColors.BORDER_TOP,
                SccTooltipColors.BORDER_BOTTOM);
            int textY = top;
            for (String line : wrapped) {
                font.drawStringWithShadow(line, left, textY, 0xFFFFFF);
                textY += 10;
            }
        } finally {
            GL11.glPopAttrib();
        }
    }

    public static void section(int x, int y, int right, int rgb) {
        section(null, null, x, y, right, rgb);
    }

    /**
     * Section heading with its rule after the text, as in the original StarFx.section: the label
     * is drawn at {@code x, y} and the line starts four pixels after it, never through it.
     */
    public static void section(FontRenderer font, String label, int x, int y, int right, int rgb) {
        int labelWidth = font == null || label == null || label.isEmpty() ? 0 : font.getStringWidth(label);
        if (labelWidth > 0) {
            font.drawString(label, x, y, 0xFF000000 | rgb, false);
        }
        int lineX = sectionLineX(x, labelWidth);
        if (lineX < right) {
            // The original draws four pixels below y, in the gap between two parts of a window.
            rect(lineX, y + 4, right, y + 5, argb(rgb, 0.35F));
            rect(lineX, y + 4, Math.min(right, lineX + 12), y + 5, argb(rgb, 0.7F));
        }
    }

    /** Left end of a section rule after a label of the given width. */
    public static int sectionLineX(int x, int labelWidth) {
        int width = Math.max(0, labelWidth);
        return x + width + (width > 0 ? 4 : 0);
    }

    public static void verticalScrollbar(int x, int y, int height, int count, int columns, int rows, int scroll) {
        int totalRows = (count + columns - 1) / columns;
        if (totalRows <= rows) {
            return;
        }
        int thumbHeight = Math.max(12, height * rows / totalRows);
        int thumbY = y + (height - thumbHeight) * scroll / Math.max(1, totalRows - rows);
        rect(x, y, x + 4, y + height, SCROLL_TRACK);
        rect(x + 1, thumbY + 1, x + 3, thumbY + thumbHeight - 1, SCROLL_THUMB);
        rect(x + 1, thumbY + 1, x + 2, thumbY + thumbHeight - 1, ACCENT);
    }

    public static void count(FontRenderer font, int x, int y, String text, boolean background) {
        count(font, x, y, text, background, COUNT_TEXT);
    }

    public static void count(FontRenderer font, int x, int y, String text, boolean background, int color) {
        countAt(font, x, y, text, background, color, ITEM_Z);
    }

    /** Draws a stack count above an item at {@code itemZ}; windows with deeper icons pass their icon depth. */
    public static void countAt(final FontRenderer font, final int x, final int y, final String text,
        final boolean background, final int color, float itemZ) {
        if (font == null || text == null || text.isEmpty()) {
            return;
        }
        aboveItem(itemZ, new Runnable() {

            @Override
            public void run() {
                int width = font.getStringWidth(text);
                float scale = 0.75F;
                int scaledWidth = (int) Math.ceil(width * scale);
                int scaledHeight = Math.max(1, (int) Math.ceil(7.0F * scale));
                int textX = x + 16 - scaledWidth;
                int textY = y + 16 - scaledHeight;
                if (background) {
                    rect(textX - 1, textY - 1, x + 16, y + 16, COUNT_BG);
                }
                Layer target = layer;
                target.pushMatrix();
                target.translate(textX, textY, 0.0F);
                target.scale(scale, scale, 1.0F);
                font.drawString(text, 0, 0, color, false);
                target.popMatrix();
            }
        });
    }

    public static boolean clippedText(FontRenderer font, String text, int x, int y, int maxWidth, int color) {
        if (font == null || text == null) {
            return false;
        }
        TextFit.Fit fit = TextFit.clip(text, maxWidth, ClientFont.width(font));
        font.drawString(fit.shown, x, y, color);
        return fit.cut;
    }

    public static TextFit.Fit fittedText(FontRenderer font, String text, int x, int y, int maxWidth, int color) {
        if (font == null) {
            return new TextFit.Fit(text, "", 1.0F, false);
        }
        TextFit.Fit fit = TextFit.single(text, maxWidth, ClientFont.width(font), true);
        ClientFont.draw(font, fit, x, y, color, false);
        return fit;
    }

    public static TextFit.Fit fittedCentered(FontRenderer font, String text, int x, int y, int width, int color) {
        if (font == null) {
            return new TextFit.Fit(text, "", 1.0F, false);
        }
        TextFit.Fit fit = TextFit.single(text, Math.max(0, width - 4), ClientFont.width(font), true);
        int drawX = x + Math.max(2, (width - fit.width(ClientFont.width(font))) / 2);
        ClientFont.draw(font, fit, drawX, y, color, false);
        return fit;
    }

    public static TextFit.Fit fittedRight(FontRenderer font, String text, int rightX, int y, int maxWidth, int color) {
        if (font == null) {
            return new TextFit.Fit(text, "", 1.0F, false);
        }
        TextFit.Fit fit = TextFit.single(text, maxWidth, ClientFont.width(font), true);
        int drawX = rightX - fit.width(ClientFont.width(font));
        ClientFont.draw(font, fit, drawX, y, color, false);
        return fit;
    }

    public static int scrollFromMouse(double mouseY, int top, int height, int count, int columns, int rows) {
        int totalRows = (count + columns - 1) / columns;
        if (totalRows <= rows) {
            return 0;
        }
        int thumbHeight = Math.max(12, height * rows / totalRows);
        double range = Math.max(1, height - thumbHeight);
        double fraction = (mouseY - top - thumbHeight / 2.0) / range;
        return (int) Math.round(Math.max(0.0, Math.min(1.0, fraction)) * (totalRows - rows));
    }

    public static boolean onScrollbar(double mouseX, double mouseY, int x, int y, int height) {
        return mouseX >= x - 2 && mouseX <= x + 6 && mouseY >= y && mouseY < y + height;
    }

    public static String num(long value) {
        return ClientLanguage.grouped(value);
    }

    public static String stacks(long count, int maxStack) {
        if (maxStack > 1 && count >= maxStack) {
            long full = count / maxStack;
            long rest = count % maxStack;
            return rest == 0L ? full + " x " + maxStack : full + " x " + maxStack + " + " + rest;
        }
        return "";
    }

    /** Draws a 14x14 chassis tab button as in the original rail. */
    public static void tab(int x, int y, int width, int height, boolean selected, boolean hover) {
        if (width < 6 || height < 6) {
            rect(x, y, x + width, y + height, selected ? TAB_SEL_FLAT : CHASSIS_BOT);
            return;
        }
        int top = hover ? lighten(CHASSIS_TOP, 0.3F) : CHASSIS_TOP;
        int bottom = hover ? lighten(CHASSIS_BOT, 0.3F) : CHASSIS_BOT;
        for (int row = 0; row < height; row++) {
            int border = row != 0 && row != height - 1 ? 0 : 1;
            float blend = height <= 1 ? 0.0F : (float) row / (height - 1);
            rect(x + border, y + row, x + width - border, y + row + 1, blend(top, bottom, blend));
        }
        int edge = selected ? TAB_SEL_EDGE : CHASSIS_EDGE;
        rect(x + 1, y, x + width - 1, y + 1, edge);
        rect(x + 1, y + height - 1, x + width - 1, y + height, edge);
        rect(x, y + 1, x + 1, y + height - 1, edge);
        rect(x + width - 1, y + 1, x + width, y + height - 1, edge);
        int highlight = selected ? TAB_SEL_HI : CHASSIS_HI;
        rect(x + 2, y + 1, x + width - 2, y + 2, highlight);
        rect(x + 1, y + 2, x + 2, y + height - 2, highlight);
        rect(x + 2, y + height - 2, x + width - 2, y + height - 1, CHASSIS_LO);
        rect(x + width - 2, y + 2, x + width - 1, y + height - 2, CHASSIS_LO);
        rect(x + 2, y + 2, x + width - 2, y + height - 2, hover ? lighten(CHASSIS_PANEL, 0.16F) : CHASSIS_PANEL);
        rect(x + 2, y + 2, x + width - 2, y + 3, CHASSIS_PANEL_SHADE);
        rect(x + 2, y + 2, x + 3, y + height - 2, CHASSIS_PANEL_SHADE);
        if (selected) {
            rect(x + 3, y + 3, x + width - 2, y + height - 2, TAB_SEL_WASH);
        }
    }

    public static boolean hasGlyph(String id) {
        return id != null && glyphs().containsKey(id);
    }

    public static int glyphWidth(String id) {
        String[] rows = id == null ? null : glyphs().get(id);
        return rows == null || rows.length == 0 ? 0 : rows[0].length();
    }

    /** Horizontal arrow used by recipe cards, with the head on the right. */
    public static void arrow(int x, int centerY, int width, int color) {
        int body = Math.max(4, width - 4);
        rect(x, centerY - 1, x + body, centerY + 1, color);
        for (int row = 0; row < 4; row++) {
            int half = 4 - row;
            rect(x + body + row, centerY - half, x + body + row + 1, centerY + half, color);
        }
    }

    /** Draws a pixel glyph in the given box and color. */
    public static void glyph(String id, int x, int y, int width, int height, int color) {
        String[] rows = glyphs().get(id);
        if (rows == null || rows.length == 0) {
            return;
        }
        int left = x + (width - rows[0].length()) / 2;
        int top = y + (height - rows.length) / 2;
        for (int row = 0; row < rows.length; row++) {
            String line = rows[row];
            for (int column = 0; column < line.length(); column++) {
                if (line.charAt(column) == '#') {
                    rect(left + column, top + row, left + column + 1, top + row + 1, color);
                }
            }
        }
    }

    public static void clickSound() {
        SccSounds.uiClick();
    }

    private static Map<String, String[]> glyphs() {
        return Glyphs.TABLE;
    }

    private static final class Glyphs {

        private static final Map<String, String[]> TABLE = build();

        private static Map<String, String[]> build() {
            Map<String, String[]> map = new HashMap<String, String[]>();
            map.put(
                "plus",
                new String[] { "........", "...##...", "...##...", ".######.", ".######.", "...##...", "...##...",
                    "........" });
            map.put(
                "minus",
                new String[] { "........", "........", "........", ".######.", ".######.", "........", "........",
                    "........" });
            map.put(
                "sort",
                new String[] { "...#....", "..###...", ".#####..", "........", "........", ".#####..", "..###...",
                    "...#...." });
            map.put(
                "category",
                new String[] { "###.###.", "###.###.", "###.###.", "........", "###.###.", "###.###.", "###.###.",
                    "........" });
            map.put(
                "check",
                new String[] { ".........###", "........####", ".......####.", ".###...####.", "#####.####..",
                    "##########..", ".########...", "..#####.....", "...###......", "....#......." });
            map.put(
                "hammer",
                new String[] { ".#####..", "#######.", ".#####..", "...#....", "...#....", "...#....", "...#....",
                    "........" });
            map.put(
                "funnel",
                new String[] { "########", ".######.", "..####..", "...##...", "...##...", "...##...", "...#....",
                    "........" });
            map.put(
                "search",
                new String[] { "..###...", ".#...#..", "#.....#.", "#.....#.", ".#...#..", "..###.#.", ".......#",
                    "........" });
            map.put(
                "more",
                new String[] { "........", "........", "........", "##.##.##", "##.##.##", "........", "........",
                    "........" });
            map.put(
                "orders",
                new String[] { "..####..", "##.##.##", "#......#", "#.####.#", "#......#", "#.###..#", "#......#",
                    "########" });
            map.put(
                "netcheck",
                new String[] { "...##...", "..####..", "..#..#..", ".##..##.", ".######.", "###..###", "########",
                    "........" });
            map.put(
                "hole",
                new String[] { "..####..", ".#....##", "#..##..#", "#.#..#.#", "#.#..#.#", "#..##..#", "##....#.",
                    "..####.." });
            map.put(
                "hidden",
                new String[] { ".......#", "..#####.", ".#...##.", "#..##..#", "#..##..#", ".##...#.", ".#####..",
                    "#......." });
            map.put(
                "history",
                new String[] { "........", "......#.", ".....##.", ".#..###.", ".##.###.", ".######.", ".######.",
                    "########" });
            map.put(
                "layout",
                new String[] { "########", "#......#", "########", "#......#", "########", "#..#...#", "#..#...#",
                    "########" });
            map.put(
                "pin",
                new String[] { "..####..", ".##..##.", ".##..##.", "..####..", ".######.", "...##...", "...##...",
                    "....#..." });
            map.put(
                "pin_big",
                new String[] { ".......###...", "......#####..", ".....#######.", ".....########", "....#########",
                    "....#########", "....########.", "....#######..", "...######....", "..###........",
                    ".###.........", ".##..........", "............." });
            map.put(
                "cross",
                new String[] { "........", ".#....#.", "..#..#..", "...##...", "...##...", "..#..#..", ".#....#.",
                    "........" });
            map.put(
                "fade",
                new String[] { "########", "#......#", "#.#..#.#", "#......#", "#.#..#.#", "#......#", "########",
                    "........" });
            map.put(
                "sound",
                new String[] { "...#....", "..###...", ".#####..", "..###...", "........", ".##.##..", ".##.##..",
                    "........" });
            map.put(
                "scale",
                new String[] { "####....", "##......", "#.#.....", "#..#....", "....#..#", ".....#.#", "......##",
                    "....####" });
            map.put(
                "dir_in",
                new String[] { ".....##.....", "....####....", "....####....", "...######...", "..########..",
                    ".##########.", "###.####.###", "###..##..###", "############", "############", "############",
                    ".##########." });
            map.put(
                "dir_out",
                new String[] { ".....##.....", "....####....", "...######...", "..########..", ".##########.",
                    "###.####.###", "###.####.###", "###.####.###", "############", "############", "############",
                    ".##########." });
            map.put(
                "dir_both",
                new String[] { "...##....##...", "..####..####..", "..####.#######", ".###########", "#############",
                    ".######.#####", "###.##..####", "###......###", "############", "############", "############",
                    ".##########." });
            map.put(
                "list_white",
                new String[] { ".##########.", "############", "##########.#", "#########.##", "###.###.####",
                    "##.##.######", "###.########", "####.#######", "############", "############", "############",
                    ".##########." });
            map.put(
                "list_black",
                new String[] { ".##########.", "############", "############", "############", "############",
                    "############", "############", "############", "############", "############", "############",
                    ".##########." });
            map.put(
                "craft",
                new String[] { ".########...", "##########..", "##########..", "##########..", ".######.....",
                    "...##..##...", "...##..####.", "...##.######", "...##.######", "...##..####.", "....##..##..",
                    "............" });
            map.put(
                "energy",
                new String[] { "......###...", ".....#####..", "....####....", "...####....", "..#########.",
                    "...#####....", "...####.....", "..####......", ".#####......", ".###........", "..#.........",
                    "............" });
            map.put(
                "cycle",
                new String[] { "....####.###", "..##########", ".#########..", ".###..####..", "###....###..",
                    "###.......##", ".##.......##", "..###.....##", ".######..###", ".###########", ".###.#####..",
                    "..#.####...." });
            map.put(
                "wand",
                new String[] { "............", ".........#..", "........###.", "......#####.", ".....####...",
                    "....####....", "...####.....", "..####......", ".####.......", "####........", ".##.........",
                    "............" });
            map.put(
                "sides_none",
                new String[] { "...########...", "..##########..", ".############.", "###......#####", "###...###.###",
                    "###..###..###", "###.###...###", "#######...###", "####......###", ".############.",
                    "..##########..", "...########..." });
            map.put(
                "rs_ignore",
                new String[] { "............", "............", "............", ".......##...", "..##..###...",
                    ".####.#####.", "######.###..", ".#########..", "..#######...", "..########..", "...######...",
                    "....####...." });
            map.put(
                "rs_high",
                new String[] { "............", ".#...##...#.", "..#.####.#..", "...######...", "...######...",
                    "...######...", "....####....", "....####....", "....####....", "....####....", "....####....",
                    ".....###...." });
            map.put(
                "rs_low",
                new String[] { "............", "............", "....####....", "...######...", "...######...",
                    "...######...", "....####....", "....####....", "....####....", "....####....", "....####....",
                    ".....###...." });
            map.put(
                "sound",
                new String[] { ".....#......", "....###..#..", ".#######.#..", "#######.#..#", "#######.#..#",
                    "#######.#..#", "#######.#..#", ".#######.#..", "....###..#..", ".....#......" });
            map.put(
                "sound_off",
                new String[] { ".....#......", "....###.....", ".#######....", "#######.#..#", "#######..#.#",
                    "#######...#.", "#######..#.#", ".#######.#..#", "....###.....", ".....#......" });
            map.put(
                "sides",
                new String[] { "########", "#......#", "#..##..#", "#..##..#", "#......#", "########", "........",
                    "........" });
            map.put(
                "flow_in",
                new String[] { "........", "...#....", "....#...", "#######.", "#######.", "....#...", "...#....",
                    "........" });
            map.put(
                "flow_out",
                new String[] { "........", "...#....", "..#.....", ".#######", ".#######", "..#.....", "...#....",
                    "........" });
            map.put(
                "flow_both",
                new String[] { "..#..#..", ".###.##.", "#######.", "........", "#######.", ".###.##.", "..#..#..",
                    "........" });
            map.put(
                "swap",
                new String[] { ".....#..", "#######.", ".....#..", "........", "..#.....", ".#######", "..#.....",
                    "........" });
            map.put(
                "list",
                new String[] { "........", "##.#####", "........", "##.#####", "........", "##.#####", "........",
                    "........" });
            map.put(
                "refresh",
                new String[] { "..####..", ".##..##.", ".#....#.", "........", "........", ".#....#.", ".##..##.",
                    "..####.." });
            map.put(
                "bell",
                new String[] { "...##...", "..####..", ".######.", ".######.", ".######.", "########", "........",
                    "...##..." });
            map.put(
                "question",
                new String[] { ".####...", "#....#..", ".....#..", "....#...", "...#....", "........", "...#....",
                    "........" });
            map.put(
                "gear",
                new String[] { "..#..#..", ".######.", ".##..##.", "##....##", "##....##", ".##..##.", ".######.",
                    "..#..#.." });
            map.put(
                "check",
                new String[] { "........", "......##", ".....##.", "##..##..", ".##.##..", "..###...", "...#....",
                    "........" });
            map.put(
                "arrow_left",
                new String[] { "........", "...#....", "..##....", ".#######", ".#######", "..##....", "...#....",
                    "........" });
            map.put(
                "arrow_right",
                new String[] { "........", "....#...", "....##..", "#######.", "#######.", "....##..", "....#...",
                    "........" });
            map.put(
                "mouse",
                new String[] { "..####..", ".#.##.#.", ".#.##.#.", ".#....#.", ".#....#.", ".#....#.", "..####..",
                    "........" });
            map.put(
                "mouse_plus",
                new String[] { "..###...", ".#.#.#..", ".#.#.#..", ".#...#.#", ".#...###", ".#...#.#", "..###...",
                    "........" });
            map.put(
                "bag",
                new String[] { "..####..", "..#..#..", ".######.", "#......#", "#.####.#", "#......#", "#......#",
                    ".######." });
            map.put(
                "radio",
                new String[] { "#......#", "#.#..#.#", "#.#..#.#", "#.#..#.#", "#..##..#", "...##...", "...##...",
                    "..####.." });
            map.put(
                "lock",
                new String[] { "..####..", ".#....#.", ".#....#.", "########", "##....##", "##.##.##", "##....##",
                    "########" });
            map.put(
                "controller",
                new String[] { "########", "#......#", "#....#.#", "#.#..#.#", "#.#.##.#", "########", "...##...",
                    ".######." });
            map.put(
                "magnet",
                new String[] { ".######.", "##....##", "##....##", "##....##", "##....##", "........", "##....##",
                    "##....##" });
            map.put(
                "food",
                new String[] { "...###..", "..#####.", "..#####.", "..####..", "..###...", ".#......", "#.#.....",
                    "##......" });
            return map;
        }
    }
}
