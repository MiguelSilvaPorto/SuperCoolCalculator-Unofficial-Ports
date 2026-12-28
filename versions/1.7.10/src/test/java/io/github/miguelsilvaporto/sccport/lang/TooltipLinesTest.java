package io.github.miguelsilvaporto.sccport.lang;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class TooltipLinesTest {

    @Test
    void shortLinesStayUnchanged() {
        List<String> tooltip = new ArrayList<String>();
        TooltipLines.add(tooltip, "\u00a77Short line");
        assertEquals(1, tooltip.size());
        assertEquals("\u00a77Short line", tooltip.get(0));
    }

    @Test
    void longTextWrapsAtReadableWidthAndKeepsFormatting() {
        List<String> tooltip = new ArrayList<String>();
        String text = "\u00a77In a Network Antenna: no range limit and works across dimensions. "
            + "In a Wireless Transmitter: no range limit within its own dimension. +96 FE/t.";
        TooltipLines.add(tooltip, text);
        assertTrue(tooltip.size() > 1, "long tooltip must wrap: " + tooltip);
        for (String line : tooltip) {
            assertTrue(TooltipLines.visibleWidth(line) <= TooltipLines.WIDTH, "too wide: " + line);
            assertTrue(line.startsWith("\u00a77"), "color code must be carried to every wrapped line: " + line);
        }
        String joined = "";
        for (String line : tooltip) {
            joined += line.replace("\u00a77", "") + " ";
        }
        assertTrue(
            joined.replaceAll("\\s+", " ")
                .trim()
                .equals(text.replace("\u00a77", "")),
            "wrapping must not drop or duplicate words: " + joined);
        assertFalse(
            tooltip.get(0)
                .contains("\n"));
    }

    @Test
    void anOverlongWordIsHardBroken() {
        List<String> tooltip = new ArrayList<String>();
        StringBuilder word = new StringBuilder();
        for (int i = 0; i < 60; i++) {
            word.append('x');
        }
        TooltipLines.add(tooltip, word.toString());
        assertTrue(tooltip.size() >= 2);
        for (String line : tooltip) {
            assertTrue(TooltipLines.visibleWidth(line) <= TooltipLines.WIDTH, "too wide: " + line);
        }
        StringBuilder joined = new StringBuilder();
        for (String line : tooltip) {
            joined.append(line);
        }
        assertEquals(word.toString(), joined.toString());
    }
}
