/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Testable geometry of the cost calculator, item picker and analysis windows. Sizes and control
 * positions follow Super Cool Calculator 1.7.3 (MIT, XxRonaldxX) client/screen/CalculatorScreen,
 * ItemPickerScreen and AnalysisScreen; labels are fitted with TextFit.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.calculator;

import io.github.miguelsilvaporto.sccport.window.TextFit;
import io.github.miguelsilvaporto.sccport.window.TextSource;
import io.github.miguelsilvaporto.sccport.window.WindowLayout;
import io.github.miguelsilvaporto.sccport.window.WindowNumbers;

/** Pure layouts of the three calculator windows for width and overlap tests. */
public final class CalculatorLayouts {

    public static final int CALC_W = 480;
    public static final int CALC_H = 320;
    public static final int PICKER_W = 400;
    public static final int PICKER_H = 300;
    public static final int ANALYSIS_W = 360;
    public static final int ANALYSIS_H = 240;
    public static final int ANALYSIS_BAR_Y_FROM_BOTTOM = 46;
    public static final int ANALYSIS_BAR_H = 12;
    public static final int ANALYSIS_BAR_TEXT_Y = 2;
    public static final int ANALYSIS_BAR_TEXT_H = 9;
    /** Windows keep the player's GUI scale; 0 tells SccGuiScale not to force another scale. */
    public static final int PLAYER_GUI_SCALE = 0;
    public static final int ANALYSIS_IDLE = 0;
    public static final int ANALYSIS_RUNNING = 1;
    public static final int ANALYSIS_READY = 2;
    public static final int ANALYSIS_ERROR = 3;

    private CalculatorLayouts() {}

    public static WindowLayout calculator(TextFit.Width metrics, TextSource text, String language, boolean treeMode,
        String itemName, long amount, int maxStack) {
        WindowLayout layout = new WindowLayout("Calculator", CALC_W, CALC_H, metrics);
        WindowLayout.Label title = layout.label(text.text("scc.gui.title"), 28, 9, 200, true);
        String subtitle = text.text("scc.gui.subtitle", WindowNumbers.grouped(amount, language));
        String stacks = CalculatorModel.stacksText(amount, maxStack);
        if (!stacks.isEmpty()) {
            subtitle = subtitle + "  (" + stacks + ")";
        }
        int subtitleX = 28 + title.width + 8;
        layout.label(subtitle, subtitleX, 9, Math.max(20, CALC_W - 8 - subtitleX), true);
        layout.label(String.valueOf(amount), 12, 29, 44, true);

        layout.button("preset:1", "x1", 63, 26, 20, 14);
        layout.button("preset:8", "x8", 85, 26, 20, 14);
        layout.button("preset:64", "x64", 107, 26, 24, 14);
        layout.button("plus", "", 133, 26, 14, 14);
        layout.button("minus", "", 149, 26, 14, 14);
        layout.button("pick", "", 167, 26, 18, 14);

        int right = CALC_W - 8;
        String baseLabel = text.text("scc.gui.mode.base");
        String treeLabel = text.text("scc.gui.mode.tree");
        int[] modeWidths = modeButtonWidths(metrics, baseLabel, treeLabel, right - 189);
        int treeX = right - modeWidths[1];
        layout.button("mode:base", baseLabel, treeX - 2 - modeWidths[0], 26, modeWidths[0], 14);
        layout.button("mode:tree", treeLabel, treeX, 26, modeWidths[1], 14);
        layout.button("back", "", CALC_W - 26, 6, 16, 14);

        layout.button("copy", "", 8, CALC_H - 20, 18, 14);
        layout.button("inventory", "", 28, CALC_H - 20, 18, 14);
        if (treeMode) {
            layout.button("expand", "", 52, CALC_H - 20, 18, 14);
            layout.button("collapse", "", 72, CALC_H - 20, 18, 14);
        }
        layout.button("analysis", "", CALC_W - 8 - 38, CALC_H - 20, 18, 14);
        layout.button("reset", "", CALC_W - 8 - 18, CALC_H - 20, 18, 14);

        if (treeMode) {
            layout.label(text.text("scc.gui.section.tree"), 10, 53, 300, true);
            layout.label("3x " + (itemName == null ? "" : itemName), 24, 72, 150, true);
            layout.label(text.text("scc.gui.baseitem"), 300, 72, 172, true);
        } else {
            layout.label(text.text("scc.gui.section.base", "3"), 10, 53, 300, true);
            layout.label("6x " + (itemName == null ? "" : itemName), 14, 72, 150, true);
            // The inventory column keeps a fixed right-aligned area; test its longest text.
            layout.label(CalculatorInventory.haveText(4000L, 5500L, text, language), 240, 72, 232, true);
        }
        layout.label(text.text("scc.gui.summary", "3", WindowNumbers.grouped(1200L, language), "2"), 8, 279, 464, true);
        layout.label(text.text(treeMode ? "scc.gui.hint" : "scc.gui.hint.base"), 8, 289, 464, true);
        return layout;
    }

