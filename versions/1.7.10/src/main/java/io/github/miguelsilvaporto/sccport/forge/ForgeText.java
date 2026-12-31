package io.github.miguelsilvaporto.sccport.forge;

import net.minecraft.util.StatCollector;

import io.github.miguelsilvaporto.sccport.lang.TextFormat;

/** Localization helper with an English fallback for texts loaded by {@link ForgeLang}. */
public final class ForgeText {

    private ForgeText() {}

    public static String tr(String key, String fallback) {
        try {
            String translated = StatCollector.translateToLocal(key);
            if (translated != null && !translated.isEmpty() && !translated.equals(key)) {
                return TextFormat.unescapedPercent(translated);
            }
        } catch (Throwable ignored) {
            // fall back
        }
        return fallback;
    }

    public static String trf(String key, String fallback, Object... args) {
        try {
            String translated = StatCollector.translateToLocalFormatted(key, args);
            if (translated != null && !translated.isEmpty() && !translated.equals(key)) {
                return translated;
            }
        } catch (Throwable ignored) {
            // fall back
        }
        try {
            return String.format(fallback, args);
        } catch (Throwable ignored) {
            return fallback;
        }
    }
}
