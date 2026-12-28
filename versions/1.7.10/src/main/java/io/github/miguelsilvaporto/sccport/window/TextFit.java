/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Shared text fitting rules: shrink no lower than 0.75, wrap to two lines, and only
 * then cut with the full text kept for a tooltip.
 */
package io.github.miguelsilvaporto.sccport.window;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Pure text fitting used by every window; tests supply the font widths as a table. */
public final class TextFit {

    public static final float MIN_SCALE = 0.75F;

    /** Gives the pixel width of a text in the window's font. */
    public interface Width {

        int of(String text);
    }

    /** Result of fitting one text into a box. */
    public static final class Fit {

        public final String full;
        public final String shown;
        public final float scale;
        public final boolean cut;

        public Fit(String full, String shown, float scale, boolean cut) {
            this.full = full == null ? "" : full;
            this.shown = shown == null ? "" : shown;
            this.scale = scale;
            this.cut = cut;
        }

        public int width(Width metrics) {
            return (int) Math.ceil(metrics.of(shown) * scale);
        }

        public int height(int baseHeight) {
            return (int) Math.ceil(baseHeight * scale);
        }
    }

    /** Lines produced by wrapping; {@code cut} means not everything fitted. */
    public static final class Wrapped {

        public final String full;
        public final List<String> lines;
        public final boolean cut;

        Wrapped(String full, List<String> lines, boolean cut) {
            this.full = full == null ? "" : full;
            this.lines = Collections.unmodifiableList(lines);
            this.cut = cut;
        }
    }

    private TextFit() {}

    /** Fits a single line, shrinking down to three quarters and then clipping with a dot. */
    public static Fit single(String text, int maxWidth, Width metrics) {
        return single(text, maxWidth, metrics, true);
    }

    /** Fits a single line; {@code allowScale} false only clips. */
    public static Fit single(String text, int maxWidth, Width metrics, boolean allowScale) {
        String full = text == null ? "" : text;
        int limit = Math.max(0, maxWidth);
        int raw = metrics.of(full);
        if (raw <= limit || full.isEmpty()) {
            return new Fit(full, full, 1.0F, false);
        }
        float scale = allowScale ? Math.max(MIN_SCALE, (float) limit / raw) : 1.0F;
        int allowed = (int) Math.floor(limit / scale);
        if (metrics.of(full) <= allowed && scale > MIN_SCALE) {
            return new Fit(full, full, scale, false);
        }
        String clipped = clip(full, Math.max(0, allowed), metrics).shown;
        return new Fit(full, clipped, scale, clipped.length() < full.length());
    }

    /** The first text that fits unshrunk, otherwise the last one. */
    public static String firstFitting(String[] texts, int maxWidth, Width metrics) {
        for (String text : texts) {
            if (metrics.of(text) <= maxWidth) {
                return text;
            }
        }
        return texts[texts.length - 1];
    }

    /** Cuts a single line to the width with a trailing dot, without changing the font size. */
    public static Fit clip(String text, int maxWidth, Width metrics) {
        String full = text == null ? "" : text;
        int limit = Math.max(0, maxWidth);
        if (metrics.of(full) <= limit) {
            return new Fit(full, full, 1.0F, false);
        }
        int dot = metrics.of(".");
        String trimmed = trimToWidth(full, Math.max(0, limit - dot), metrics);
        String shown = trimmed.length() > 0 || dot <= limit ? trimmed + "." : "";
        return new Fit(full, shown, 1.0F, shown.length() < full.length());
    }

    /** Wraps into at most {@code maxLines} lines; sets {@code cut} when more text remains. */
    public static Wrapped wrap(String text, int maxWidth, int maxLines, Width metrics) {
        String full = text == null ? "" : text;
        int limit = Math.max(1, maxWidth);
        int lineCount = Math.max(1, maxLines);
        List<String> lines = new ArrayList<String>();
        if (full.isEmpty()) {
            lines.add("");
            return new Wrapped(full, lines, false);
        }
        String rest = full;
        boolean cut = false;
        while (!rest.isEmpty()) {
            if (lines.size() >= lineCount) {
                cut = true;
                break;
            }
            boolean last = lines.size() == lineCount - 1;
            int space = lastBreak(rest, limit, metrics);
            if (space <= 0) {
                String word = firstWord(rest);
                if (metrics.of(word) <= limit) {
                    space = word.length();
                } else {
                    String part = trimToWidth(rest, limit, metrics);
                    space = Math.max(1, part.length());
                }
            }
            String line = rest.substring(0, space)
                .trim();
            lines.add(line);
            rest = rest.substring(space)
                .trim();
            if (last && !rest.isEmpty()) {
                String more = ".";
                String shown = trimToWidth(line, Math.max(0, limit - metrics.of(more)), metrics) + more;
                lines.set(lines.size() - 1, shown);
                cut = true;
                break;
            }
        }
        return new Wrapped(full, lines, cut);
    }

    /** Trims the end of a text so its rendered width is at most {@code maxWidth}. */
    public static String trimToWidth(String text, int maxWidth, Width metrics) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        int limit = Math.max(0, maxWidth);
        if (metrics.of(text) <= limit) {
            return text;
        }
        StringBuilder out = new StringBuilder();
        int used = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\u00a7' && i + 1 < text.length()) {
                out.append(c)
                    .append(text.charAt(i + 1));
                i++;
                continue;
            }
            int width = metrics.of(String.valueOf(c));
            if (used + width > limit) {
                break;
            }
            out.append(c);
            used += width;
        }
        return out.toString();
    }

    private static int lastBreak(String text, int maxWidth, Width metrics) {
        String trimmed = trimToWidth(text, maxWidth, metrics);
        if (trimmed.length() >= text.length()) {
            return text.length();
        }
        for (int i = trimmed.length() - 1; i > 0; i--) {
            if (Character.isWhitespace(trimmed.charAt(i))) {
                return i;
            }
        }
        return trimmed.length();
    }

    private static String firstWord(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (Character.isWhitespace(text.charAt(i))) {
                return text.substring(0, i);
            }
        }
        return text;
    }
}
