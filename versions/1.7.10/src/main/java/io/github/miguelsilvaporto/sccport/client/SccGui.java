package io.github.miguelsilvaporto.sccport.client;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;

import org.lwjgl.opengl.GL11;

import io.github.miguelsilvaporto.sccport.window.TextFit;
import io.github.miguelsilvaporto.sccport.window.client.ClientFont;
import io.github.miguelsilvaporto.sccport.window.client.ClientLanguage;

/**
 * Drawing helpers and dark theme colours of the original SCC screens, reduced to what the
 * Storage Connector window needs. Colours and frames come from SccGui/SccTheme of Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), de/scc/calculator/client/screen/SccGui.java and SccTheme.java.
 */
public final class SccGui extends Gui {

    public static final int BG = -15855079;
    public static final int PANEL = -15328217;
    public static final int BORDER = -13418406;
    public static final int TEXT = -1511947;
    public static final int MUTED = -7497813;
    public static final int ACCENT = -10499592;
    public static final int GOOD = -8660849;
    public static final int WARN = -868018;
    public static final int BAD = -1019528;
    public static final int PANEL_SHADOW = -16184303;
    public static final int PANEL_INNER_HI = -14472389;
    public static final int PANEL_INNER_LO = -15986923;
    public static final int HEADER_TOP = -14406082;
    public static final int HEADER_BOT = -15064528;
    public static final int HEADER_EDGE = -14142906;
    public static final int HEADER_LINE = -14011578;
    public static final int INSET_BG = -15920616;
    public static final int SLOT_BG = -15328219;
    public static final int SLOT_HI = -13616567;
    public static final int SLOT_LO = -15986665;
    public static final int SLOT_FACE = -13024946;
    public static final int SLOT_EDGE_HI = -11642777;
    public static final int SLOT_EDGE_LO = -14670290;
    public static final int BTN_TOP = -14011579;
    public static final int BTN_BOT = -14999248;
    public static final int BTN_HOVER_TOP = -13287334;
    public static final int BTN_HOVER_BOT = -14472646;
    public static final int BTN_SEL_TOP = -12944219;
    public static final int BTN_SEL_BOT = -14462613;
    public static final int BTN_SEL_HOVER_TOP = -12086850;
    public static final int BTN_SEL_HOVER_BOT = -13868665;
    public static final int BTN_SEL_TEXT = -1;
    public static final int RAISED_SHADOW = -15723492;
    public static final int ITEM_SHADE = -671088640;
    public static final int LIGHT_BG = -16118252;
    public static final int LIGHT_HI = -13418406;
    public static final int LIGHT_LO = -16447733;
    public static final int LIGHT_TEXT = -1511947;
    public static final int HINT_TEXT = -8550502;
    public static final int BAR_TIGHT = -2594214;
    public static final int STAGE_HINT = -6310968;
    public static final int ROW_ALT = 0x14FFFFFF;
    public static final int ROW_HOVER = 0x30FFFFFF;
    public static final int GRID_HOVER = 0x33FFFFFF;
    public static final int GLYPH = 0xFF63C8F0;
    public static final int GLYPH_OFF = 0xFF4A5364;
    public static final int TREE_CRAFT = 0xFF4A7FB5;
    public static final int SCROLL_TRACK = 0xFF171D26;
    public static final int SCROLL_THUMB = 0xFF4A5568;
    public static final int BADGE_BG = 0xD00E1219;

    private static final Map<String, String[]> GLYPHS = new HashMap<String, String[]>();

