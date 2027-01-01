/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), client/SccDesigns.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tools.client.design;

import java.util.HashMap;
import java.util.Map;

import io.github.miguelsilvaporto.sccport.tools.BrushDesigns;

/** The ten colours of the light textures and what each design makes of them. */
final class DesignPalette {

    static final String CLASSIC = "classic";
    static final String LIGHT = "light";
    private static final int[] KEYS = { 5200491, 12898011, 13818597, 10792895, 16120060, 8227488, 9149365, 15791354,
        8359074, 14542062 };

    private DesignPalette() {}

    static int[] palette(int base, int edge) {
        int white = 0xFFFFFF;
        return new int[] { edge, base, lerp(base, white, 0.22D), lerp(base, edge, 0.38D), lerp(base, white, 0.75D),
            lerp(base, edge, 0.62D), lerp(base, edge, 0.45D), lerp(base, white, 0.85D), lerp(base, edge, 0.55D),
            lerp(base, white, 0.35D) };
    }

    static void recolor(int[] pixels, String design) {
        if (LIGHT.equals(design)) {
            return;
        }
        int[] colours = BrushDesigns.swatch(design);
        int[] palette = palette(colours[0], colours[1]);
        Map<Integer, Integer> becomes = new HashMap<Integer, Integer>();
        for (int i = 0; i < KEYS.length; i++) {
            becomes.put(KEYS[i], palette[i]);
        }
        for (int i = 0; i < pixels.length; i++) {
            Integer colour = becomes.get(pixels[i] & 0xFFFFFF);
            if (colour != null) {
                pixels[i] = pixels[i] & 0xFF000000 | colour;
            }
        }
    }

    static int lerp(int from, int to, double part) {
        int red = (int) Math.round((from >> 16 & 255) + ((to >> 16 & 255) - (from >> 16 & 255)) * part);
        int green = (int) Math.round((from >> 8 & 255) + ((to >> 8 & 255) - (from >> 8 & 255)) * part);
        int blue = (int) Math.round((from & 255) + ((to & 255) - (from & 255)) * part);
        return red << 16 | green << 8 | blue;
    }
}
