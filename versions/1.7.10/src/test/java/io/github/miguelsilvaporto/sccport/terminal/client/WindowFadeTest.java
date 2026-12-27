package io.github.miguelsilvaporto.sccport.terminal.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class WindowFadeTest {

    @Test
    void timingAndBandCountMatchTheOriginal() {
        assertEquals(160L, WindowFade.TIME_MS);
        assertEquals(8, WindowFade.BANDS);
        assertEquals(80L, WindowFade.SWEEP_DELAY_MS);
        assertEquals(420L, WindowFade.SWEEP_MS);
        assertEquals(235, WindowFade.bandAlpha(0, 0L));
        assertEquals(235, WindowFade.bandAlpha(7, 0L));
        assertEquals(0, WindowFade.bandAlpha(0, 160L));
        assertEquals(0, WindowFade.bandAlpha(0, -1L));
        assertTrue(WindowFade.bandAlpha(0, 80L) > WindowFade.bandAlpha(4, 80L));
        assertTrue(WindowFade.bandAlpha(0, 79L) > WindowFade.bandAlpha(0, 81L));
        assertEquals(0, WindowFade.bandAlpha(8, 0L));
    }

    @Test
    void sweepStartsAt80msAndLasts420msWithAColourAlphaPeak() {
        assertFalse(WindowFade.isSweepActive(79L));
        assertTrue(WindowFade.isSweepActive(80L));
        assertTrue(WindowFade.isSweepActive(499L));
        assertFalse(WindowFade.isSweepActive(500L));
        assertEquals(25, WindowFade.sweepWidth(100));
        assertEquals(12, WindowFade.sweepWidth(20));
        assertEquals(-25, WindowFade.sweepStart(100, 80L));
        assertEquals(100, WindowFade.sweepStart(100, 500L));
        assertEquals(0, WindowFade.sweepAlpha(0, 100, 79L));
        assertTrue(WindowFade.sweepAlpha(24, 100, 80L) > WindowFade.sweepAlpha(1, 100, 80L));
        assertTrue(WindowFade.sweepAlpha(12, 100, 80L) > WindowFade.sweepAlpha(12, 100, 290L));
        assertEquals(0, WindowFade.sweepAlpha(25, 100, 100L));
    }
}