    static {
        GLYPHS.put(
            "flow_in",
            new String[] { "........", "...##...", "...##...", ".######.", "..####..", "...##...", "........",
                "..####.." });
        GLYPHS.put(
            "flow_out",
            new String[] { "..####..", "........", "...##...", "..####..", ".######.", "...##...", "...##...",
                "........" });
        GLYPHS.put(
            "flow_both",
            new String[] { "...##...", "..####..", ".##..##.", "...##...", "...##...", ".##..##.", "..####..",
                "...##..." });
        GLYPHS.put(
            "list",
            new String[] { "........", "##.#####", "........", "##.#####", "........", "##.#####", "........",
                "........" });
        GLYPHS.put(
            "hidden",
            new String[] { ".......#", "..#####.", ".#...##.", "#..##..#", "#..##..#", ".##...#.", ".#####..",
                "#......." });
        GLYPHS.put(
            "plus",
            new String[] { "........", "...##...", "...##...", ".######.", ".######.", "...##...", "...##...",
                "........" });
        GLYPHS.put(
            "minus",
            new String[] { "........", "........", "........", ".######.", ".######.", "........", "........",
                "........" });
        GLYPHS.put(
            "check",
            new String[] { "........", "......##", ".....##.", "##..##..", ".##.##..", "..###...", "...#....",
                "........" });
        GLYPHS.put(
            "cross",
            new String[] { "........", ".#....#.", "..#..#..", "...##...", "...##...", "..#..#..", ".#....#.",
                "........" });
        GLYPHS.put(
            "arrow_left",
            new String[] { "........", "...#....", "..##....", ".#######", ".#######", "..##....", "...#....",
                "........" });
        GLYPHS.put(
            "arrow_right",
            new String[] { "........", "....#...", "....##..", "#######.", "#######.", "....##..", "....#...",
                "........" });
        GLYPHS.put(
            "pin",
            new String[] { "..####..", ".##..##.", ".##..##.", "..####..", ".######.", "...##...", "...##...",
                "....#..." });
        GLYPHS.put(
            "gear",
            new String[] { "..#..#..", ".######.", ".##..##.", "##....##", "##....##", ".##..##.", ".######.",
                "..#..#.." });
        GLYPHS.put(
            "trash",
            new String[] { "..####..", ".######.", "........", "########", ".#.##.#.", ".#.##.#.", ".#.##.#.",
                "..####.." });
        GLYPHS.put(
            "play",
            new String[] { "........", ".##.....", ".####...", ".######.", ".#######", ".######.", ".####...",
                ".##....." });
        GLYPHS.put(
            "stop",
            new String[] { "........", "..####..", "..####..", "..####..", "..####..", "..####..", "........",
                "........" });
        GLYPHS.put(
            "controller",
            new String[] { "########", "#......#", "#....#.#", "#.#..#.#", "#.#.##.#", "########", "...##...",
                ".######." });
        GLYPHS.put(
            "fuel",
            new String[] { "...##...", "..####..", ".##..##.", ".##..##.", ".######.", ".######.", "..####..",
                "........" });
        GLYPHS.put(
            "clock",
            new String[] { "..####..", ".#....#.", "#..##..#", "#..#...#", "#..#...#", "#......#", ".#....#.",
                "..####.." });
        GLYPHS.put(
            "matter",
            new String[] { "...##...", "..####..", ".##..##.", "###..###", ".##..##.", "..####..", "...##...",
                "........" });
        GLYPHS.put(
            "refresh",
            new String[] { "..####..", ".##..##.", ".#....#.", "........", "........", ".#....#.", ".##..##.",
                "..####.." });
        GLYPHS.put(
            "search",
            new String[] { "..###...", ".#...#..", "#.....#.", "#.....#.", ".#...#..", "..###.#.", ".......#",
                "........" });
        GLYPHS.put(
            "star",
            new String[] { "...##...", "...##...", ".######.", "########", ".######.", "..####..", ".##..##.",
                "........" });
        GLYPHS.put(
            "up",
            new String[] { "........", "...##...", "..####..", ".######.", "########", "........", "........",
                "........" });
        GLYPHS.put(
            "down",
            new String[] { "........", "........", "........", "########", ".######.", "..####..", "...##...",
                "........" });
    }

    private SccGui() {}

