package io.github.miguelsilvaporto.sccport.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The arrow trail and vanish dust use the exact two colour variants of the original tiers. */
class StarArrowColorTest {

    @Test
    void colourTableMatchesTheOriginalIntegers() {
        assertEquals(14209256, StarArrowEntity.color(0, true));
        assertEquals(10129328, StarArrowEntity.color(0, false));
        assertEquals(16747630, StarArrowEntity.color(1, true));
        assertEquals(13781050, StarArrowEntity.color(1, false));
        assertEquals(16771194, StarArrowEntity.color(2, true));
        assertEquals(15777324, StarArrowEntity.color(2, false));
        assertEquals(10274047, StarArrowEntity.color(3, true));
        assertEquals(4161010, StarArrowEntity.color(3, false));
        assertEquals(16051455, StarArrowEntity.color(4, true));
        assertEquals(11570416, StarArrowEntity.color(4, false));
        assertEquals(16756312, StarArrowEntity.color(99, true));
        assertEquals(9059536, StarArrowEntity.color(99, false));
        assertEquals(16756312, StarArrowEntity.color(-1, true));
    }
}
