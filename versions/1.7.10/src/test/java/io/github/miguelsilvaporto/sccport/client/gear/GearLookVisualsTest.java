package io.github.miguelsilvaporto.sccport.client.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Numbers of the original client/gear/GearLook.java blade and drill visuals. */
class GearLookVisualsTest {

    private static final double TOLERANCE = 1.0E-6D;

    @Test
    void bladeKeyNeedsAPoweredBladeAndUsesSlotTimesEightPlusTier() {
        assertEquals(-1, GearLookMath.heldBladeKey(false, 0, 5));
        assertEquals(-1, GearLookMath.heldBladeKey(true, 4, 0));
        assertEquals(1, GearLookMath.heldBladeKey(true, 0, 1));
        assertEquals(8 + 5, GearLookMath.heldBladeKey(true, 1, 5));
        assertEquals(5 * 8 + 3, GearLookMath.heldBladeKey(true, 5, 3));
        assertEquals(8 * 8 + 4, GearLookMath.heldBladeKey(true, 8, 4));
    }

    @Test
    void bladeColoursMatchEveryTierPairAndBasicSharesTheDefault() {
        assertEquals(16747630, GearLookMath.bladeColor(1, true));
        assertEquals(13781050, GearLookMath.bladeColor(1, false));
        assertEquals(16771194, GearLookMath.bladeColor(2, true));
        assertEquals(15777324, GearLookMath.bladeColor(2, false));
        assertEquals(10274047, GearLookMath.bladeColor(3, true));
        assertEquals(4161010, GearLookMath.bladeColor(3, false));
        assertEquals(16051455, GearLookMath.bladeColor(4, true));
        assertEquals(11570416, GearLookMath.bladeColor(4, false));
        assertEquals(16756312, GearLookMath.bladeColor(0, true));
        assertEquals(9059536, GearLookMath.bladeColor(0, false));
        assertEquals(16756312, GearLookMath.bladeColor(5, true));
        assertEquals(9059536, GearLookMath.bladeColor(5, false));
    }

    @Test
    void bladeSparkIsElectricOneInThreeExceptOnSingularityAndDustSizeIsPoint3ToPoint5() {
        for (int tier = 0; tier <= 5; tier++) {
            for (int roll = 0; roll < 9; roll++) {
                assertEquals(tier != 5 && roll % 3 == 0, GearLookMath.bladeSparkIsElectric(tier, roll));
            }
        }
        assertEquals(0.3F, GearLookMath.bladeSparkDustSize(0.0F), 1.0E-6F);
        assertEquals(0.4F, GearLookMath.bladeSparkDustSize(0.5F), 1.0E-6F);
        assertEquals(0.5F, GearLookMath.bladeSparkDustSize(1.0F), 1.0E-6F);
        assertEquals(0.5F, GearLookMath.bladeSparkDustSize(4.0F), 1.0E-6F);
        assertEquals(576.0D, GearLookMath.BLADE_SPARK_RANGE_SQ, 0.0D);
        assertEquals(4, GearLookMath.BLADE_SPARK_CHANCE);
        assertEquals(0.7F, GearLookMath.ATTACK_DUST_SIZE, 0.0F);
        assertEquals(0.45F, GearLookMath.DRILL_DUST_SIZE, 0.0F);
    }

    @Test
    void attackArcLerpsAndJittersWithASine() {
        double[] from = { 0.0D, 1.0D, 2.0D };
        double[] to = { 10.0D, 11.0D, 12.0D };
        double[] out = new double[3];
        GearLookMath.attackPoint(from, to, 0.25D, out);
        assertEquals(2.5D, out[0], TOLERANCE);
        assertEquals(3.5D, out[1], TOLERANCE);
        assertEquals(4.5D, out[2], TOLERANCE);
        GearLookMath.attackPoint(from, to, 2.0D, out);
        assertEquals(10.0D, out[0], TOLERANCE);
        assertEquals(0.0D, GearLookMath.attackJitter(0.0D), TOLERANCE);
        assertEquals(0.18D, GearLookMath.attackJitter(0.5D), TOLERANCE);
        assertEquals(0.0D, GearLookMath.attackJitter(1.0D), 1.0E-9D);
    }

