/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), client/ClassicDesign.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tools.client.design;

import java.util.Arrays;

/** The look of the first versions: gold parts become blue-grey frames or icons. */
final class ClassicDesign {

    private static final int[][] TONES = { { 790293, 922393 }, { 2239032, 2436665 }, { 2897479, 3225413 },
        { 1777705, 1778734 }, { 6122890, 4014672 }, { 11123670, 5923701 }, { 7241628, 4014672 }, { 1316896, 922393 },
        { 526862, 461582 }, { 988188, 922393 }, { 2042422, 1252131 } };
    private static final int[][] TRIM = { { 0, 461582 }, { 550, 461582 }, { 800, 922393 }, { 900, 1975859 },
        { 1000, 3818064 } };
    private static final int[][] ICON = { { 0, 4014672 }, { 500, 9082280 }, { 1000, 13160668 } };
    private static final int[][] GLASS = { { 0, 461582 }, { 1000, 1778734 } };
    private static final int[] GLASS_TONES = { 526862, 988188, 2042422, 2761236, 2498576 };
    private static final int[] BASIC = { 16762414, 12087820, 16775382, 14655518, 16768898, 13208106, 16773304,
        11767580 };
    private static final int[] BASIC_GLASS = { 2761236, 2498576 };
    private static final String[] KEEP = { "red_dwarf", "yellow_star", "blue_giant", "neutron_star", "singularity",
        "_fill", "_active", "_lit", "star_forge", "stellar_" };
    private static final String TRIM_ONLY = "calculator_controller_top";

    private ClassicDesign() {}

    /** Null when the texture looks the same. */
    static int[] recolor(int[] from, int width, String name) {
        boolean all = true;
        for (String keep : KEEP) {
            all &= !name.contains(keep);
        }
        all |= name.contains(TRIM_ONLY);
        int[] to = from.clone();
        int height = from.length / width;
        boolean[] seen = new boolean[from.length];
        int[] open = new int[from.length];
        int[] group = new int[from.length];
        for (int start = 0; start < from.length; start++) {
            if (seen[start] || !gold(from[start], all)) {
                continue;
            }
            int waiting = 0;
            int size = 0;
            boolean onGlass = false;
            open[waiting++] = start;
            seen[start] = true;
            while (waiting > 0) {
                int at = open[--waiting];
                group[size++] = at;
                int x = at % width;
                int y = at / width;
                for (int side = 0; side < 4; side++) {
                    int nextX = x + (side == 0 ? 1 : side == 1 ? -1 : 0);
                    int nextY = y + (side == 2 ? 1 : side == 3 ? -1 : 0);
                    if (nextX < 0 || nextX >= width || nextY < 0 || nextY >= height || nextY / width != y / width) {
                        continue;
                    }
                    int next = nextY * width + nextX;
                    if (from[next] >>> 24 == 0) {
                        continue;
                    }
                    onGlass |= contains(GLASS_TONES, from[next] & 0xFFFFFF);
                    if (!seen[next] && gold(from[next], all)) {
                        seen[next] = true;
                        open[waiting++] = next;
                    }
                }
            }
            for (int i = 0; i < size; i++) {
                int colour = from[group[i]];
                to[group[i]] = colour & 0xFF000000 | ramp(onGlass ? ICON : TRIM, luminance(colour));
            }
        }
        for (int i = 0; i < from.length; i++) {
            int colour = from[i] & 0xFFFFFF;
            if (from[i] >>> 24 == 0) {
                continue;
            }
            int tone = tone(colour);
            if (tone >= 0) {
                to[i] = from[i] & 0xFF000000 | tone;
            } else if (warmGlass(colour, all)) {
                to[i] = from[i] & 0xFF000000 | ramp(GLASS, Math.min(1000, brightest(colour) * 1000 / 77));
            }
        }
        return Arrays.equals(from, to) ? null : to;
    }

    private static int brightest(int colour) {
        return Math.max(colour >> 16 & 255, Math.max(colour >> 8 & 255, colour & 255));
    }

    private static boolean gold(int colour, boolean all) {
        if (colour >>> 24 == 0) {
            return false;
        }
        if (!all) {
            return contains(BASIC, colour & 0xFFFFFF);
        }
        int red = colour >> 16 & 255;
        int green = colour >> 8 & 255;
        int blue = colour & 255;
        int most = brightest(colour);
        int least = Math.min(red, Math.min(green, blue));
        if (most < 77 || red <= blue + 12 || (most - least) * 100 < most * 12) {
            return false;
        }
        float hue = hue(red, green, blue);
        return hue >= 0.07F && hue <= 0.16F;
    }

    private static boolean warmGlass(int colour, boolean all) {
        if (!all) {
            return contains(BASIC_GLASS, colour);
        }
        int red = colour >> 16 & 255;
        int blue = colour & 255;
        if (brightest(colour) >= 77 || red <= blue + 6) {
            return false;
        }
        float hue = hue(red, colour >> 8 & 255, blue);
        return hue >= 0.05F && hue <= 0.17F;
    }

    private static int tone(int colour) {
        for (int[] tone : TONES) {
            if (tone[0] == colour) {
                return tone[1];
            }
        }
        return -1;
    }

    private static float hue(int red, int green, int blue) {
        int most = Math.max(red, Math.max(green, blue));
        int least = Math.min(red, Math.min(green, blue));
        if (most == least) {
            return 0.0F;
        }
        float span = most - least;
        float hue = most == red ? (green - blue) / span % 6.0F
            : most == green ? (blue - red) / span + 2.0F : (red - green) / span + 4.0F;
        hue /= 6.0F;
        return hue < 0.0F ? hue + 1.0F : hue;
    }

    private static boolean contains(int[] colours, int colour) {
        for (int each : colours) {
            if (each == colour) {
                return true;
            }
        }
        return false;
    }

    private static int luminance(int colour) {
        return (int) Math.round(
            (0.2126D * (colour >> 16 & 255) + 0.7152D * (colour >> 8 & 255) + 0.0722D * (colour & 255)) / 255.0D
                * 1000.0D);
    }

    private static int ramp(int[][] steps, int at) {
        for (int i = 1; i < steps.length; i++) {
            if (at <= steps[i][0]) {
                int from = steps[i - 1][0];
                int to = steps[i][0];
                return DesignPalette
                    .lerp(steps[i - 1][1], steps[i][1], to > from ? (double) (at - from) / (to - from) : 0.0D);
            }
        }
        return steps[steps.length - 1][1];
    }
}
