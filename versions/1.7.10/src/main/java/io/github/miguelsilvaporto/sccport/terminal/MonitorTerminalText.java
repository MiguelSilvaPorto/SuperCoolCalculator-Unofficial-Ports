/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Translation helper for common monitor strings, using the 1.7.10 language files.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.util.StatCollector;

/** Localized monitor texts with a fallback when the language file is not loaded (tests). */
public final class MonitorTerminalText {

    private MonitorTerminalText() {}

    public static String translate(String key, String fallback, Object... args) {
        String pattern;
        try {
            pattern = StatCollector.translateToLocal(key);
        } catch (RuntimeException e) {
            pattern = null;
        } catch (LinkageError e) {
            pattern = null;
        }
        if (pattern == null || pattern.isEmpty() || pattern.equals(key)) {
            pattern = fallback == null ? "" : fallback;
        }
        if (args == null || args.length == 0) {
            return pattern;
        }
        if (pattern.contains("%s")) {
            String result = pattern;
            for (Object arg : args) {
                int index = result.indexOf("%s");
                if (index < 0) {
                    break;
                }
                String value = arg == null ? "" : String.valueOf(arg);
                result = result.substring(0, index) + value + result.substring(index + 2);
            }
            return result.replace("%%", "%");
        }
        try {
            return String.format(pattern, args);
        } catch (RuntimeException e) {
            return pattern;
        }
    }
}
