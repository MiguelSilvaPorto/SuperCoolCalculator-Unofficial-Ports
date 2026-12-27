/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pure layout of the Controller upgrade confirmation dialog.
 */
package io.github.miguelsilvaporto.sccport.controller;

import java.util.List;

import io.github.miguelsilvaporto.sccport.window.TextFit;
import io.github.miguelsilvaporto.sccport.window.TextSource;
import io.github.miguelsilvaporto.sccport.window.WindowLayout;

/** Testable geometry of the upgrade confirmation dialog. */
public final class ControllerConfirmLayout {

    public static final int WIDTH = 230;
    public static final int DETAIL_X = 8;
    public static final int DETAIL_Y = 31;
    public static final int DETAIL_LINE = 9;
    public static final int DETAIL_MAX_LINES = 5;
    public static final int ROW_TOP = 46;
    public static final int ROW_HEIGHT = 24;

    private ControllerConfirmLayout() {}

    public static TextFit.Wrapped wrapDetail(TextFit.Width metrics, String detail, int dialogWidth) {
        return TextFit.wrap(detail, Math.max(20, dialogWidth - 16), DETAIL_MAX_LINES, metrics);
    }

    public static int dialogHeight(TextFit.Width metrics, String detail, int rows) {
        List<String> lines = wrapDetail(metrics, detail, WIDTH).lines;
        return ROW_TOP + Math.max(0, lines.size() - 1) * DETAIL_LINE + Math.max(1, rows) * ROW_HEIGHT + 28;
    }

    public static WindowLayout build(TextFit.Width metrics, TextSource text, String detail, int rows) {
        int height = dialogHeight(metrics, detail, rows);
        WindowLayout layout = new WindowLayout("ControllerUpgradeConfirm", WIDTH, height, metrics);
        layout.label(
            text.text("scc.gui.upgrade.confirm.title", text.text("scc.tier.yellow_star")),
            6,
            4,
            WIDTH - 12,
            true);
        layout.label(text.text("scc.gui.upgrade.confirm.max", "12", "20"), 8, 18, WIDTH - 16, true);
        TextFit.Wrapped wrapped = wrapDetail(metrics, detail, WIDTH);
        layout.lines(detail, DETAIL_X, DETAIL_Y, WIDTH - 16, DETAIL_MAX_LINES);
        int rowY = ROW_TOP + Math.max(0, wrapped.lines.size() - 1) * DETAIL_LINE;
        for (int i = 0; i < Math.min(Math.max(1, rows), 4); i++) {
            layout.label(
                text.text("tile.calculation_crafter.name") + " " + (i + 1),
                30,
                rowY + 3 + i * ROW_HEIGHT,
                WIDTH - 38,
                true);
            layout.label(
                text.text("scc.gui.upgrade.confirm.missing", "100", "10"),
                30,
                rowY + 13 + i * ROW_HEIGHT,
                WIDTH - 38,
                true);
        }
        int by = height - 22;
        layout.button("start", text.text("scc.gui.upgrade.confirm.start"), 8, by, 84, 16);
        layout.button("cancel", text.text("scc.gui.upgrade.confirm.cancel"), 96, by, 60, 16);
        layout.button("priority", text.text("scc.gui.upgrade.priority.button"), 160, by, 62, 16);
        return layout;
    }
}
