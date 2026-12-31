/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pure geometry of the job list window, so the width test can measure it without a game.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.jobs;

import java.util.ArrayList;
import java.util.List;

/** Panel size and button rectangles of JobsPanel, measured by the layout test. */
public final class JobsPanelLayout {

    public static final int MIN_W = 300;
    public static final int MAX_W = 430;
    public static final int MIN_H = 210;
    public static final int MAX_H = 320;
    public static final int TOP = 40;
    public static final int BOTTOM = 26;
    public static final int ROW_H = 38;
    public static final int NOTE_H = 24;
    public static final int ROW_BTN = 12;

    public interface Text {

        String text(String key, Object... args);
    }

    public static final class Button {

        public final String id;
        public final String label;
        public final String icon;
        public final String tip;
        public final int x;
        public final int y;
        public final int width;
        public final int height;

        Button(String id, String label, String icon, String tip, int x, int y, int width, int height) {
            this.id = id;
            this.label = label;
            this.icon = icon;
            this.tip = tip;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }
    }

    private JobsPanelLayout() {}

    public static int panelWidth(int screenWidth) {
        return Math.max(Math.min(MIN_W, screenWidth - 8), Math.min(MAX_W, screenWidth - 40));
    }

    public static int panelHeight(int screenHeight) {
        return Math.max(Math.min(MIN_H, screenHeight - 8), Math.min(MAX_H, screenHeight - 30));
    }

    /** Buttons of the open list or detail page. */
    public static List<Button> buttons(Text text, int x, int y, int w, int h, boolean onStop, boolean detail,
        boolean paused, int sortIndex, boolean sound) {
        List<Button> result = new ArrayList<Button>();
        String[] sorts = { "scc.gui.jobs.sort.new", "scc.gui.jobs.sort.old", "scc.gui.jobs.sort.state" };
        int bottom = y + h - 22;
        if (onStop) {
            result.add(
                new Button(
                    "stop",
                    text.text("scc.gui.jobs.stop"),
                    "stop",
                    text.text("scc.gui.crafting_terminal.stop.tip"),
                    x + 8,
                    bottom,
                    130,
                    16));
        }
        result.add(
            new Button(
                "sound",
                text.text("scc.gui.jobs.sound"),
                "sound",
                text.text("scc.gui.jobs.sound.tip"),
                x + (onStop ? 144 : 8),
                bottom,
                60,
                16));
        result.add(
            new Button("close", text.text("scc.gui.report.close"), "close", null, x + w - 78, bottom, 70, 16));
        if (!detail) {
            result.add(
                new Button(
                    "sort",
                    text.text(sorts[Math.max(0, Math.min(sorts.length - 1, sortIndex))]),
                    "sort_name",
                    text.text("scc.gui.jobs.sort.tip"),
                    x + 8,
                    y + 19,
                    136,
                    14));
            result.add(
                new Button(
                    "filter",
                    text.text("scc.gui.jobs.filter"),
                    "clock",
                    text.text("scc.gui.jobs.filter.tip"),
                    x + 148,
                    y + 19,
                    136,
                    14));
        } else {
            result.add(
                new Button(
                    "back",
                    text.text("scc.gui.jobs.back"),
                    "arrow_left",
                    text.text("scc.gui.jobs.back.tip"),
                    x + 8,
                    y + 19,
                    70,
                    14));
            result.add(
                new Button(
                    "pause",
                    text.text(paused ? "scc.gui.jobs.resume" : "scc.gui.jobs.pause"),
                    paused ? "play" : "clock",
                    text.text(paused ? "scc.gui.jobs.resume.tip" : "scc.gui.jobs.pause.tip"),
                    x + w - 178,
                    y + 19,
                    88,
                    14));
            result.add(
                new Button(
                    "cancel",
                    text.text("scc.gui.jobs.cancel"),
                    "close",
                    text.text("scc.gui.jobs.cancel.tip"),
                    x + w - 84,
                    y + 19,
                    76,
                    14));
        }
        return result;
    }
}
