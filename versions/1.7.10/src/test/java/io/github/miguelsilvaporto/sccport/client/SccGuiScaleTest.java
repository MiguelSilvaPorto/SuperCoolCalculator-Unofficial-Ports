package io.github.miguelsilvaporto.sccport.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SccGuiScaleTest {

    @Test
    void smallerScaleFitsTallConnectorWindowAt854x480() {
        assertEquals(2, SccGuiScale.maxFor(854, 480));
        assertEquals(1, SccGuiScale.fittingFor(854, 480, 176, 270, 2));
        assertEquals(1, SccGuiScale.wantedFor(854, 480, 176, 270, 2));
        assertTrue(480 / 2 < 270, "the original window is cut off at gui scale 2");
        assertTrue(480 / 1 >= 270, "the fitted window fits at gui scale 1");
    }

    @Test
    void keepsScaleWhenWindowFits() {
        assertEquals(0, SccGuiScale.wantedFor(854, 480, 176, 240, 2));
        assertEquals(0, SccGuiScale.wantedFor(1920, 1080, 176, 270, 4));
        assertEquals(4, SccGuiScale.fittingFor(1920, 1080, 176, 270, 4));
    }

    @Test
    void neverGoesBelowOneOrAboveTheDisplay() {
        assertEquals(1, SccGuiScale.maxFor(320, 240));
        assertEquals(1, SccGuiScale.fittingFor(320, 240, 1000, 1000, 1));
        assertEquals(1, SccGuiScale.wantedFor(854, 480, 176, 270, 4));
        assertEquals(2, SccGuiScale.maxFor(854, 480));
        assertEquals(0, SccGuiScale.wantedFor(854, 480, 176, 270, 1));
    }
}