    @Test
    void sideNormalsAndDrillVelocitiesFollowTheOriginalNumbers() {
        double[][] expected = { { 0, -1, 0 }, { 0, 1, 0 }, { 0, 0, -1 }, { 0, 0, 1 }, { -1, 0, 0 }, { 1, 0, 0 } };
        double[] normal = new double[3];
        for (int side = 0; side < 6; side++) {
            GearLookMath.sideNormal(side, normal);
            assertEquals(expected[side][0], normal[0], 0.0D);
            assertEquals(expected[side][1], normal[1], 0.0D);
            assertEquals(expected[side][2], normal[2], 0.0D);
        }
        double[] velocity = new double[3];
        // Up normal, random 0.5 in every axis -> straight up 0.25 for crumbs.
        GearLookMath.crumbVelocity(0.0D, 1.0D, 0.0D, 0.5D, 0.5D, 0.5D, velocity);
        assertEquals(0.0D, velocity[0], TOLERANCE);
        assertEquals(0.25D + 0.125D, velocity[1], TOLERANCE);
        assertEquals(0.0D, velocity[2], TOLERANCE);
        // East normal, random 1,0,0 -> crumb x 0.25+0.15, y 0, z -0.15.
        GearLookMath.crumbVelocity(1.0D, 0.0D, 0.0D, 1.0D, 0.0D, 0.0D, velocity);
        assertEquals(0.4D, velocity[0], TOLERANCE);
        assertEquals(0.0D, velocity[1], TOLERANCE);
        assertEquals(-0.15D, velocity[2], TOLERANCE);
        // Bite: north normal (-z), random 0.5 -> z -0.08.
        GearLookMath.biteVelocity(0.0D, 0.0D, -1.0D, 0.5D, 0.5D, 0.5D, velocity);
        assertEquals(0.0D, velocity[0], TOLERANCE);
        assertEquals(0.04D, velocity[1], TOLERANCE);
        assertEquals(-0.08D, velocity[2], TOLERANCE);
    }

    @Test
    void cameraUpAndFirstPersonBladePointMatchTheOriginalVectors() {
        double[] up = new double[3];
        GearLookMath.cameraUp(0.0D, 0.0D, up);
        assertEquals(0.0D, up[0], TOLERANCE);
        assertEquals(1.0D, up[1], TOLERANCE);
        assertEquals(0.0D, up[2], TOLERANCE);
        GearLookMath.cameraUp(0.0D, 45.0D, up);
        assertEquals(0.0D, up[0], TOLERANCE);
        assertEquals(Math.sqrt(0.5D), up[1], TOLERANCE);
        assertEquals(Math.sqrt(0.5D), up[2], TOLERANCE);
        GearLookMath.cameraUp(90.0D, 45.0D, up);
        assertEquals(-Math.sqrt(0.5D), up[0], TOLERANCE);
        assertEquals(Math.sqrt(0.5D), up[1], TOLERANCE);
        assertEquals(0.0D, up[2], TOLERANCE);

        double[] view = { 0.0D, 0.0D, 1.0D };
        GearLookMath.cameraUp(0.0D, 0.0D, up);
        double[] cross = new double[3];
        GearLookMath.crossNormalized(view, up, cross);
        assertEquals(-1.0D, cross[0], TOLERANCE);
        assertEquals(0.0D, cross[1], TOLERANCE);
        assertEquals(0.0D, cross[2], TOLERANCE);
        double[] eye = { 10.0D, 20.0D, 30.0D };
        double[] out = new double[3];
        GearLookMath.alongBladeFirstPerson(view, up, cross, eye, 1.0D, out);
        assertEquals(9.78D, out[0], TOLERANCE);
        assertEquals(20.30D, out[1], TOLERANCE);
        assertEquals(30.93D, out[2], TOLERANCE);
    }

    @Test
    void bowFovNarrowsByFifteenPercentTimesClampedPullSquared() {
        assertEquals(0.0F, GearLookMath.bowFovReduction(0, 16), 1.0E-6F);
        assertEquals(0.0F, GearLookMath.bowFovReduction(8, 0), 1.0E-6F);
        assertEquals(0.0375F, GearLookMath.bowFovReduction(8, 16), 1.0E-6F);
        assertEquals(0.15F, GearLookMath.bowFovReduction(16, 16), 1.0E-6F);
        assertEquals(0.15F, GearLookMath.bowFovReduction(40, 16), 1.0E-6F);
    }

    @Test
    void thirdPersonBladePointUsesBodyYawCrouchAndNormalizedDirection() {
        double[] out = new double[3];
        GearLookMath.alongBladeThirdPerson(0.0D, 0.0D, 0.0D, 0.0D, false, 0.0D, out);
        double dirY = 0.3D / Math.sqrt(1.09D);
        double dirZ = 1.0D / Math.sqrt(1.09D);
        assertEquals(-0.36D, out[0], TOLERANCE);
        assertEquals(0.78D + dirY * 0.15D, out[1], TOLERANCE);
        assertEquals(0.12D + dirZ * 0.15D, out[2], TOLERANCE);

        GearLookMath.alongBladeThirdPerson(0.0D, 0.0D, 0.0D, 0.0D, true, 0.0D, out);
        assertEquals(0.48D + dirY * 0.15D, out[1], TOLERANCE);

        GearLookMath.alongBladeThirdPerson(0.0D, 0.0D, 0.0D, 90.0D, false, 0.0D, out);
        // Yaw 90: forward is -x, side is -z.
        assertEquals(-0.12D - dirZ * 0.15D, out[0], 1.0E-5D);
        assertEquals(0.78D + dirY * 0.15D, out[1], TOLERANCE);
        assertEquals(-0.36D, out[2], 1.0E-5D);
        assertTrue(out[0] != 0.0D);
        assertFalse(Double.isNaN(out[1]));
    }
}
