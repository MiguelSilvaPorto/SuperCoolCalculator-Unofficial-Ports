/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pure geometry of the blueprint import window adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), client/screen/BlueprintScreen.java. No Minecraft client classes are used here.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order.client;

import io.github.miguelsilvaporto.sccport.window.TextFit;
import io.github.miguelsilvaporto.sccport.window.TextSource;
import io.github.miguelsilvaporto.sccport.window.WindowLayout;

/** Geometry and text layout of the blueprint import window. */
public final class BlueprintLayout {

    public static final int PANEL_W_MAX = 460;
    public static final int PANEL_H_MAX = 276;
    public static final int LEFT_W = 150;
    public static final int ROW_H = 18;
    public static final int SRC_ROW = 12;
    /** Space reserved for the Craftable column, enough for "Sem receita" plus a gap. */
    public static final int CRAFT_W = 64;
    /** Space reserved for the Needed column left of the item name, as in the original. */
    public static final int NEEDED_W = 40;

    private BlueprintLayout() {}

    public static int panelWidth(int screenWidth) {
        return Math.max(240, Math.min(screenWidth - 24, PANEL_W_MAX));
    }

    public static int panelHeight(int screenHeight) {
        return Math.max(180, Math.min(screenHeight - 16, PANEL_H_MAX));
    }

    public static int left(int screenWidth, int panelWidth) {
        return (screenWidth - panelWidth) / 2;
    }

    public static int top(int screenHeight, int panelHeight) {
        return (screenHeight - panelHeight) / 2;
    }

    public static int areaBottom(int top, int panelH) {
        return top + panelH - 44;
    }

    public static int srcTop(int top) {
        return top + 48;
    }

    public static int srcRows(int panelH) {
        return Math.max(1, (areaBottom(0, panelH) - srcTop(0)) / SRC_ROW);
    }

    public static int rx(int left) {
        return left + LEFT_W + 12;
    }

    public static int rw(int panelW, int left) {
        return left + panelW - 6 - rx(left);
    }

    public static int rowTop(int top) {
        return top + 48;
    }

    public static int rowCount(int panelH) {
        return Math.max(1, (areaBottom(0, panelH) - 12 - rowTop(0)) / ROW_H);
    }

    public static int colRecipe(int left, int panelW) {
        return rx(left) + rw(panelW, 0) - 4;
    }

    public static int colMissing(int left, int panelW) {
        return colRecipe(left, panelW) - CRAFT_W;
    }

    public static int colHave(int left, int panelW) {
        return colMissing(left, panelW) - 46;
    }

    public static int colNeed(int left, int panelW) {
        return colHave(left, panelW) - 46;
    }

    /** Width left for the item name before the Needed column. */
    public static int nameWidth(int left, int panelW) {
        return Math.max(0, colNeed(left, panelW) - NEEDED_W - rx(left) - 21);
    }

    private static void rightLabel(WindowLayout layout, String value, int right, int y, TextFit.Width metrics) {
        int width = metrics.of(value);
        layout.label(value, right - width, y, width, false);
    }

    public static WindowLayout build(TextFit.Width metrics, TextSource text) {
        return build(metrics, text, PANEL_W_MAX, PANEL_H_MAX);
    }