    public static void rect(int x1, int y1, int x2, int y2, int color) {
        int alpha = color >>> 24;
        if (alpha > 0 && alpha < 26) {
            // The game leaves out everything fainter than a tenth: row bands and soft edges would not be there at all.
            GL11.glPushAttrib(GL11.GL_ENABLE_BIT);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            drawRect(x1, y1, x2, y2, color);
            GL11.glPopAttrib();
            return;
        }
        drawRect(x1, y1, x2, y2, color);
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

    public static void panel(int x, int y, int w, int h, int fill) {
        rect(x, y, x + w, y + h, fill);
        rect(x, y, x + w, y + 1, BORDER);
        rect(x, y + h - 1, x + w, y + h, PANEL_SHADOW);
        rect(x, y, x + 1, y + h, BORDER);
        rect(x + w - 1, y, x + w, y + h, PANEL_SHADOW);
        if (w > 4 && h > 4) {
            rect(x + 1, y + 1, x + w - 1, y + 2, PANEL_INNER_HI);
            rect(x + 1, y + 1, x + 2, y + h - 1, PANEL_INNER_HI);
            rect(x + 1, y + h - 2, x + w - 1, y + h - 1, PANEL_INNER_LO);
            rect(x + w - 2, y + 1, x + w - 1, y + h - 1, PANEL_INNER_LO);
        }
    }

    public static void rail(int x, int y, int w, int h) {
        panel(x, y, w, h, BG);
    }

    public static void header(int x, int y, int w, int h) {
        for (int row = 0; row < h; row++) {
            float t = h <= 1 ? 0.0F : (float) row / (h - 1);
            rect(x, y + row, x + w, y + row + 1, blend(HEADER_TOP, HEADER_BOT, t));
        }
        rect(x, y, x + w, y + 1, HEADER_EDGE);
        rect(x, y + h - 1, x + w, y + h, HEADER_LINE);
        rect(x, y + h - 1, x + Math.min(w, 48), y + h, ACCENT);
    }

    public static void raised(int x, int y, int w, int h, int top, int bottom, int border) {
        boolean rounded = w >= 4 && h >= 4;
        for (int row = 0; row < h; row++) {
            int inset = !rounded || row != 0 && row != h - 1 ? 0 : 1;
            float t = h <= 1 ? 0.0F : (float) row / (h - 1);
            rect(x + inset, y + row, x + w - inset, y + row + 1, blend(top, bottom, t));
        }
        int inset = rounded ? 1 : 0;
        rect(x + inset, y, x + w - inset, y + 1, border);
        rect(x + inset, y + h - 1, x + w - inset, y + h, RAISED_SHADOW);
        rect(x, y + inset, x + 1, y + h - inset, border);
        rect(x + w - 1, y + inset, x + w, y + h - inset, RAISED_SHADOW);
        rect(x + 1, y + 1, x + w - 1, y + 2, lighten(top, 0.25F));
    }

    public static void inset(int x, int y, int w, int h) {
        rect(x, y, x + w, y + h, INSET_BG);
        rect(x, y, x + w, y + 1, SLOT_LO);
        rect(x, y, x + 1, y + h, SLOT_LO);
        rect(x, y + h - 1, x + w, y + h, SLOT_HI);
        rect(x + w - 1, y, x + w, y + h, SLOT_HI);
    }

    public static void slot(int x, int y) {
        rect(x, y, x + 18, y + 18, SLOT_BG);
        rect(x, y, x + 18, y + 1, SLOT_LO);
        rect(x, y, x + 1, y + 18, SLOT_LO);
        rect(x, y + 17, x + 18, y + 18, SLOT_HI);
        rect(x + 17, y, x + 18, y + 18, SLOT_HI);
    }

    public static void slotGrid(int x, int y, int cols, int rows) {
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                slot(x + col * 18, y + row * 18);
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

    public static void slotGridLight(int x, int y, int cols, int rows) {
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                slotLight(x + col * 18, y + row * 18);
            }
        }
    }

    public static void slotsAround(int x, int y, int cols, int rows) {
        slotGridLight(x - 1, y - 1, cols, rows);
    }

    public static void textField(int x, int y, int w, int h, boolean focused) {
        rect(x, y, x + w, y + h, LIGHT_BG);
        rect(x, y, x + w, y + 1, LIGHT_LO);
        rect(x, y, x + 1, y + h, LIGHT_LO);
        rect(x, y + h - 1, x + w, y + h, LIGHT_HI);
        rect(x + w - 1, y, x + w, y + h, LIGHT_HI);
        if (focused) {
            rect(x, y, x + w, y + 1, ACCENT);
            rect(x, y + h - 1, x + w, y + h, ACCENT);
            rect(x, y, x + 1, y + h, ACCENT);
            rect(x + w - 1, y, x + w, y + h, ACCENT);
        }
    }

