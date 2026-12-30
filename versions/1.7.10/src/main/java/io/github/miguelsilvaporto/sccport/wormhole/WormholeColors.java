/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Portal colours adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/WormholeColors.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole;

/** The ten portal colours and their HSV shift rules, copied from the original. */
public final class WormholeColors {

    public static final String[] NAMES = { "classic", "violet", "blue", "cyan", "green", "gold", "orange", "red",
        "pink", "white" };
    private static final int[] HUES = { 0, 275, 222, 186, 130, 44, 24, 356, 318, -1 };
    public static final int COUNT = NAMES.length;
    public static final float TUNNEL_REF = 228.0F;
    public static final float CRACK_REF = 270.0F;

    private WormholeColors() {}

    public static int clamp(int value) {
        return value >= 0 && value < COUNT ? value : 0;
    }

    public static int shift(int rgb, float refHue, int color) {
        int index = clamp(color);
        if (index == 0) {
            return rgb;
        }
        float red = (rgb >> 16 & 0xFF) / 255.0F;
        float green = (rgb >> 8 & 0xFF) / 255.0F;
        float blue = (rgb & 0xFF) / 255.0F;
        float max = Math.max(red, Math.max(green, blue));
        float min = Math.min(red, Math.min(green, blue));
        float value = max;
        float delta = max - min;
        float saturation = max <= 0.0F ? 0.0F : delta / max;
        if (saturation < 0.04F) {
            return rgb;
        }
        float hue;
        if (max == red) {
            hue = (green - blue) / delta % 6.0F;
        } else if (max == green) {
            hue = (blue - red) / delta + 2.0F;
        } else {
            hue = (red - green) / delta + 4.0F;
        }
        hue *= 60.0F;
        if (hue < 0.0F) {
            hue += 360.0F;
        }
        float offset = (hue - refHue + 540.0F) % 360.0F - 180.0F;
        int target = HUES[index];
        float nextHue;
        float nextSaturation;
        if (target < 0) {
            nextHue = 230.0F + offset * 0.5F;
            nextSaturation = saturation * 0.12F;
        } else {
            nextHue = target + offset * 0.5F;
            nextSaturation = saturation;
        }
        nextHue = (nextHue % 360.0F + 360.0F) % 360.0F;
        return hsv(nextHue, nextSaturation, value);
    }

    private static int hsv(float hue, float saturation, float value) {
        float chroma = value * saturation;
        float second = chroma * (1.0F - Math.abs(hue / 60.0F % 2.0F - 1.0F));
        float match = value - chroma;
        int sector = (int) (hue / 60.0F) % 6;
        float r;
        float g;
        float b;
        switch (sector) {
            case 0:
                r = chroma;
                g = second;
                b = 0.0F;
                break;
            case 1:
                r = second;
                g = chroma;
                b = 0.0F;
                break;
            case 2:
                r = 0.0F;
                g = chroma;
                b = second;
                break;
            case 3:
                r = 0.0F;
                g = second;
                b = chroma;
                break;
            case 4:
                r = second;
                g = 0.0F;
                b = chroma;
                break;
            default:
                r = chroma;
                g = 0.0F;
                b = second;
        }
        int red = Math.round((r + match) * 255.0F);
        int green = Math.round((g + match) * 255.0F);
        int blue = Math.round((b + match) * 255.0F);
        return red << 16 | green << 8 | blue;
    }

    public static int swatch(int color) {
        return clamp(color) == 0 ? 5209087 : shift(4156415, TUNNEL_REF, color);
    }
}
