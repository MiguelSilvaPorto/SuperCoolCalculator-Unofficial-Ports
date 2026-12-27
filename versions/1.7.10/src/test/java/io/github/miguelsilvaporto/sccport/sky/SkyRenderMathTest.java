package io.github.miguelsilvaporto.sccport.sky;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Checks the renderer mathematics against values calculated from the SCC 1.7.3 formulas. */
class SkyRenderMathTest {

    @Test
    void airAndAlphaMatchOriginalFormula() {
        assertEquals(1.0F, SkyRenderMath.air(-0.5), 1e-6F);
        assertEquals(1.0F, SkyRenderMath.air(0.0), 1e-6F);
        assertEquals(0.6084F, SkyRenderMath.air(0.1), 1e-6F);
        assertEquals(0.0F, SkyRenderMath.air(0.455), 1e-6F);
        assertEquals(0.0F, SkyRenderMath.air(0.8), 1e-6F);
        assertEquals(0.0F, SkyRenderMath.air(1.0), 1e-6F);

        assertEquals(0.44000003F, SkyRenderMath.alpha(0.8F, -0.5), 1e-6F);
        assertEquals(0.44000003F, SkyRenderMath.alpha(0.8F, 0.0), 1e-6F);
        assertEquals(0.568F, SkyRenderMath.alpha(0.8F, 0.1), 1e-6F);
        assertEquals(0.8F, SkyRenderMath.alpha(0.8F, 0.455), 1e-6F);
        assertEquals(0.8F, SkyRenderMath.alpha(0.8F, 0.8), 1e-6F);
        assertEquals(0.8F, SkyRenderMath.alpha(0.8F, 1.0), 1e-6F);
    }

    @Test
    void twinkleMatchesOriginalFormula() {
        float airMid = 0.6084F;
        float[] expectedAirMid = { 1.0444739F, 1.0502048F, 0.9196763F, 0.9700536F, 0.9696688F };
        for (int ordinal = 0; ordinal < 5; ordinal++) {
            assertEquals(
                expectedAirMid[ordinal],
                SkyRenderMath.twinkle(123.5, ordinal, airMid),
                1e-5F,
                "ordinal " + ordinal);
        }
        float[] expectedAirOne = { 1.0647628F, 1.0731081F, 0.88303286F, 0.95639217F, 0.9558318F };
        for (int ordinal = 0; ordinal < 5; ordinal++) {
            assertEquals(
                expectedAirOne[ordinal],
                SkyRenderMath.twinkle(123.5, ordinal, 1.0F),
                1e-5F,
                "ordinal " + ordinal);
        }
        assertEquals(0.9404163F, SkyRenderMath.twinkle(12345.67, 0, 1.0F), 1e-5F);
        assertEquals(0.95908266F, SkyRenderMath.twinkle(12345.67, 0, airMid), 1e-5F);
    }

    @Test
    void faintMatchesOriginalFormula() {
        assertEquals(0.06600001F, SkyRenderMath.faint(0.8F, 0.55F, 0.0F), 1e-6F);
        assertEquals(0.25300005F, SkyRenderMath.faint(0.8F, 0.55F, 0.5F), 1e-6F);
        assertEquals(0.44000003F, SkyRenderMath.faint(0.8F, 0.55F, 1.0F), 1e-6F);
    }

    @Test
    void tintMatchesOriginalFormula() {
        int[] colors = { 16738894, 16765514, 7316223, 15135999, 16754768, 16777215 };
        float[] airs = { 0.0F, 0.25F, 0.5F, 0.75F, 1.0F };
        int[][] expected = { { 16738894, 16737608, 16736321, 16735035, 16733748 },
            { 16765514, 16762948, 16760382, 16757816, 16755250 }, { 7316223, 7576298, 7836373, 8096704, 8356779 },
            { 15135999, 15198442, 15195605, 15258048, 15320491 }, { 16754768, 16752713, 16750659, 16748604, 16746550 },
            { 16777215, 16774122, 16770773, 16767680, 16764587 } };
        for (int c = 0; c < colors.length; c++) {
            for (int a = 0; a < airs.length; a++) {
                assertEquals(
                    expected[c][a],
                    SkyRenderMath.tint(colors[c], airs[a]),
                    "color " + colors[c] + " air " + airs[a]);
            }
        }
    }

