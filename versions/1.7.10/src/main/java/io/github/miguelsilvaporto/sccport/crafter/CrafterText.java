package io.github.miguelsilvaporto.sccport.crafter;

import java.util.Locale;

import net.minecraft.util.StatCollector;

/** Translation helper shared by the crafter screens and tooltips. */
public final class CrafterText {

    private CrafterText() {}

    public static String tr(String key, String fallback) {
        String value;
        try {
            value = StatCollector.translateToLocal(key);
        } catch (Throwable ignored) {
            return fallback;
        }
        if (value == null || value.equals(key)) {
            return fallback;
        }
        return value;
    }

    public static String trf(String key, String fallback, Object... args) {
        String value;
        try {
            value = StatCollector.translateToLocalFormatted(key, args);
        } catch (Throwable ignored) {
            value = null;
        }
        if (value == null || value.equals(key)) {
            value = fallback;
            if (args != null && args.length > 0) {
                try {
                    return String.format(Locale.ROOT, fallback, args);
                } catch (RuntimeException ignored) {
                    return fallback;
                }
            }
        }
        return value;
    }
}
