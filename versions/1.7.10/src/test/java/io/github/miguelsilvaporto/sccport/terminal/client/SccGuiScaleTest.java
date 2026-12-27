package io.github.miguelsilvaporto.sccport.terminal.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SccGuiScaleTest {

    @Test
    void smallerScaleFitsTallWindowAt854x480() {
        assertEquals(2, SccGuiScale.maxFor(854, 480));
        assertEquals(1, SccGuiScale.fittingFor(854, 480, 176, 270, 2));
        assertEquals(1, SccGuiScale.wantedFor(854, 480, 176, 270, 2));
        assertTrue(480 / 2 < 270, "the original connector window is cut off at gui scale 2");
        assertTrue(480 / 1 >= 270, "the fitted window fits at gui scale 1");
    }

    @Test
    void keepsScaleWhenWindowFitsAndNeverSortsEarlier() {
        assertEquals(0, SccGuiScale.wantedFor(854, 480, 176, 240, 2));
        assertEquals(0, SccGuiScale.wantedFor(1920, 1080, 176, 270, 4));
        assertEquals(4, SccGuiScale.fittingFor(1920, 1080, 176, 270, 4));
        assertEquals(1, SccGuiScale.maxFor(320, 240));
        assertEquals(1, SccGuiScale.fittingFor(320, 240, 1000, 1000, 1));
        assertEquals(1, SccGuiScale.wantedFor(854, 480, 176, 270, 4));
        assertEquals(2, SccGuiScale.maxFor(854, 480));
        assertEquals(0, SccGuiScale.wantedFor(854, 480, 176, 270, 1));
    }

    @Test
    void everyTerminalSizeFitsAt854x480And1920x1080ForScalesOneToFourAndAuto() {
        int[][] screens = new int[][] { { 854, 480 }, { 1920, 1080 } };
        int[][] windows = new int[][] { { 194, 228 }, { 230, 246 }, { 356, 444 }, { 194, 174 } };
        int[] rawScales = new int[] { 0, 1, 2, 3, 4 };
        for (int[] screen : screens) {
            for (int raw : rawScales) {
                int base = SccGuiScale.effectiveFor(screen[0], screen[1], raw, false);
                for (int[] window : windows) {
                    int fit = SccGuiScale.fittingFor(
                        screen[0],
                        screen[1],
                        window[0],
                        window[1],
                        SccGuiScale.maxFor(screen[0], screen[1]));
                    int wanted = SccGuiScale.wantedFor(screen[0], screen[1], window[0], window[1], 0, base);
                    int applied = wanted > 0 ? wanted : base;
                    assertTrue(
                        screen[0] / applied >= window[0] && screen[1] / applied >= window[1],
                        "window " + window[0]
                            + "x"
                            + window[1]
                            + " must fit "
                            + screen[0]
                            + "x"
                            + screen[1]
                            + " at scale "
                            + applied
                            + " (raw "
                            + raw
                            + ", fit "
                            + fit
                            + ")");
                }
            }
        }
    }

    @Test
    void configuredScaleIsKeptUnlessTheWindowDoesNotFit() {
        assertEquals(2, SccGuiScale.wantedFor(1920, 1080, 356, 444, 2, 4));
        assertEquals(2, SccGuiScale.wantedFor(1920, 1080, 356, 444, 4, 4));
        assertEquals(1, SccGuiScale.wantedFor(1920, 1080, 356, 444, 1, 4));
        assertEquals(2, SccGuiScale.wantedFor(1920, 1080, 356, 444, 0, 4));
        assertEquals(0, SccGuiScale.wantedFor(1920, 1080, 356, 444, 0, 2));
        assertEquals(1, SccGuiScale.wantedFor(854, 480, 356, 444, 0, 2));
        assertEquals(0, SccGuiScale.wantedFor(854, 480, 194, 228, 0, 2));
        assertEquals(1, SccGuiScale.wantedFor(854, 480, 194, 228, 1, 2));
    }

    @Test
    void unicodeFontRoundsOddScalesDownLikeScaledResolution() {
        assertEquals(3, SccGuiScale.maxFor(1366, 768));
        assertEquals(3, SccGuiScale.effectiveFor(1366, 768, 0, false));
        assertEquals(2, SccGuiScale.effectiveFor(1366, 768, 0, true));
        assertEquals(2, SccGuiScale.effectiveFor(1366, 768, 3, true));
        assertEquals(2, SccGuiScale.effectiveFor(1366, 768, 2, true));
        assertEquals(1, SccGuiScale.effectiveFor(1366, 768, 1, true));
        assertEquals(4, SccGuiScale.effectiveFor(1920, 1080, 0, true));
        assertEquals(2, SccGuiScale.effectiveFor(854, 480, 4, false));
        assertEquals(1, SccGuiScale.fittingFor(1366, 768, 100, 400, 3, true));
    }

    @Test
    void dragUsesAverageDiagonalAndFiftyPixelSteps() {
        assertEquals(0, SccGuiScale.scaleDeltaForDrag(0, 0));
        assertEquals(0, SccGuiScale.scaleDeltaForDrag(49, 0));
        assertEquals(1, SccGuiScale.scaleDeltaForDrag(50, 0));
        assertEquals(1, SccGuiScale.scaleDeltaForDrag(50, 50));
        assertEquals(2, SccGuiScale.scaleDeltaForDrag(100, 100));
        assertEquals(0, SccGuiScale.scaleDeltaForDrag(25, 24));
        assertEquals(-1, SccGuiScale.scaleDeltaForDrag(-50, -50));
        assertEquals(-2, SccGuiScale.scaleDeltaForDrag(-100, -100));
        assertEquals(0, SccGuiScale.scaleDeltaForDrag(100, -100));
    }

    @Test
    void scaleButtonCyclesFromAsSetUpToMaxAndBack() {
        assertEquals(1, SccGuiScale.nextStoredScale(0, 2));
        assertEquals(2, SccGuiScale.nextStoredScale(1, 2));
        assertEquals(0, SccGuiScale.nextStoredScale(2, 2));
        assertEquals(0, SccGuiScale.nextStoredScale(5, 2));
        assertEquals(1, SccGuiScale.nextStoredScale(-3, 4));
        assertEquals(4, SccGuiScale.nextStoredScale(3, 4));
    }
}