    @Test
    void argbAndMixMatchOriginalFormula() {
        assertEquals(16738894, SkyRenderMath.argb(16738894, -0.5F));
        assertEquals(16738894, SkyRenderMath.argb(16738894, 0.0F));
        assertEquals(1308584526, SkyRenderMath.argb(16738894, 0.3F));
        assertEquals(-2130744754, SkyRenderMath.argb(16738894, 0.5F));
        assertEquals(-38322, SkyRenderMath.argb(16738894, 1.0F));
        assertEquals(-38322, SkyRenderMath.argb(16738894, 2.0F));

        assertEquals(16752204, SkyRenderMath.mix(16738894, 16765514, 0.5F));
        assertEquals(9616127, SkyRenderMath.mix(7316223, 15135999, 0.3F));
        assertEquals(16738894, SkyRenderMath.mix(16738894, 16765514, -1.0F));
        assertEquals(16765514, SkyRenderMath.mix(16738894, 16765514, 2.0F));
    }

    @Test
    void basisMatchesOriginalFormula() {
        double[] right = new double[3];
        double[] top = new double[3];
        SkyRenderMath.basis(0.30058671670520054, 0.5009778611753343, -0.8115841351040415, right, top);
        double[] expectedRight = { -0.9377487607237037, 0.0, -0.34731435582359393 };
        double[] expectedTop = { -0.17399680313599308, 0.8654600987984297, 0.4697913684671814 };
        for (int i = 0; i < 3; i++) {
            assertEquals(expectedRight[i], right[i], 1e-12);
            assertEquals(expectedTop[i], top[i], 1e-12);
        }

        // Near the pole the helper up vector switches to (0, 0, -1).
        SkyRenderMath.basis(0.0, 0.9901485334208554, 0.1400210047261816, right, top);
        assertEquals(1.0, right[0], 1e-12);
        assertEquals(0.0, right[1], 1e-12);
        assertEquals(0.0, right[2], 1e-12);
        assertEquals(0.0, top[0], 1e-12);
        assertEquals(0.1400210047261816, top[1], 1e-12);
        assertEquals(-0.9901485334208554, top[2], 1e-12);

        SkyRenderMath.basis(0.0, 0.5000110003630134, 0.8660190526287391, right, top);
        assertEquals(1.0, right[0], 1e-12);
        assertEquals(0.0, right[1], 1e-12);
        assertEquals(0.0, right[2], 1e-12);
        assertEquals(0.0, top[0], 1e-12);
        assertEquals(0.8660190526287391, top[1], 1e-12);
        assertEquals(-0.5000110003630134, top[2], 1e-12);
    }

    @Test
    void normalizesAndMeasuresSeparation() {
        double[] out = new double[3];
        SkyRenderMath.normalize(3.0, 4.0, 0.0, out);
        assertEquals(0.6, out[0], 1e-12);
        assertEquals(0.8, out[1], 1e-12);
        assertEquals(0.0, out[2], 1e-12);
        SkyRenderMath.normalize(0.0, 0.0, 0.0, out);
        assertEquals(0.0, out[0], 0.0);

        assertEquals(0.0, SkyRenderMath.separation(1, 0, 0, 1, 0, 0), 1e-12);
        assertEquals(Math.PI / 2.0, SkyRenderMath.separation(1, 0, 0, 0, 1, 0), 1e-12);
        assertEquals(Math.PI, SkyRenderMath.separation(1, 0, 0, -1, 0, 0), 1e-12);
    }

    @Test
    void pulsesAndFlareMatchOriginalFormula() {
        float[][] pulses = {
            // time, p40 (full moon), p50, blue giant
            { 0.0F, 0.5F, 0.5F, 1.0F }, { 10.0F, 1.0F, 0.9982327F, 1.0139058F },
            { 25.0F, 0.058058262F, 0.5F, 1.0318198F }, { 37.5F, 0.2269981F, 0.0F, 1.0415746F },
            { 100.0F, 0.5F, 0.5F, 1.0F } };
        for (float[] row : pulses) {
            assertEquals(row[1], SkyRenderMath.pulsarPulse(row[0], true), 1e-6F, "pulsar 40 at " + row[0]);
            assertEquals(row[2], SkyRenderMath.pulsarPulse(row[0], false), 1e-6F, "pulsar 50 at " + row[0]);
            assertEquals(row[3], SkyRenderMath.blueGiantPulse(row[0]), 1e-6F, "blue pulse at " + row[0]);
        }

        assertEquals(0.0, SkyRenderMath.redDwarfFlarePhase(0.0), 1e-12);
        assertEquals(0.05, SkyRenderMath.redDwarfFlarePhase(30.0), 1e-12);
        assertEquals(0.09998333333333334, SkyRenderMath.redDwarfFlarePhase(59.99), 1e-12);
        assertEquals(1.0F, SkyRenderMath.redDwarfFlarePulse(0.05), 1e-6F);
        assertEquals(0.9723699F, SkyRenderMath.redDwarfFlarePulse(0.0575), 1e-6F);
        assertEquals(2.39996, SkyRenderMath.redDwarfFlareAngle(600.0), 1e-12);
        assertEquals(4.79992, SkyRenderMath.redDwarfFlareAngle(1234.5), 1e-12);
    }

