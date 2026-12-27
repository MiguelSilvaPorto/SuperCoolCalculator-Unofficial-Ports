package io.github.miguelsilvaporto.sccport.client.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Tier colours, aura chances, sizes, positions and thruster rules of ExoFx. */
class ExoFxRulesTest {

    private static void assertArray(double[] expected, double[] actual, double tolerance) {
        assertEquals(expected.length, actual.length);
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], actual[i], tolerance, "index " + i);
        }
    }

    @Test
    void glowColoursAndClampingMatchTheOriginalTable() {
        assertEquals(16758062, ExoFxRules.glowColor(0));
        assertEquals(16738858, ExoFxRules.glowColor(1));
        assertEquals(16765498, ExoFxRules.glowColor(2));
        assertEquals(5031167, ExoFxRules.glowColor(3));
        assertEquals(11836671, ExoFxRules.glowColor(4));
        assertEquals(10774271, ExoFxRules.glowColor(5));
        assertEquals(16758062, ExoFxRules.GLOW[0]);
        assertEquals(10774271, ExoFxRules.glowColor(99));
        assertEquals(16758062, ExoFxRules.glowColor(-3));
        assertEquals(5, ExoFxRules.clampTier(99));
        assertEquals(0, ExoFxRules.clampTier(-1));
    }

    @Test
    void auraChancesSizesAndThrusterKindsMatchTheOriginalSwitch() {
        assertEquals(0, ExoFxRules.auraChanceDenominator(0));
        assertEquals(3, ExoFxRules.auraChanceDenominator(1));
        assertEquals(4, ExoFxRules.auraChanceDenominator(2));
        assertEquals(5, ExoFxRules.auraChanceDenominator(3));
        assertEquals(4, ExoFxRules.auraChanceDenominator(4));
        assertEquals(2, ExoFxRules.auraChanceDenominator(5));
        for (int tier = 1; tier <= 5; tier++) {
            int denominator = ExoFxRules.auraChanceDenominator(tier);
            assertTrue(ExoFxRules.auraEmits(tier, 0));
            assertTrue(ExoFxRules.auraEmits(tier, denominator * 7));
            assertFalse(ExoFxRules.auraEmits(tier, 1), "tier " + tier);
        }
        assertFalse(ExoFxRules.auraEmits(0, 0));
        assertEquals(0.5F, ExoFxRules.auraDustSize(1), 0.0F);
        assertEquals(0.6F, ExoFxRules.auraDustSize(2), 0.0F);
        assertEquals(0.5F, ExoFxRules.auraDustSize(3), 0.0F);
        assertEquals(0.5F, ExoFxRules.auraDustSize(4), 0.0F);
        assertEquals(0.0F, ExoFxRules.auraDustSize(5), 0.0F);
        assertTrue(ExoFxRules.auraIsDust(1));
        assertTrue(ExoFxRules.auraIsDust(4));
        assertFalse(ExoFxRules.auraIsDust(0));
        assertFalse(ExoFxRules.auraIsDust(5));
        assertFalse(ExoFxRules.thrusterSoulFlame(2));
        assertTrue(ExoFxRules.thrusterSoulFlame(3));
        assertTrue(ExoFxRules.thrusterSoulFlame(4));
        assertFalse(ExoFxRules.thrusterSoulFlame(5));
    }

    @Test
    void thrusterTriggerNeedsNoWaterAndEitherGlidingOrFastSprintOrFlight() {
        assertFalse(ExoFxRules.thrustersActive(true, 1.0D, true, true, true));
        assertTrue(ExoFxRules.thrustersActive(false, 0.0D, false, false, true));
        assertTrue(ExoFxRules.thrustersActive(false, 0.0041D, true, false, false));
        assertTrue(ExoFxRules.thrustersActive(false, 0.0041D, false, true, false));
        assertFalse(ExoFxRules.thrustersActive(false, 0.004D, true, true, false), "exactly 0.004 is not > 0.004");
        assertFalse(ExoFxRules.thrustersActive(false, 0.01D, false, false, false));
        assertTrue(ExoFxRules.EFFECT_RANGE_SQ == 1024.0D);
    }

    @Test
    void auraPositionsMatchTheOriginalFormulas() {
        double[] base = { 1.0D, 2.0D, 3.0D };
        double[] forward = { 0.0D, 0.0D, -1.0D };
        double[] side = { -1.0D, 0.0D, 0.0D };
        double[] out = new double[3];

        ExoFxRules.auraTier1(base, 0.25D, 0.5D, 0.75D, out);
        assertArray(new double[] { 0.85D, 2.95D, 3.15D }, out, 1.0E-9D);

        ExoFxRules.auraTier2(base, forward, side, 1.0D, 0.5D, 0.25D, out);
        assertArray(new double[] { 0.4D, 3.275D, 2.55D }, out, 1.0E-9D); // s = .35 + .25 = .6

        ExoFxRules.auraTier3(base, forward, side, -1.0D, true, 0.4D, 0.25D, out);
        assertArray(new double[] { 1.48D, 2.8D, 3.0D }, out, 1.0E-9D);
        ExoFxRules.auraTier3(base, forward, side, -1.0D, false, 0.25D, 0.5D, out);
        assertArray(new double[] { 1.2D, 3.9D, 2.6D }, out, 1.0E-9D);

        ExoFxRules.auraTier4(base, side, -1.0D, true, 0.9D, 0.25D, 0.9D, out);
        assertArray(new double[] { 1.25D, 4.2D, 3.0D }, out, 1.0E-9D);
        ExoFxRules.auraTier4(base, side, 1.0D, false, 0.25D, 0.25D, 0.75D, out);
        assertArray(new double[] { 0.755D, 2.15D, 3.125D }, out, 1.0E-9D);

        ExoFxRules.auraTier5(base, forward, out);
        assertArray(new double[] { 1.0D, 3.26D, 2.46D }, out, 1.0E-9D);

        ExoFxRules.portalVelocity(0.25D, 0.5D, 0.75D, out);
        assertArray(new double[] { -0.35D, 0.0D, 0.35D }, out, 1.0E-9D);
    }

    @Test
    void thrusterPointVelocityAndDustSizeMatchTheOriginalFormulas() {
        double[] base = { 1.0D, 2.0D, 3.0D };
        double[] forward = { 0.6D, 0.0D, -0.8D };
        double[] side = { -0.8D, 0.0D, -0.6D };
        double[] out = new double[3];
        ExoFxRules.thrusterPoint(base, forward, side, 1.0D, out);
        assertArray(new double[] { 1.08D, 2.86D, 2.685D }, out, 1.0E-9D);
        ExoFxRules.thrusterPoint(base, forward, side, -1.0D, out);
        assertArray(new double[] { 1.28D, 2.86D, 2.835D }, out, 1.0E-9D);
        ExoFxRules.thrusterVelocity(forward, 0.5D, out);
        // forwardSpeed = 0.04 + 0.5 * 0.03 = 0.055; vy = -0.05 - 0.5 * 0.03 = -0.065
        assertArray(new double[] { 0.033D, -0.065D, -0.044D }, out, 1.0E-9D);
        ExoFxRules.thrusterVelocity(forward, 0.0D, out);
        assertArray(new double[] { 0.024D, -0.05D, -0.032D }, out, 1.0E-9D);
    }
}
