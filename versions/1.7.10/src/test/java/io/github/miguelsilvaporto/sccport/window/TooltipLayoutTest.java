package io.github.miguelsilvaporto.sccport.window;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

class TooltipLayoutTest {

    private static final class Font implements TextFit.Width {

        @Override
        public int of(String text) {
            if (text == null) {
                return 0;
            }
            int width = 0;
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                if (c == '\u00a7' && i + 1 < text.length()) {
                    i++;
                    continue;
                }
                width += c == ' ' ? 4 : 6;
            }
            return width;
        }
    }

    private static void inside(TooltipLayout.Placement place, int width, int height) {
        assertTrue(place.backgroundLeft >= 0, "tooltip past left edge: " + place.backgroundLeft);
        assertTrue(place.backgroundTop >= 0, "tooltip past top edge: " + place.backgroundTop);
        assertTrue(place.backgroundRight <= width, "tooltip past right edge: " + place.backgroundRight);
        assertTrue(place.backgroundBottom <= height, "tooltip past bottom edge: " + place.backgroundBottom);
    }

    @Test
    void placementStaysInsideAtEveryCornerAndWrapsLongLines() {
        Font font = new Font();
        List<String> lines = Arrays.asList(
            "\u00a77" + "The network continues into chunks that are not loaded right now. "
                + "Machines and storage there are missing from upgrades, autocrafting and the item list "
                + "until those chunks are loaded again.",
            "\u00a77short line");
        int[][] screens = { { 854, 480 }, { 320, 240 } };
        for (int[] screen : screens) {
            int maxWidth = TooltipLayout.maxLineWidth(screen[0]);
            int[][] mouse = { { 0, 0 }, { screen[0] - 1, 0 }, { 0, screen[1] - 1 }, { screen[0] - 1, screen[1] - 1 },
                { screen[0] / 2, screen[1] / 2 } };
            for (int[] at : mouse) {
                TooltipLayout.Placement place = TooltipLayout.place(lines, screen[0], screen[1], at[0], at[1], font);
                inside(place, screen[0], screen[1]);
                assertFalse(place.lines.isEmpty(), "tooltip has no lines");
                for (String line : place.lines) {
                    assertTrue(
                        font.of(line) <= maxWidth,
                        "line wider than tooltip: " + font.of(line) + " > " + maxWidth);
                }
            }
        }
    }

    @Test
    void wrappingKeepsFormattingAndAllText() {
        Font font = new Font();
        List<String> wrapped = TooltipLayout.wrap(
            Collections.singletonList("\u00a77" + "one two three four five six seven eight nine ten eleven twelve"),
            40,
            font);
        assertTrue(wrapped.size() > 1, "long line was not wrapped");
        StringBuilder joined = new StringBuilder();
        for (String line : wrapped) {
            assertTrue(line.startsWith("\u00a77"), "colour code lost on wrapped line: " + line);
            joined.append(line.replace("\u00a77", ""))
                .append(' ');
        }
        assertTrue(
            joined.toString()
                .contains("twelve"),
            "text was dropped: " + joined);
    }
}
