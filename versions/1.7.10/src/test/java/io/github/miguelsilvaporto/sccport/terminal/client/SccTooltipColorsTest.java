package io.github.miguelsilvaporto.sccport.terminal.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SccTooltipColorsTest {

    @Test
    void coloursAreTheExactOriginalArgbValues() {
        assertEquals(-200009180, SccTooltipColors.BG_TOP);
        assertEquals(-200601834, SccTooltipColors.BG_BOTTOM);
        assertEquals(-1067464200, SccTooltipColors.BORDER_TOP);
        assertEquals(-2144124838, SccTooltipColors.BORDER_BOTTOM);
        assertEquals(0x5FC9F8, SccTooltipColors.BORDER_TOP & 0xFFFFFF);
        assertEquals(0x33405A, SccTooltipColors.BORDER_BOTTOM & 0xFFFFFF);
    }
}
