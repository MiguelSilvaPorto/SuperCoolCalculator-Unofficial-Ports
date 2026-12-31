/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Text fitting of the Sky Sensor window, kept free of Minecraft client classes.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import io.github.miguelsilvaporto.sccport.window.TextFit;

/** Fitting rules of the Sky Sensor texts. */
public final class SkySensorLayout {

    public static final int W = 236;
    public static final int H = 206;
    public static final int TEXT_Y = 148;
    public static final int LEFT = 8;
    public static final int ROW_LABEL_W = 44;
    public static final int DESC_W = W - 16;
    public static final int NOW_W = W - 16;
    public static final int OUTPUT_W = W - 26;
    public static final int CENTRED_LEFT = 70;
    public static final int CENTRED_W = W - 94;

    private SkySensorLayout() {}

    public static TextFit.Fit rowLabel(TextFit.Width metrics, String text) {
        return TextFit.single(text, ROW_LABEL_W, metrics, true);
    }

    public static TextFit.Fit centred(TextFit.Width metrics, String text) {
        return TextFit.single(text, CENTRED_W - 4, metrics, true);
    }

    public static Description description(TextFit.Width metrics, String text) {
        TextFit.Wrapped wrapped = TextFit.wrap(text, DESC_W, 2, metrics);
        if (!wrapped.cut) {
            return new Description(wrapped.lines, 1.0F, false);
        }
        float scale = 0.75F;
        TextFit.Wrapped scaled = TextFit.wrap(text, Math.max(1, (int) Math.floor(DESC_W / scale)), 2, metrics);
        return new Description(scaled.lines, scale, scaled.cut);
    }

    /** Wrapped description lines and the scale they are drawn with. */
    public static final class Description {

        public final java.util.List<String> lines;
        public final float scale;
        public final boolean cut;

        Description(java.util.List<String> lines, float scale, boolean cut) {
            this.lines = java.util.Collections.unmodifiableList(lines);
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

    public static TextFit.Fit now(TextFit.Width metrics, String text) {
        return TextFit.single(text, NOW_W, metrics, true);
    }

    public static TextFit.Fit output(TextFit.Width metrics, String text) {
        return TextFit.single(text, OUTPUT_W, metrics, true);
    }

    public static TextFit.Fit noSky(TextFit.Width metrics, String text) {
        return TextFit.single(text, W - 16, metrics, true);
    }
}
