/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pure tooltip wrapping and placement, kept inside the screen in both languages.
 */
package io.github.miguelsilvaporto.sccport.window;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Wraps tooltip lines and places the box inside the screen. */
public final class TooltipLayout {

    public static final int LINE_HEIGHT = 10;
    public static final int BORDER_X = 3;
    public static final int BORDER_Y = 4;

    public static final class Placement {

        public final List<String> lines;
        public final int left;
        public final int top;
        public final int width;
        public final int height;
        public final int backgroundLeft;
        public final int backgroundTop;
        public final int backgroundRight;
        public final int backgroundBottom;

        Placement(List<String> lines, int left, int top, int width, int height) {
            this.lines = Collections.unmodifiableList(new ArrayList<String>(lines));
            this.left = left;
            this.top = top;
            this.width = width;
            this.height = height;
            this.backgroundLeft = left - BORDER_X;
            this.backgroundTop = top - BORDER_Y;
            this.backgroundRight = left + width + BORDER_X;
            this.backgroundBottom = top + height + BORDER_Y;
        }
    }

    private TooltipLayout() {}

    public static int maxLineWidth(int screenWidth) {
        return Math.max(120, Math.min(200, screenWidth / 2 - 16));
    }

    /** Wraps every input line to {@code maxWidth} without dropping any character. */
    public static List<String> wrap(List<String> rawLines, int maxWidth, TextFit.Width metrics) {
        List<String> result = new ArrayList<String>();
        if (rawLines == null) {
            return result;
        }
        int limit = Math.max(1, maxWidth);
        for (String line : rawLines) {
            if (line == null) {
                continue;
            }
            wrapLine(line, limit, metrics, result);
        }
        return result;
    }

    private static void wrapLine(String line, int limit, TextFit.Width metrics, List<String> out) {
        String rest = line;
        String style = "";
        while (!rest.isEmpty() && metrics.of(rest) > limit) {
            int cut = -1;
            int lastSpace = -1;
            for (int i = 0; i < rest.length(); i++) {
                char c = rest.charAt(i);
                if (c == '\u00a7' && i + 1 < rest.length()) {
                    i++;
                    continue;
                }
                if (c == ' ') {
                    lastSpace = i;
                }
                if (metrics.of(rest.substring(0, i + 1)) > limit) {
                    break;
                }
                cut = i + 1;
            }
            if (cut <= 0) {
                cut = 1;
                if (rest.charAt(0) == '\u00a7' && rest.length() > 1) {
                    cut = 2;
                }
            } else if (lastSpace > 0 && lastSpace < cut) {
                cut = lastSpace;
            }
            if (cut < rest.length() && rest.charAt(cut) == '\u00a7') {
                // Never split a formatting code from its escape character.
                if (cut > 1) {
                    cut--;
                }
            }
            String piece = rest.substring(0, cut)
                .trim();
            String nextStyle = styleAfter(piece, style);
            if (!piece.isEmpty()) {
                out.add(style + piece);
            }
            rest = rest.substring(cut)
                .trim();
            style = nextStyle;
        }
        if (!rest.isEmpty()) {
            out.add(style + rest);
        }
    }

    private static String styleAfter(String text, String before) {
        String style = before;
        for (int i = 0; i + 1 < text.length(); i++) {
            if (text.charAt(i) == '\u00a7') {
                char code = Character.toLowerCase(text.charAt(i + 1));
                if ("0123456789abcdef".indexOf(code) >= 0) {
                    style = "\u00a7" + text.charAt(i + 1);
                } else if (code == 'r') {
                    style = "";
                } else if ("klmno".indexOf(code) >= 0) {
                    if (style.length() >= 2 && style.charAt(style.length() - 2) == '\u00a7'
                        && style.charAt(style.length() - 1) == text.charAt(i + 1)) {
                        continue;
                    }
                    style = style + "\u00a7" + text.charAt(i + 1);
                }
                i++;
            }
        }
        return style;
    }

    /** Wraps and places a tooltip for the given mouse position at the screen size. */
    public static Placement place(List<String> rawLines, int screenWidth, int screenHeight, int mouseX, int mouseY,
        TextFit.Width metrics) {
        List<String> lines = wrap(rawLines, maxLineWidth(screenWidth), metrics);
        if (lines.isEmpty()) {
            lines = Collections.singletonList("");
        }
        int width = 0;
        for (String line : lines) {
            width = Math.max(width, metrics.of(line));
        }
        int height = lines.size() * LINE_HEIGHT;
        int left = mouseX + 12;
        int top = mouseY - 12;
        if (left + width + BORDER_X > screenWidth) {
            left = mouseX - width - 12;
        }
        if (left < BORDER_X) {
            left = BORDER_X;
        }
        int maxLeft = Math.max(BORDER_X, screenWidth - width - BORDER_X);
        if (left > maxLeft) {
            left = maxLeft;
        }
        if (top + height + BORDER_Y > screenHeight) {
            top = screenHeight - height - BORDER_Y;
        }
        if (top < BORDER_Y) {
            top = BORDER_Y;
        }
        return new Placement(lines, left, top, width, height);
    }
}
