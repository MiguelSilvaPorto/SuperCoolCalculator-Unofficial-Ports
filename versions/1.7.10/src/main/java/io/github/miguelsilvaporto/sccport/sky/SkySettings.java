package io.github.miguelsilvaporto.sccport.sky;

/** Immutable client sky settings: on/off, brightness in percent and the allowed dimension ids. */
public final class SkySettings {

    public static final boolean DEFAULT_ENABLED = true;
    public static final int DEFAULT_BRIGHTNESS_PERCENT = 100;
    private static final int[] DEFAULT_DIMENSIONS = { 0 };

    private final boolean enabled;
    private final int brightnessPercent;
    private final int[] dimensions;

    public SkySettings(boolean enabled, int brightnessPercent, int[] dimensions) {
        this.enabled = enabled;
        this.brightnessPercent = Math.max(0, Math.min(100, brightnessPercent));
        this.dimensions = dimensions == null ? new int[0] : dimensions.clone();
    }

    public static SkySettings defaults() {
        return new SkySettings(DEFAULT_ENABLED, DEFAULT_BRIGHTNESS_PERCENT, DEFAULT_DIMENSIONS);
    }

    public boolean isEnabled() {
        return enabled;
    }

    public int brightnessPercent() {
        return brightnessPercent;
    }

    public float brightnessFactor() {
        return brightnessPercent / 100.0F;
    }

    public int[] dimensions() {
        return dimensions.clone();
    }

    public boolean isDimensionAllowed(int dimensionId) {
        for (int dimension : dimensions) {
            if (dimension == dimensionId) {
                return true;
            }
        }
        return false;
    }

    /** True when the handler should be installed for the dimension (brightness 0 still draws vanilla only). */
    public boolean isEnabledFor(int dimensionId) {
        return enabled && isDimensionAllowed(dimensionId);
    }
}
