package io.github.miguelsilvaporto.sccport.client.sparks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Soul fire is blue from birth to death; the orange flame of 1.7.10 is not. */
class FlameFXTest {

    @Test
    void soulFireStaysBlue() {
        assertEquals(0xC4FBFF, FlameFX.soulRgb(0.0F));
        assertEquals(0x1FA9C9, FlameFX.soulRgb(1.0F));
        assertEquals(0x1FA9C9, FlameFX.soulRgb(3.0F));
        for (float p = 0.0F; p <= 1.0F; p += 0.05F) {
            int rgb = FlameFX.soulRgb(p);
            assertTrue((rgb & 255) >= (rgb >> 8 & 255) && (rgb >> 8 & 255) > (rgb >> 16 & 255), "at " + p);
        }
    }
}
