/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Number formatting follows the language chosen in the game, as the other game texts do.
 */
package io.github.miguelsilvaporto.sccport.window;

import java.util.Locale;

/** Pure grouped number formatting for a Minecraft language code such as {@code pt_BR}. */
public final class WindowNumbers {

    private WindowNumbers() {}

    public static Locale localeFor(String languageCode) {
        String code = languageCode == null ? ""
            : languageCode.replace('-', '_')
                .trim();
        if (code.isEmpty()) {
            return Locale.ROOT;
        }
        String[] parts = code.split("_");
        if (parts.length >= 2 && !parts[0].isEmpty() && !parts[1].isEmpty()) {
            return new Locale(parts[0], parts[1]);
        }
        return parts[0].isEmpty() ? Locale.ROOT : new Locale(parts[0]);
    }

    public static String grouped(long value, String languageCode) {
        return String.format(localeFor(languageCode), "%,d", Long.valueOf(value));
    }

    public static String decimal(long hundredths, String languageCode) {
        return String.format(localeFor(languageCode), "%.2f", hundredths / 100.0D);
    }
}
