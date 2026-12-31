/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Text fitting of the Planetarium window, kept free of Minecraft client classes.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import io.github.miguelsilvaporto.sccport.window.TextFit;

/** Fitting rules of the Planetarium texts. */
public final class PlanetariumLayout {

    public static final int W = 256;
    public static final int H = 214;
    public static final int LIST_X = 6;
    public static final int LIST_Y = 32;
    public static final int LIST_W = 112;
    public static final int ROW_H = 22;
    public static final int VISIBLE = 7;
    public static final int RIGHT_X = 124;
    public static final int RIGHT_Y = 32;
    public static final int RIGHT_W = 126;
    public static final int EMPTY_W = LIST_W - 6;
    public static final int SUMMARY_W = W - 12;
    public static final int LIST_NAME_W = LIST_W - 27;
    public static final int ROLE_TOP = 109;
    public static final int ROLE_STEP = 10;
    public static final int ROLE_BOTTOM = 168;

    private PlanetariumLayout() {}

    public static TextFit.Fit summary(TextFit.Width metrics, String text) {
        return TextFit.single(text, SUMMARY_W, metrics, true);
    }

    public static TextFit.Wrapped empty(TextFit.Width metrics, String text) {
        return TextFit.wrap(text, EMPTY_W, 8, metrics);
    }

    public static TextFit.Fit listName(TextFit.Width metrics, String text) {
        return TextFit.single(text, LIST_NAME_W, metrics, true);
    }

    public static TextFit.Fit itemName(TextFit.Width metrics, String text) {
        return TextFit.single(text, RIGHT_W, metrics, true);
    }

    public static TextFit.Fit info(TextFit.Width metrics, String text) {
        return TextFit.single(text, RIGHT_W, metrics, true);
    }

    public static TextFit.Fit roleTitle(TextFit.Width metrics, String text) {
        return TextFit.single(text, RIGHT_W - 14, metrics, true);
    }

    public static TextFit.Wrapped noSwitch(TextFit.Width metrics, String text) {
        return TextFit.wrap(text, RIGHT_W - 8, 8, metrics);
    }

    public static TextFit.Fit stars(TextFit.Width metrics, String text) {
        return TextFit.single(text, W - 12, metrics, true);
    }

    public static int roleY(int index) {
        return ROLE_TOP + index * ROLE_STEP;
    }
}
