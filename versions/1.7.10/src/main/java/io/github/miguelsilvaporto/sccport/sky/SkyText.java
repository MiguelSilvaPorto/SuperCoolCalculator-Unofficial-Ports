package io.github.miguelsilvaporto.sccport.sky;

import net.minecraft.util.StatCollector;

/** Small translation helper for keys loaded from assets/scc_sky/lang/. */
public final class SkyText {

    private SkyText() {}

    public static String tr(String key, String fallback) {
        String value = StatCollector.translateToLocal(key);
        return value == null || value.equals(key) ? fallback : value;
    }

    public static String trf(String key, String fallback, Object... args) {
        String value = StatCollector.translateToLocalFormatted(key, args);
        return value == null || value.equals(key) ? fallback : value;
    }
}
