/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Helper for texts that are read without formatting.
 */
package io.github.miguelsilvaporto.sccport.lang;

/**
 * Text helpers shared by the port. Language files escape literal percent signs as {@code %%}
 * so every text can be passed through the game's formatter; callers that only translate a text
 * without arguments use this helper to show the literal sign again.
 */
public final class TextFormat {

    private TextFormat() {}

    public static String unescapedPercent(String text) {
        if (text == null || text.indexOf("%%") < 0) {
            return text;
        }
        return text.replace("%%", "%");
    }
}