    public static WindowLayout build(TextFit.Width metrics, TextSource text, int panelW, int panelH) {
        int w = panelW;
        int h = panelH;
        WindowLayout layout = new WindowLayout("Blueprint", w, h, metrics);
        layout.label(text.text("scc.gui.blueprint.title"), 6, 4, Math.max(10, Math.min(140, w - 12)), true);
        layout.label(text.text("scc.gui.blueprint.hint"), 152, 4, Math.max(0, w - 158), true);
        layout.button("paste", text.text("scc.gui.blueprint.paste"), 6, 19, 74, 15, 51);
        layout.button("gadget", text.text("scc.gui.blueprint.gadget"), 82, 19, 74, 15, 51);
        layout.button("folder", text.text("scc.gui.blueprint.folder"), 6, h - 40, 74, 15, 51);
        layout.button("rescan", text.text("scc.gui.blueprint.rescan"), 82, h - 40, 74, 15, 51);
        layout.label(text.text("scc.gui.blueprint.files"), 6, 38, Math.min(140, Math.max(10, w - 12)), true);
        layout.lines(text.text("scc.gui.blueprint.nofiles"), 10, 51, 142, 8);
        int rx = rx(0);
        int rw = rw(w, 0);
        int need = colNeed(0, w);
        int have = colHave(0, w);
        int missing = colMissing(0, w);
        int recipe = colRecipe(0, w);
        layout.label(
            text.text("scc.gui.orderlist.col.item"),
            rx + 2,
            38,
            Math.max(0, Math.min(120, need - rx - 42)),
            true);
        rightLabel(layout, text.text("scc.gui.blueprint.col.need"), need, 38, metrics);
        rightLabel(layout, text.text("scc.gui.blueprint.col.have"), have, 38, metrics);
        rightLabel(layout, text.text("scc.gui.blueprint.col.missing"), missing, 38, metrics);
        rightLabel(layout, text.text("scc.gui.blueprint.col.craft"), recipe, 38, metrics);
        layout.label(
            text.text("scc.gui.blueprint.note.fluids", "12"),
            rx + 2,
            areaBottom(0, h) - 10,
            Math.max(0, rw - 4),
            true);
        layout.label(
            text.text("scc.gui.blueprint.summary", "12", "3", "45"),
            6,
            h - 16,
            Math.max(10, w - 270),
            true);
        layout.button("save", text.text("scc.gui.blueprint.save"), w - 254, h - 20, 90, 15, 67);
        layout.button("order", text.text("scc.gui.blueprint.order"), w - 162, h - 20, 104, 15, 81);
        layout.button("back", text.text("scc.gui.orderlist.back"), w - 56, h - 20, 50, 15, 46);
        return layout;
    }

    /** Layout of the empty blueprint page before a file or list is chosen. */
    public static WindowLayout empty(TextFit.Width metrics, TextSource text) {
        return empty(metrics, text, PANEL_W_MAX, PANEL_H_MAX);
    }

    public static WindowLayout empty(TextFit.Width metrics, TextSource text, int panelW, int panelH) {
        int w = panelW;
        int h = panelH;
        WindowLayout layout = new WindowLayout("BlueprintEmpty", w, h, metrics);
        layout.label(text.text("scc.gui.blueprint.title"), 6, 4, Math.max(10, Math.min(140, w - 12)), true);
        layout.label(text.text("scc.gui.blueprint.hint"), 152, 4, Math.max(0, w - 158), true);
        layout.button("paste", text.text("scc.gui.blueprint.paste"), 6, 19, 74, 15, 51);
        layout.button("gadget", text.text("scc.gui.blueprint.gadget"), 82, 19, 74, 15, 51);
        layout.button("folder", text.text("scc.gui.blueprint.folder"), 6, h - 40, 74, 15, 51);
        layout.button("rescan", text.text("scc.gui.blueprint.rescan"), 82, h - 40, 74, 15, 51);
        layout.label(text.text("scc.gui.blueprint.files"), 6, 38, Math.min(140, Math.max(10, w - 12)), true);
        layout.lines(text.text("scc.gui.blueprint.nofiles"), 10, 51, 142, 8);
        int rx = rx(0);
        int rw = rw(w, 0);
        layout.lines(text.text("scc.gui.blueprint.pick"), rx + 4, 40, Math.max(10, rw - 8), 8);
        layout.button("save", text.text("scc.gui.blueprint.save"), w - 254, h - 20, 90, 15, 67);
        layout.button("order", text.text("scc.gui.blueprint.order"), w - 162, h - 20, 104, 15, 81);
        layout.button("back", text.text("scc.gui.orderlist.back"), w - 56, h - 20, 50, 15, 46);
        return layout;
    }
}
