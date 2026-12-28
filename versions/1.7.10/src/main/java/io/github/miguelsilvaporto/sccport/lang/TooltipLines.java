/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Wraps long item tooltip lines at a readable width. 1.7.10 only wraps a tooltip line at the
 * screen edge, so sentences from the language files used to stretch across the whole window.
 */
package io.github.miguelsilvaporto.sccport.lang;

import java.util.List;

/** Fixed-width tooltip line wrapping that keeps {@code §} formatting codes on every line. */
public final class TooltipLines {

    /** Visible characters per tooltip line (formatting codes do not count). */
    public static final int WIDTH = 45;

    private TooltipLines() {}

    /** Appends {@code text}, split into readable lines with formatting preserved. */
    public static void add(List<String> tooltip, String text) {
        add(tooltip, text, WIDTH);
    }

    /** Same with an explicit visible width. */
    public static void add(List<String> tooltip, String text, int width) {
        if (tooltip == null || text == null) {
            return;
        }
        int limit = Math.max(1, width);
        String[] explicit = text.split("\r?\n", -1);
        Style carried = new Style();
        for (String part : explicit) {
            if (part.isEmpty()) {
                tooltip.add("");
                continue;
            }
            carried = wrapPart(tooltip, part, limit, carried);
        }
    }

    /** Visible width of a string, ignoring {@code §x} formatting pairs. */
    public static int visibleWidth(String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        int width = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\u00a7' && i + 1 < text.length()) {
                i++;
                continue;
            }
            width++;
        }
        return width;
    }

    private static Style wrapPart(List<String> out, String text, int limit, Style start) {
        Style style = start.copy();
        StringBuilder line = new StringBuilder();
        appendPrefix(line, style);
        int visible = 0;
        int nonSpace = 0;
        int lastBreakIndex = -1;
        int lastBreakNonSpace = 0;
        Style lastBreakStyle = null;
        StringBuilder pendingCodes = new StringBuilder();
        boolean emitted = false;

        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\u00a7' && i + 1 < text.length()) {
                char code = text.charAt(i + 1);
                pendingCodes.append(c)
                    .append(code);
                style.apply(code);
                i++;
                continue;
            }
            if (c == '\r') {
                continue;
            }
            if (Character.isWhitespace(c)) {
                if (pendingCodes.length() > 0) {
                    line.append(pendingCodes);
                    pendingCodes.setLength(0);
                }
                line.append(c);
                visible++;
                if (c != '\n') {
                    lastBreakIndex = line.length();
                    lastBreakNonSpace = nonSpace;
                    lastBreakStyle = style.copy();
                }
                continue;
            }

            while (visible >= limit) {
                if (lastBreakIndex >= 0 && lastBreakNonSpace > 0) {
                    String head = trimTrailingWhitespace(line.substring(0, lastBreakIndex));
                    String tail = line.substring(lastBreakIndex);
                    out.add(head);
                    emitted = true;
                    line = new StringBuilder();
                    Style atBreak = lastBreakStyle == null ? style.copy() : lastBreakStyle.copy();
                    appendPrefix(line, atBreak);
                    line.append(tail);
                    visible = visibleWidth(tail);
                    nonSpace = countNonSpace(tail);
                    lastBreakIndex = -1;
                    lastBreakNonSpace = 0;
                    lastBreakStyle = null;
                } else {
                    String finished = trimTrailingWhitespace(line.toString());
                    if (finished.length() > 0) {
                        out.add(finished);
                        emitted = true;
                    }
                    pendingCodes.setLength(0);
                    line = new StringBuilder();
                    appendPrefix(line, style);
                    visible = 0;
                    nonSpace = 0;
                    lastBreakIndex = -1;
                    lastBreakNonSpace = 0;
                    lastBreakStyle = null;
                }
            }

            if (pendingCodes.length() > 0) {
                line.append(pendingCodes);
                pendingCodes.setLength(0);
            }
            line.append(c);
            visible++;
            nonSpace++;
        }

        String finished = trimTrailingWhitespace(line.toString());
        if (finished.length() > 0 || !emitted) {
            out.add(finished);
        }
        return style;
    }

    private static void appendPrefix(StringBuilder line, Style style) {
        if (style.color != '\0') {
            line.append('\u00a7')
                .append(style.color);
        }
        if (style.bold) {
            line.append("\u00a7l");
        }
        if (style.italic) {
            line.append("\u00a7o");
        }
        if (style.underline) {
            line.append("\u00a7n");
        }
        if (style.strike) {
            line.append("\u00a7m");
        }
        if (style.obfuscated) {
            line.append("\u00a7k");
        }
    }

    private static int countNonSpace(String text) {
        int count = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\u00a7' && i + 1 < text.length()) {
                i++;
                continue;
            }
            if (!Character.isWhitespace(c)) {
                count++;
            }
        }
        return count;
    }

    private static String trimTrailingWhitespace(String text) {
        int end = text.length();
        while (end > 0 && Character.isWhitespace(text.charAt(end - 1))) {
            end--;
        }
        return text.substring(0, end);
    }

    private static final class Style {

        char color;
        boolean bold;
        boolean italic;
        boolean underline;
        boolean strike;
        boolean obfuscated;

        Style copy() {
            Style copy = new Style();
            copy.color = color;
            copy.bold = bold;
            copy.italic = italic;
            copy.underline = underline;
            copy.strike = strike;
            copy.obfuscated = obfuscated;
            return copy;
        }

        void apply(char raw) {
            char code = Character.toLowerCase(raw);
            if (code >= '0' && code <= '9' || code >= 'a' && code <= 'f') {
                color = code;
                bold = false;
                italic = false;
                underline = false;
                strike = false;
                obfuscated = false;
                return;
            }
            switch (code) {
                case 'l':
                    bold = true;
                    break;
                case 'o':
                    italic = true;
                    break;
                case 'n':
                    underline = true;
                    break;
                case 'm':
                    strike = true;
                    break;
                case 'k':
                    obfuscated = true;
                    break;
                case 'r':
                    color = '\0';
                    bold = false;
                    italic = false;
                    underline = false;
                    strike = false;
                    obfuscated = false;
                    break;
                default:
                    break;
            }
        }
    }
}
