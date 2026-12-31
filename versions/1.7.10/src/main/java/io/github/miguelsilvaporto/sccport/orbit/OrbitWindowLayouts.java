/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Text geometry of the orbit windows, kept free of Minecraft client classes.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.miguelsilvaporto.sccport.window.TextFit;
import io.github.miguelsilvaporto.sccport.window.TextSource;
import io.github.miguelsilvaporto.sccport.window.WindowLayout;

/** Measurable text layout of the orbit settings window. */
public final class OrbitWindowLayouts {

    public static final int SETTINGS_W = 300;
    public static final int SETTINGS_H = 188;
    public static final int SETTINGS_LABEL_W = 136;
    public static final int SETTINGS_BUTTON_X = 150;
    public static final int SETTINGS_BUTTON_W = 140;
    public static final int SETTINGS_BUTTON_H = 16;
    public static final int SETTINGS_ROW_Y = 31;
    public static final int SETTINGS_ROW_STEP = 22;
    public static final int PEDESTAL_TEXT_W = 124;
    public static final int PEDESTAL_MAX_H = 98;
    public static final float PEDESTAL_MAX_SCALE = 0.75F;
    public static final float PEDESTAL_MIN_SCALE = 0.5F;
    public static final float PEDESTAL_LINE_HEIGHT = 10.5F;

    private static final String[] SETTINGS_TITLES = { "scc.settings.orbitHideFromOthers", "scc.settings.orbitOwn",
        "scc.settings.orbitStyle", "scc.settings.orbitSize", "scc.settings.orbitTrail", "scc.settings.littleStarGlow" };

    private OrbitWindowLayouts() {}

    /** Settings screen: title, section and the six label/button rows. */
    public static WindowLayout settings(TextFit.Width metrics, TextSource text) {
        WindowLayout layout = new WindowLayout("OrbitSettings", SETTINGS_W, SETTINGS_H, metrics);
        layout.label(text.text("scc.settings.title"), 8, 4, SETTINGS_W - 16, true);
        layout.label(text.text("scc.settings.section.display"), 10, 20, SETTINGS_W - 20, true);
        String[] values = { text.text("scc.settings.on"), text.text("scc.settings.orbitOwn.third"),
            text.text("scc.settings.orbitStyle.classic"), text.text("scc.settings.orbitSize.normal"),
            text.text("scc.settings.off"), text.text("scc.settings.on") };
        for (int row = 0; row < SETTINGS_TITLES.length; row++) {
            int y = SETTINGS_ROW_Y + row * SETTINGS_ROW_STEP;
            layout.lines(text.text(SETTINGS_TITLES[row]), 10, y + 4, SETTINGS_LABEL_W, 2);
            layout.button("row" + row, values[row], SETTINGS_BUTTON_X, y, SETTINGS_BUTTON_W, SETTINGS_BUTTON_H);
        }
        return layout;
    }

    public static Title rowTitle(TextFit.Width metrics, String text) {
        TextFit.Wrapped wrapped = TextFit.wrap(text, SETTINGS_LABEL_W, 2, metrics);
        if (!wrapped.cut) {
            return new Title(text, wrapped.lines, 1.0F, false);
        }
        float scale = 0.75F;
        TextFit.Wrapped scaled = TextFit.wrap(
            text,
            Math.max(1, (int) Math.floor(SETTINGS_LABEL_W / scale)),
            2,
            metrics);
        return new Title(text, scaled.lines, scale, scaled.cut);
    }

    /** Row title wrapped to at most two lines; long titles shrink to three quarters. */
    public static final class Title {

        public final String full;
        public final java.util.List<String> lines;
        public final float scale;
        public final boolean cut;

        Title(String full, java.util.List<String> lines, float scale, boolean cut) {
            this.full = full == null ? "" : full;
            this.lines = java.util.Collections.unmodifiableList(lines);
            this.scale = scale;
            this.cut = cut;
        }
    }

    public static String[] settingsTitleKeys() {
        return SETTINGS_TITLES.clone();
    }

    /** Pick the lines and scale so the pedestal text stays above the inventory slots. */
    public static Pedestal pedestal(TextFit.Width metrics, List<String> rawLines) {
        List<String> lines = new ArrayList<String>(rawLines == null ? Collections.<String>emptyList() : rawLines);
        if (lines.size() > 1 && pedestalHeight(metrics, lines, 0.6F) > PEDESTAL_MAX_H) {
            lines.remove(lines.size() - 1);
        }
        while (lines.size() > 1 && pedestalHeight(metrics, lines, PEDESTAL_MIN_SCALE) > PEDESTAL_MAX_H) {
            lines.remove(lines.size() - 1);
        }
        float scale = PEDESTAL_MAX_SCALE;
        while (scale > PEDESTAL_MIN_SCALE + 0.001F && pedestalHeight(metrics, lines, scale) > PEDESTAL_MAX_H) {
            scale = Math.max(PEDESTAL_MIN_SCALE, scale - 0.05F);
        }
        scale = Math.max(PEDESTAL_MIN_SCALE, scale);
        return new Pedestal(lines, scale, pedestalHeight(metrics, lines, scale));
    }

    public static float pedestalHeight(TextFit.Width metrics, List<String> lines, float scale) {
        int wrapWidth = Math.max(1, (int) Math.floor(PEDESTAL_TEXT_W / scale));
        float height = 0.0F;
        for (String line : lines) {
            height += TextFit.wrap(line, wrapWidth, 64, metrics).lines.size() * PEDESTAL_LINE_HEIGHT * scale + 2.0F;
        }
        return height;
    }

    /** Wraps one pedestal line, carrying the active colour code over to continuation lines. */
    public static List<String> wrapPedestalLine(String line, int wrapWidth, TextFit.Width metrics) {
        List<String> wrapped = TextFit.wrap(line, wrapWidth, 64, metrics).lines;
        List<String> styled = new ArrayList<String>(wrapped.size());
        String active = "";
        for (String part : wrapped) {
            styled.add(active + part);
            active = colourAfter(active, part);
        }
        return styled;
    }

    private static String colourAfter(String active, String part) {
        String colour = active;
        for (int i = 0; i + 1 < part.length(); i++) {
            if (part.charAt(i) != '\u00a7') {
                continue;
            }
            char code = Character.toLowerCase(part.charAt(i + 1));
            if (code == 'r') {
                colour = "";
            } else if ((code >= '0' && code <= '9') || (code >= 'a' && code <= 'f')) {
                colour = "\u00a7" + code;
            }
            i++;
        }
        return colour;
    }

    /** Retained lines and scale of the pedestal effect column. */
    public static final class Pedestal {

        public final List<String> lines;
        public final float scale;
        public final float height;

        Pedestal(List<String> lines, float scale, float height) {
            this.lines = Collections.unmodifiableList(new ArrayList<String>(lines));
            this.scale = scale;
            this.height = height;
        }
    }
}