    @Test
    void coreFramesAndTextureCoordinatesMatchOriginal() {
        double[] times = { 0.0, 6.99, 7.0, 27.99, 28.0, 12345.67 };
        int[][] expected = { { 0, 0, 1, 3, 0, 3 }, { 3, 3, 0, 2, 3, 2 }, { 2, 2, 3, 1, 2, 1 }, { 1, 1, 2, 0, 1, 0 },
            { 0, 0, 1, 3, 0, 3 } };
        for (int ordinal = 0; ordinal < 5; ordinal++) {
            for (int t = 0; t < times.length; t++) {
                int frame = SkyRenderMath.coreFrame(times[t], ordinal);
                assertEquals(expected[ordinal][t], frame, "ordinal " + ordinal + " time " + times[t]);
                assertTrue(frame >= 0 && frame <= 3);
                assertEquals(frame / 4.0F, SkyRenderMath.coreV0(frame), 0.0F);
                assertEquals((frame + 1) / 4.0F, SkyRenderMath.coreV1(frame), 0.0F);
            }
        }
        assertEquals(4, SkyRenderMath.CORE_FRAMES);
        assertEquals(0.0F, SkyRenderMath.CORE_U0, 0.0F);
        assertEquals(1.0F, SkyRenderMath.CORE_U1, 0.0F);
        assertEquals(0.0F, SkyRenderMath.FLAT_U0, 0.0F);
        assertEquals(1.0F, SkyRenderMath.FLAT_U1, 0.0F);
        assertEquals(0.0F, SkyRenderMath.FLAT_V0, 0.0F);
        assertEquals(1.0F, SkyRenderMath.FLAT_V1, 0.0F);
    }

    @Test
    void singularityFramesAndTextureCoordinatesMatchOriginal() {
        double[] times = { 0.0, 4.99, 5.0, 39.99, 40.0, 239999.99 };
        int[] expected = { 0, 0, 1, 7, 0, 7 };
        for (int t = 0; t < times.length; t++) {
            int frame = SkyRenderMath.singularityFrame(times[t]);
            assertEquals(expected[t], frame, "time " + times[t]);
            assertTrue(frame >= 0 && frame <= 7);
            assertEquals(frame / 8.0F, SkyRenderMath.singularityV0(frame), 0.0F);
            assertEquals((frame + 1) / 8.0F, SkyRenderMath.singularityV1(frame), 0.0F);
        }
        assertEquals(8, SkyRenderMath.SINGULARITY_FRAMES);
        assertEquals(1.0F, SkyRenderMath.SINGULARITY_U0, 0.0F);
        assertEquals(0.0F, SkyRenderMath.SINGULARITY_U1, 0.0F);
    }

    @Test
    void conjunctionOverlayValuesMatchOriginal() {
        assertEquals(1.0F, SkyRenderMath.conjunctionEnvelope(432000L, 432000L), 1e-6F);
        assertEquals(0.5788F, SkyRenderMath.conjunctionEnvelope(432000L, 428400L), 1e-5F);
        assertEquals(0.35F, SkyRenderMath.conjunctionEnvelope(432000L, 426000L), 1e-6F);
        assertEquals(0.35F, SkyRenderMath.conjunctionEnvelope(432000L, 438000L), 1e-6F);
        assertEquals(0.35F, SkyRenderMath.conjunctionEnvelope(432000L, 444000L), 1e-6F);

        assertEquals(0.85F, SkyRenderMath.conjunctionPulse(0.0), 1e-6F);
        assertEquals(0.95760345F, SkyRenderMath.conjunctionPulse(10.0), 1e-6F);
        assertEquals(0.73647964F, SkyRenderMath.conjunctionPulse(50.0), 1e-6F);
        assertEquals(0.7009167F, SkyRenderMath.conjunctionPulse(1000.0), 1e-6F);

        assertEquals(
            14.498866F,
            SkyRenderMath.conjunctionRadius(Math.toRadians(10.0), SkyObject.RED_DWARF, SkyObject.YELLOW_STAR),
            1e-4F);
    }