    /** Widths of the two mode buttons, each wide enough for its own label at normal size. */
    public static int[] modeButtonWidths(TextFit.Width metrics, String baseLabel, String treeLabel, int available) {
        int base = metrics.of(baseLabel) + 6;
        int tree = metrics.of(treeLabel) + 6;
        int room = Math.max(0, available - 2);
        if (base + tree > room) {
            int total = Math.max(1, base + tree);
            int shrunkBase = Math.max(0, Math.min(base, room * base / total));
            tree = Math.max(0, Math.min(tree, room - shrunkBase));
            base = Math.max(0, room - tree);
        }
        return new int[] { base, tree };
    }

    public static WindowLayout picker(TextFit.Width metrics, TextSource text, String language, int count) {
        WindowLayout layout = new WindowLayout("ItemPicker", PICKER_W, PICKER_H, metrics);
        layout.label(text.text("scc.gui.pick.title"), 8, 9, 200, true);
        layout.label(text.text("scc.gui.pick.search"), 10, 27, 276, true);
        layout.button("craftable", text.text("scc.gui.pick.craftable"), 296, 24, 96, 14);
        layout.label(
            text.text("scc.gui.pick.count", WindowNumbers.grouped(count, language)),
            8,
            PICKER_H - 13,
            384,
            true);
        return layout;
    }

    public static WindowLayout analysis(TextFit.Width metrics, TextSource text, String language, int state) {
        WindowLayout layout = new WindowLayout("Analysis", ANALYSIS_W, ANALYSIS_H, metrics);
        layout.label(text.text("scc.analysis.title"), 8, 9, 300, true);
        if (state == ANALYSIS_READY) {
            layout.label(
                text.text(
                    "scc.analysis.source",
                    text.text("scc.analysis.source.server"),
                    WindowNumbers.grouped(123456L, language)),
                8,
                34,
                344,
                true);
        } else {
            layout.label(text.text("scc.analysis.source.waiting"), 8, 34, 344, true);
        }
        switch (state) {
            case ANALYSIS_RUNNING:
                layout.label(text.text("scc.analysis.state.running"), 8, 45, 344, true);
                layout.label(text.text("scc.analysis.phase.read"), 8, 56, 344, true);
                layout.label(text.text("scc.hud.analysis.count", "1234", "5678"), 8, 67, 344, true);
                break;
            case ANALYSIS_READY:
                layout.label(text.text("scc.analysis.state.ready"), 8, 45, 344, true);
                layout.label(
                    text.text("scc.analysis.stats.port", WindowNumbers.grouped(123456L, language)),
                    8,
                    56,
                    344,
                    true);
                layout.label(text.text("scc.analysis.saved"), 8, 67, 344, true);
                break;
            case ANALYSIS_ERROR:
                layout.label(text.text("scc.analysis.state.failed"), 8, 45, 344, true);
                break;
            case ANALYSIS_IDLE:
            default:
                layout.label(text.text("scc.analysis.state.idle"), 8, 45, 344, true);
                layout.lines(text.text("scc.analysis.explain"), 8, 60, 344, 4);
                break;
        }
        layout.centered("45%", 8, ANALYSIS_H - ANALYSIS_BAR_Y_FROM_BOTTOM + ANALYSIS_BAR_TEXT_Y, 344, true);
        String start = state == ANALYSIS_RUNNING ? text.text("scc.analysis.cancel")
            : state == ANALYSIS_READY ? text.text("scc.analysis.again") : text.text("scc.analysis.start");
        layout.button("start", start, 8, 216, 112, 16, 88);
        layout.button("clear", text.text("scc.analysis.clear"), 124, 216, 112, 16, 88);
        layout.button("close", text.text("scc.analysis.close"), 240, 216, 112, 16, 88);
        return layout;
    }
}
