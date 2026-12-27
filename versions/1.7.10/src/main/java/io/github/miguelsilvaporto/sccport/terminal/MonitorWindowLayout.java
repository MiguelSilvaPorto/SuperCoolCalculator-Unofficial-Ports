/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pure layout of the Calculator Monitor window.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import io.github.miguelsilvaporto.sccport.window.TextFit;
import io.github.miguelsilvaporto.sccport.window.TextSource;
import io.github.miguelsilvaporto.sccport.window.WindowLayout;

/** Testable text and button geometry of the Calculator Monitor window. */
public final class MonitorWindowLayout {

    public static final int WIDTH = 230;
    public static final int HEIGHT = 250;
    public static final int LIST_Y = 30;
    public static final int ROW_H = 18;
    public static final int ROWS = 9;
    public static final int LIST_H = 162;
    public static final int REPORT_X = WIDTH - 104;
    public static final int REPORT_Y = HEIGHT - 20;
    public static final int REPORT_W = 96;
    public static final int REPORT_H = 16;

    private MonitorWindowLayout() {}

    public static WindowLayout build(TextFit.Width metrics, TextSource text, String rowName) {
        WindowLayout layout = new WindowLayout("CalculatorMonitor", WIDTH, HEIGHT, metrics);
        layout.label(text.text("scc.gui.monitor.title"), 8, 4, WIDTH - 16, true);
        layout.label(text.text("scc.gui.monitor.summary", "3", "1"), 18, 18, WIDTH - 26, true);
        for (int i = 0; i < ROWS; i++) {
            int y = LIST_Y + i * ROW_H + 5;
            layout.label(rowName, 32, y, 116, true);
            layout.label("100%", WIDTH - 14 - 24, y, 24, true);
        }
        layout.label(text.text("scc.gui.monitor.clean"), 10, LIST_Y + LIST_H + 9, WIDTH - 20, true);
        layout.button(
            "report",
            text.text("scc.gui.monitor.report"),
            REPORT_X,
            REPORT_Y,
            REPORT_W,
            REPORT_H,
            REPORT_W - 6 - (Math.min(REPORT_H, 16) + 2));
        return layout;
    }
}