    @Test
    void halfDiagonalAndInViewMatchOriginal() {
        assertEquals(0.9553166181245093, SkyRenderMath.halfDiagonal(1.0F, 1.0F), 1e-9);
        double half = 0.5;
        assertTrue(SkyRenderMath.inView(0, 0, 1, 0, 0, 1, half, 15.0));
        assertFalse(SkyRenderMath.inView(0, 0, -1, 0, 0, 1, half, 15.0));
        double angle = 0.6;
        assertTrue(SkyRenderMath.inView(Math.sin(angle), 0, Math.cos(angle), 0, 0, 1, half, 15.0));
        double outside = 0.8;
        assertFalse(SkyRenderMath.inView(Math.sin(outside), 0, Math.cos(outside), 0, 0, 1, half, 15.0));
        assertFalse(SkyRenderMath.inView(0, 0, 0, 0, 0, 1, half, 15.0));
    }

    @Test
    void lookAnglesMatchMinecraftConventionAndRoundTrip() {
        double[] dir = new double[3];
        SkyRenderMath.directionForLook(0.0F, 0.0F, dir);
        assertEquals(0.0, dir[0], 1e-6);
        assertEquals(0.0, dir[1], 1e-6);
        assertEquals(1.0, dir[2], 1e-6);

        SkyRenderMath.directionForLook(90.0F, 0.0F, dir);
        assertEquals(-1.0, dir[0], 1e-6);
        assertEquals(0.0, dir[1], 1e-6);
        assertEquals(0.0, dir[2], 1e-6);

        SkyRenderMath.directionForLook(180.0F, 0.0F, dir);
        assertEquals(0.0, dir[0], 1e-6);
        assertEquals(0.0, dir[1], 1e-6);
        assertEquals(-1.0, dir[2], 1e-6);

        SkyRenderMath.directionForLook(0.0F, 90.0F, dir);
        assertEquals(0.0, dir[0], 1e-6);
        assertEquals(-1.0, dir[1], 1e-6);
        assertEquals(0.0, dir[2], 1e-6);

        SkyRenderMath.directionForLook(0.0F, -45.0F, dir);
        assertEquals(0.0, dir[0], 1e-6);
        assertEquals(Math.sqrt(0.5), dir[1], 1e-6);
        assertEquals(Math.sqrt(0.5), dir[2], 1e-6);

        assertEquals(0.0F, SkyRenderMath.yawForDirection(0, 0, 1), 1e-4F);
        assertEquals(90.0F, SkyRenderMath.yawForDirection(-1, 0, 0), 1e-4F);
        assertEquals(180.0F, Math.abs(SkyRenderMath.yawForDirection(0, 0, -1)), 1e-4F);
        assertEquals(-90.0F, SkyRenderMath.pitchForDirection(1.0), 1e-4F);
        assertEquals(90.0F, SkyRenderMath.pitchForDirection(-1.0), 1e-4F);
        assertEquals(-90.0F, SkyRenderMath.pitchForDirection(2.0), 1e-4F);
        assertEquals(0.0F, SkyRenderMath.pitchForDirection(0.0), 1e-4F);

        // Every sky object can be looked at and the resulting view vector points back at it.
        double turn = 0.37;
        for (SkyObject object : SkyObject.values()) {
            object.direction(turn, dir);
            float yaw = SkyRenderMath.yawForDirection(dir[0], dir[1], dir[2]);
            float pitch = SkyRenderMath.pitchForDirection(dir[1]);
            double[] viewed = new double[3];
            SkyRenderMath.directionForLook(yaw, pitch, viewed);
            for (int i = 0; i < 3; i++) {
                assertEquals(dir[i], viewed[i], 1e-4, object.id() + " axis " + i);
            }
        }
    }
}
