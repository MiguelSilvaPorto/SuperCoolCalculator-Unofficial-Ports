package io.github.miguelsilvaporto.sccport.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class CableLightTest {

    @Test
    void theBrighterOfSkyAndBlockLightIsTakenEachForItself() {
        int day = 15 << 20;
        int torch = 14 << 4;
        assertEquals(day | torch, CableRenderer.brighter(day, torch));
        assertEquals(day | torch, CableRenderer.brighter(torch, day));
        assertEquals(day, CableRenderer.brighter(0, day));
        assertEquals(15 << 20 | 14 << 4, CableRenderer.brighter(15 << 20 | 3 << 4, 4 << 20 | 14 << 4));
    }
}
