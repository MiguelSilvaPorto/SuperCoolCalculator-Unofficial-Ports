/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Localization helper with an English fallback for texts loaded by {@link CradleLang}.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

import net.minecraft.util.StatCollector;

/** Localization helper of the cradle window, tooltips and chat messages. */
public final class CradleText {

    private CradleText() {}

    public static String tr(String key, String fallback) {
        try {
            String translated = StatCollector.translateToLocal(key);
            if (translated != null && !translated.isEmpty() && !translated.equals(key)) {
                return translated;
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
