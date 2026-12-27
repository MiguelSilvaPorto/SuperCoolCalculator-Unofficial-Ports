/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pure layout of the Transfer Calculator window, filters and side configuration.
 */
package io.github.miguelsilvaporto.sccport.transfer;

import io.github.miguelsilvaporto.sccport.window.TextFit;
import io.github.miguelsilvaporto.sccport.window.TextSource;
import io.github.miguelsilvaporto.sccport.window.WindowLayout;

/** Testable text and button geometry of the Transfer Calculator window. */
public final class TransferCalculatorLayout {

    public static final int WIDTH = 176;
    public static final int HEIGHT = 230;
    public static final int TITLE_X = 8;
    public static final int TITLE_Y = 4;
    public static final int STAGE_X = 7;
    public static final int STAGE_Y = 18;
    public static final int STAGE_W = 162;
    public static final int STAGE_H = 36;
    public static final int SIDE_TAB_Y = 56;
    public static final int SIDE_Y = 72;
    public static final int SIDE_CELL = 18;
    public static final int FILTER_Y = 73;
    public static final int STATUS_Y = 129;

    private TransferCalculatorLayout() {}

    /** Regular filter page. */
    public static WindowLayout filters(TextFit.Width metrics, TextSource text, String languageCode, String badge,
        String statusKey) {
        WindowLayout layout = new WindowLayout("TransferCalculator", WIDTH, HEIGHT, metrics);
        chrome(layout, metrics, text, badge);
        layout.centered(text.text("scc.gui.transfer.rate", "32", "40"), 8, STAGE_Y + STAGE_H - 10, WIDTH - 16, true);
        layout.button("import", text.text("scc.gui.transfer.list.import"), 8, SIDE_TAB_Y, 79, 14);
        layout.button("export", text.text("scc.gui.transfer.list.export"), 89, SIDE_TAB_Y, 79, 14);
        String status = statusKey == null || statusKey.isEmpty() ? "" : text.text(statusKey);
        layout.label(status, 19, STATUS_Y + 3, WIDTH - 27, true);
        return layout;
    }

    /** Side configuration page with its tabs, side cells and action buttons. */
    public static WindowLayout sides(TextFit.Width metrics, TextSource text, String badge, boolean manual) {
        WindowLayout layout = new WindowLayout("TransferCalculatorSides", WIDTH, HEIGHT, metrics);
        chrome(layout, metrics, text, badge);
        layout.centered(text.text("scc.gui.transfer.rate", "32", "40"), 8, STAGE_Y + STAGE_H - 10, WIDTH - 16, true);
        for (int kind = 0; kind < 2; kind++) {
            layout
                .button("side-tab-" + kind, text.text("scc.gui.sides.tab." + kind), 8 + kind * 54, SIDE_TAB_Y, 52, 14);
        }
        int[][] cells = { { 76, 72 }, { 76, 112 }, { 28, 72 }, { 28, 112 }, { 8, 92 }, { 48, 92 } };
        String[] sides = { "scc.side.up", "scc.side.down", "scc.side.north", "scc.side.south", "scc.side.west",
            "scc.side.east" };
        for (int i = 0; i < cells.length; i++) {
            String letter = text.text(sides[i])
                .substring(0, 1);
            layout.button("side-" + i, letter, cells[i][0], cells[i][1], SIDE_CELL, SIDE_CELL);
        }
        layout.button("all", "", 102, SIDE_Y + SIDE_CELL + 3, 16, 16);
        layout.button("none", "", 120, SIDE_Y + SIDE_CELL + 3, 16, 16);
        layout.button("reset", "", 138, SIDE_Y + SIDE_CELL + 3, 16, 16);
        layout.label(
            text.text(manual ? "scc.gui.sides.res.manual" : "scc.gui.sides.res.auto"),
            102,
            SIDE_Y + 6,
            WIDTH - 102 - 6,
            true);
        layout.label(text.text("scc.gui.transfer.sides.legend"), 8, SIDE_Y + 54 + 8, WIDTH - 16, true);
        return layout;
    }

    private static void chrome(WindowLayout layout, TextFit.Width metrics, TextSource text, String badge) {
        int badgeWidth = badge == null || badge.isEmpty() ? 0 : metrics.of(badge);
        int titleMax = Math.max(0, WIDTH - TITLE_X * 2 - (badgeWidth == 0 ? 0 : badgeWidth + 6));
        layout.label(text.text("scc.gui.transfer.title"), TITLE_X, TITLE_Y, titleMax, true);
        if (badgeWidth > 0) {
            layout.label(badge, WIDTH - 8 - badgeWidth, TITLE_Y, badgeWidth, true);
        }
    }
}
