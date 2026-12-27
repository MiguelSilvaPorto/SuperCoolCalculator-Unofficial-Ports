package io.github.miguelsilvaporto.sccport.terminal.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

class StarFxTest {

    @Test
    void frameLightKeepsTheOriginalSpeedWidthAndSweep() {
        assertEquals(20, StarFx.FRAME_SWEEP_LENGTH);
        assertEquals(1.2F, StarFx.FRAME_SPEED, 0.0001F);
        assertEquals(-20, StarFx.frameSweepOffset(194, 0.0F));
        assertEquals(40, StarFx.frameSweepOffset(194, 50.0F));
        assertEquals(100, StarFx.frameSweepOffset(194, 100.0F));
        // 1.2 px per 50 ms time unit = 24 px per second, modulo the original span + 40.
        assertEquals(StarFx.frameSweepOffset(194, 10.0F) + 12, StarFx.frameSweepOffset(194, 20.0F));
        assertEquals(StarFx.argb(0x5FC9F8, 0.6F), 0x995FC9F8);
    }

    @Test
    void emptyStateHasSixMovingStarsAlternatingRadius() {
        int[][] start = StarFx.orbitPoints(0.0F, 100, 100, 20);
        int[][] later = StarFx.orbitPoints(100.0F, 100, 100, 20);
        assertEquals(6, start.length);
        assertEquals(120, start[0][0]);
        assertEquals(100, start[0][1]);
        assertEquals(102, start[1][0]);
        assertEquals(109, start[1][1]);
        assertEquals(111, later[0][0]);
        assertEquals(112, later[0][1]);
        assertNotEquals(start[0][0], later[0][0]);
        assertNotEquals(start[0][1], later[0][1]);
        assertEquals(6, StarFx.EMPTY_STAR_COUNT);
    }
}
