package io.github.miguelsilvaporto.sccport.orbit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class OrbitPoseTest {

    @Test
    void classicRingMatchesTheOriginalFormula() {
        double[] p = OrbitPose.classic(0, 4, 0.0F);
        assertEquals(0.95D, p[0], 1.0E-9);
        assertEquals(1.25D, p[1], 1.0E-9);
        assertEquals(0.0D, p[2], 1.0E-9);

        p = OrbitPose.classic(1, 4, 0.0F);
        assertEquals(0.0D, p[0], 1.0E-9);
        assertEquals(1.25D + 0.12D * Math.sin(1.7D), p[1], 1.0E-9);
        assertEquals(0.95D, p[2], 1.0E-9);

        double[] zero = OrbitPose.classic(0, 0, 0.0F);
        assertEquals(0.95D, zero[0], 1.0E-9);
        assertEquals(1.25D, zero[1], 1.0E-9);
    }

    @Test
    void stylesAndFirstPersonOffsetsFollowTheOriginalRules() {
        double[] halo = OrbitPose.offset(OrbitPose.STYLE_HALO, 0, 4, 0.0F, false);
        assertEquals(0.42D, halo[0], 1.0E-9);
        assertEquals(2.18D, halo[1], 1.0E-9);
        assertEquals(0.0D, halo[2], 1.0E-9);
        double[] haloFirst = OrbitPose.offset(OrbitPose.STYLE_HALO, 0, 4, 0.0F, true);
        assertEquals(halo[0], haloFirst[0], 0.0D);
        assertEquals(halo[1], haloFirst[1], 0.0D);
        assertEquals(halo[2], haloFirst[2], 0.0D);

        double[] constellation = OrbitPose.offset(OrbitPose.STYLE_CONSTELLATION, 0, 4, 0.0F, false);
        assertEquals(1.05D, constellation[0], 1.0E-9);
        assertEquals(1.25D + 0.42D * Math.sin(0.6D), constellation[1], 1.0E-9);
        assertEquals(0.0D, constellation[2], 1.0E-9);
        double[] constellationFirst = OrbitPose.offset(OrbitPose.STYLE_CONSTELLATION, 0, 4, 0.0F, true);
        assertEquals(1.05D * 1.6D, constellationFirst[0], 1.0E-9);
        assertEquals(1.25D + 0.42D * Math.sin(0.6D) - 0.75D, constellationFirst[1], 1.0E-9);
        assertEquals(0.0D, constellationFirst[2], 1.0E-9);

        double[] classic = OrbitPose.offset(OrbitPose.STYLE_CLASSIC, 0, 4, 0.0F, false);
        double[] classicFirst = OrbitPose.offset(OrbitPose.STYLE_CLASSIC, 0, 4, 0.0F, true);
        assertEquals(0.95D * 1.6D, classicFirst[0], 1.0E-9);
        assertEquals(classic[1] - 0.75D, classicFirst[1], 1.0E-9);
    }

    @Test
    void crouchingScalesOnlyTheHeightAndClampsTheFactor() {
        double[] offset = { 1.0D, 2.0D, 0.5D };
        double[] standing = OrbitPose.crouched(offset, 1.8F, false);
        assertEquals(2.0D, standing[1], 0.0D);
        double[] crouched = OrbitPose.crouched(offset, 1.5F, true);
        assertEquals(1.0D, crouched[0], 0.0D);
        assertEquals(2.0D * (1.5D / 1.8D), crouched[1], 1.0E-9);
        assertEquals(0.5D, crouched[2], 0.0D);
        assertEquals(2.0D * 0.3D, OrbitPose.crouched(offset, 0.1F, true)[1], 1.0E-9);
        assertEquals(2.0D * 1.2D, OrbitPose.crouched(offset, 3.0F, true)[1], 1.0E-9);
        double[] empty = OrbitPose.crouched(null, 1.8F, true);
        assertEquals(0.0D, empty[0] + empty[1] + empty[2], 0.0D);
    }

    @Test
    void scaleUsesTheOriginalSizesAndHaloFactor() {
        assertEquals(0.3F + 0.025F * (float) Math.sin(0.0D), OrbitPose.scale("small", "classic", 0, 0.0F), 1.0E-6F);
        assertEquals(0.42F, OrbitPose.scale("normal", "classic", 0, 0.0F), 1.0E-6F);
        assertEquals(0.56F, OrbitPose.scale("large", "classic", 0, 0.0F), 1.0E-6F);
        assertEquals(0.42F * 0.7F, OrbitPose.scale("normal", "halo", 0, 0.0F), 1.0E-6F);
        float expected = 0.56F + 0.025F * (float) Math.sin(0.2D * 2.0D + 1.0D);
        assertEquals(expected, OrbitPose.scale("large", "constellation", 1, 2.0F), 1.0E-5F);
        assertEquals(0.42F, OrbitPose.scale("bogus", "bogus", 0, 0.0F), 1.0E-6F);
    }

    @Test
    void invalidStyleAndSizeFallBackToTheDefaults() {
        assertEquals(OrbitPose.STYLE_CONSTELLATION, OrbitPose.cleanStyle(null));
        assertEquals(OrbitPose.STYLE_CONSTELLATION, OrbitPose.cleanStyle("bogus"));
        assertEquals(OrbitPose.STYLE_CLASSIC, OrbitPose.cleanStyle("classic"));
        assertEquals(OrbitPose.STYLE_HALO, OrbitPose.cleanStyle("halo"));
        assertEquals(OrbitPose.SIZE_NORMAL, OrbitPose.cleanSize(null));
        assertEquals(OrbitPose.SIZE_NORMAL, OrbitPose.cleanSize("huge"));
        assertEquals(OrbitPose.SIZE_SMALL, OrbitPose.cleanSize("small"));
        assertEquals(OrbitPose.SIZE_LARGE, OrbitPose.cleanSize("large"));
        assertTrue(
            OrbitPose.cleanStyle("constellation")
                .equals("constellation"));
    }
}