    public static void denyMark(int x, int y) {
        rect(x, y, x + 18, y + 1, BAD);
        rect(x, y + 17, x + 18, y + 18, BAD);
        rect(x, y, x + 1, y + 18, BAD);
        rect(x + 17, y, x + 18, y + 18, BAD);
        for (int i = 0; i < 14; i++) {
            rect(x + 2 + i, y + 15 - i, x + 4 + i, y + 17 - i, BAD & 0xffffff | 0xc0000000);
        }
    }

    public static String num(long value) {
        return ClientLanguage.grouped(value);
    }

    public static TextFit.Width widthOf(FontRenderer font) {
        return ClientFont.width(font);
    }

    /** Shrinks a text down to three quarters before it is cut, as the original does. */
    public static void fitted(FontRenderer font, String text, int x, int y, int maxWidth, int color) {
        fittedResult(font, text, x, y, maxWidth, color);
    }

    /**
     * Draws the first of the texts that fits at the font's own size, the last one cut if none does. For numbers:
     * a shrunk pixel font loses strokes and 8, 0 and 6 can no longer be told apart.
     */
    public static void firstFitting(FontRenderer font, String[] texts, int x, int y, int maxWidth, int color) {
        if (font != null) {
            TextFit.Fit fit = TextFit
                .clip(TextFit.firstFitting(texts, maxWidth, widthOf(font)), maxWidth, widthOf(font));
            // The shadow keeps the text readable where a bright bar lies under it.
            font.drawStringWithShadow(fit.shown, x, y, color);
        }
    }

    /** Same as {@link #fitted} and says whether the text had to be cut (show the full text in a tooltip). */
    public static boolean fittedResult(FontRenderer font, String text, int x, int y, int maxWidth, int color) {
        if (font == null) {
            return false;
        }
        TextFit.Fit fit = TextFit.single(text, maxWidth, widthOf(font), true);
        ClientFont.draw(font, fit, x, y, color, false);
        return fit.cut;
    }

    public static boolean clipped(FontRenderer font, String text, int x, int y, int width, int color) {
        if (font == null || text == null) {
            return false;
        }
        TextFit.Fit fit = TextFit.clip(text, width, widthOf(font));
        font.drawString(fit.shown, x, y, color);
        return fit.cut;
    }

    static String[] glyphArt(String glyph) {
        return GLYPHS.get(glyph);
    }

    public static boolean hasGlyph(String glyph) {
        return glyph != null && GLYPHS.containsKey(glyph);
    }

    public static void outline(int x, int y, int w, int h, int color) {
        if (w <= 0 || h <= 0) {
            return;
        }
        rect(x, y, x + w, y + 1, color);
        rect(x, y + h - 1, x + w, y + h, color);
        rect(x, y, x + 1, y + h, color);
        rect(x + w - 1, y, x + w, y + h, color);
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

    public static void arrow(int x, int centerY, int width, int color) {
        int body = Math.max(4, width - 4);
        rect(x, centerY - 1, x + body, centerY + 1, color);
        for (int row = 0; row < 4; row++) {
            int half = 4 - row;
            rect(x + body + row, centerY - half, x + body + row + 1, centerY + half, color);
        }
    }

    public static void glyph(String glyph, int x, int y, int w, int h, int color) {
        String[] rows = GLYPHS.get(glyph);
        if (rows == null || rows.length == 0) {
            return;
        }
        int startX = x + (w - rows[0].length()) / 2;
        int startY = y + (h - rows.length) / 2;
        for (int row = 0; row < rows.length; row++) {
            String line = rows[row];
            for (int col = 0; col < line.length(); col++) {
                if (line.charAt(col) == '#') {
                    rect(startX + col, startY + row, startX + col + 1, startY + row + 1, color);
                }
            }
        }
    }

    public static int blend(int a, int b, float t) {
        int result = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int ca = a >> shift & 0xff;
            int cb = b >> shift & 0xff;
            result |= (int) (ca + (cb - ca) * t) << shift;
        }
        return result;
    }

    private static int lighten(int color, float amount) {
        int result = color & 0xff000000;
        for (int shift = 0; shift < 24; shift += 8) {
            int c = color >> shift & 0xff;
            result |= Math.min(255, (int) (c + (255 - c) * amount)) << shift;
        }
        return result;
    }
}
