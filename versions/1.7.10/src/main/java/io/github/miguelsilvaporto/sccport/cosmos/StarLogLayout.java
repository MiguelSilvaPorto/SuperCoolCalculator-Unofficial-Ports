/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Text fitting of the Star Logbook window, kept free of Minecraft client classes so the widths
 * can be measured in both languages.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.Collections;
import java.util.List;

import io.github.miguelsilvaporto.sccport.window.TextFit;

/** Fitting rules of the Star Logbook texts. */
public final class StarLogLayout {

    public static final int PANEL_W = 300;
    public static final int PANEL_H = 280;
    public static final int LIST_W = PANEL_W - 12;
    public static final int LIST_H = PANEL_H - 48 - 24 - 2;
    public static final int TEXT_X = 28;
    public static final int HINT_W = LIST_W - 8 - TEXT_X - 4;
    public static final int NAME_W = LIST_W - 8 - TEXT_X - 8;
    public static final int HINT_LINES = 2;
    public static final float HINT_MIN_SCALE = 0.75F;

    private StarLogLayout() {}

    public static TextFit.Fit title(TextFit.Width metrics, String title, String count) {
        int max = Math.max(40, PANEL_W - 8 - 8 - metrics.of(count) - 4);
        return TextFit.single(title, max, metrics, true);
    }

    public static TextFit.Fit count(TextFit.Width metrics, String count) {
        return TextFit.single(count, PANEL_W - 16, metrics, true);
    }

    public static TextFit.Fit tab(TextFit.Width metrics, String label) {
        return TextFit.single(label, Math.max(20, (PANEL_W - 20) / 2 - 4), metrics, true);
    }

    public static TextFit.Fit footer(TextFit.Width metrics, String label) {
        return TextFit.single(label, PANEL_W - 104, metrics, true);
    }

    public static TextFit.Fit rowName(TextFit.Width metrics, String name, String dayText) {
        int max = dayText == null || dayText.isEmpty() ? NAME_W : Math.max(30, NAME_W - metrics.of(dayText));
        return TextFit.single(name, max, metrics, true);
    }

    public static Hint rowHint(TextFit.Width metrics, String hint) {
        String full = hint == null ? "" : hint;
        TextFit.Wrapped oneLine = TextFit.wrap(full, HINT_W, 1, metrics);
        if (!oneLine.cut) {
            return new Hint(full, oneLine.lines, 1.0F, false);
        }
        int wrapWidth = Math.max(1, (int) Math.floor(HINT_W / HINT_MIN_SCALE));
        TextFit.Wrapped wrapped = TextFit.wrap(full, wrapWidth, HINT_LINES, metrics);
        return new Hint(full, wrapped.lines, HINT_MIN_SCALE, wrapped.cut);
    }

    public static TextFit.Fit statName(TextFit.Width metrics, String name, String value) {
        int max = Math.max(24, NAME_W - metrics.of(value));
        return TextFit.single(name, max, metrics, true);
    }

    public static TextFit.Fit statValue(TextFit.Width metrics, String value) {
        return TextFit.single(value, 120, metrics, true);
    }

    /** Lines of one milestone hint and the scale they are drawn with. */
    public static final class Hint {

        public final String full;
        public final List<String> lines;
        public final float scale;
        public final boolean cut;

        Hint(String full, List<String> lines, float scale, boolean cut) {
            this.full = full == null ? "" : full;
            this.lines = Collections.unmodifiableList(lines);
            this.scale = scale;
            this.cut = cut;
        }

        public int drawnWidth(TextFit.Width metrics) {
            int widest = 0;
            for (String line : lines) {
                widest = Math.max(widest, metrics.of(line));
            }
            return (int) Math.ceil(widest * scale);
        }
    }
}
