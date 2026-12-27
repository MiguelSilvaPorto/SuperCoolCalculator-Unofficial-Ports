package io.github.miguelsilvaporto.sccport.sky;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.tier.SccTier;

class PhotonsTest {

    @AfterEach
    void reset() {
        SkyConfig.reset();
    }

    @Test
    void skyFactorIsTheMeanOfReachedObjectsAndRateScalesWithOutput() {
        long dayTime = 6000L;
        double red = SkyObject.RED_DWARF.heightFactor(SkyObject.turn(dayTime, 0.0F))
            * SkyObject.RED_DWARF.bonus(dayTime);
        assertEquals(red, Photons.skyFactor(1, dayTime), 1.0E-9D);
        double all = 0.0D;
        for (SkyObject object : SkyObject.values()) {
            all += object.heightFactor(SkyObject.turn(dayTime, 0.0F)) * object.bonus(dayTime);
        }
        assertEquals(all / 5.0D, Photons.skyFactor(5, dayTime), 1.0E-9D);
        assertEquals(0.0D, Photons.skyFactor(0, dayTime), 0.0D);

        assertEquals(50 * red, Photons.rate(50, 1, dayTime), 1.0E-9D);
        assertEquals(120 * red, Photons.rate(120, 1, dayTime), 1.0E-9D);
        SkyConfig.setPhotonOutput(50);
        assertEquals(60 * red, Photons.rate(120, 1, dayTime), 1.0E-9D);
        SkyConfig.setPhotonOutput(0);
        assertFalse(Photons.allowed());
        assertEquals(0.0D, Photons.rate(120, 1, dayTime), 0.0D);
        SkyConfig.setPhotonOutput(100);
        assertTrue(Photons.allowed());
    }

    @Test
    void conjunctionDoublesTheSkyFactorOfBothObjects() {
        long dayTime = 56615L; // Blue Giant + Neutron Star conjunction
        SkyConfig.setConjunctions(true);
        assertEquals(
            1,
            Conjunctions.active(dayTime)
                .size());
        double expected = 0.0D;
        for (SkyObject object : SkyObject.values()) {
            if (object.ordinal() < 4) {
                double factor = object == SkyObject.BLUE_GIANT || object == SkyObject.NEUTRON_STAR ? 2.0D : 1.0D;
                expected += object.heightFactor(SkyObject.turn(dayTime, 0.0F)) * object.bonus(dayTime) * factor;
            }
        }
        assertEquals(expected / 4.0D, Photons.skyFactor(4, dayTime), 1.0E-9D);
        SkyConfig.setConjunctions(false);
        double plain = 0.0D;
        for (SkyObject object : SkyObject.values()) {
            if (object.ordinal() < 4) {
                plain += object.heightFactor(SkyObject.turn(dayTime, 0.0F)) * object.bonus(dayTime);
            }
        }
        assertEquals(plain / 4.0D, Photons.skyFactor(4, dayTime), 1.0E-9D);
    }

    @Test
    void photonHarvestersShareTheSkyByRateThenPosition() {
        double own = 100.0D;
        assertEquals(1.0D, Photons.share(own, 5L, new double[] { 99.0D, 50.0D }, new long[] { 1L, 2L }), 0.0D);
        assertEquals(0.5D, Photons.share(own, 5L, new double[] { 101.0D }, new long[] { 9L }), 0.0D);
        assertEquals(0.25D, Photons.share(own, 5L, new double[] { 101.0D, 200.0D }, new long[] { 9L, 1L }), 0.0D);
        // Equal rate: lower block position (packed as long) wins.
        assertEquals(0.5D, Photons.share(own, 5L, new double[] { own }, new long[] { 4L }), 0.0D);
        assertEquals(1.0D, Photons.share(own, 5L, new double[] { own }, new long[] { 6L }), 0.0D);
        // Inactive others (rate <= 0) never win.
        assertEquals(1.0D, Photons.share(own, 5L, new double[] { 0.0D, -1.0D }, new long[] { 1L, 2L }), 0.0D);
        // Cap at 30 higher harvesters.
        double[] many = new double[40];
        long[] positions = new long[40];
        for (int i = 0; i < many.length; i++) {
            many[i] = 1000.0D + i;
            positions[i] = i;
        }
        assertEquals(Math.pow(0.5D, 30), Photons.share(own, 5L, many, positions), 1.0E-12D);
        assertEquals(0.0D + 1.0D, Photons.share(0.0D, 5L, many, positions), 0.0D);
    }

    @Test
    void lensTableMatchesTheBalanceFiles() {
        assertLens(SccTier.BASIC, 1, 1.0D, 40, 50);
        assertLens(SccTier.RED_DWARF, 2, 1.0D, 160, 120);
        assertLens(SccTier.YELLOW_STAR, 3, 1.0D, 500, 300);
        assertLens(SccTier.BLUE_GIANT, 4, 1.0D, 1500, 600);
        assertLens(SccTier.NEUTRON_STAR, 5, 1.0D, 4000, 1000);
        assertLens(SccTier.SINGULARITY, 5, 3.5D, 12000, 1600);
        assertEquals("3.5", LensStats.speedText(3.5D));
        assertEquals("1", LensStats.speedText(1.0D));
        assertEquals("2.25", LensStats.speedText(2.25D));
    }

    private static void assertLens(SccTier tier, int objects, double speed, int energy, int photons) {
        assertEquals(objects, LensStats.objects(tier));
        assertEquals(speed, LensStats.speed(tier), 0.0D);
        assertEquals(energy, LensStats.energyPerTick(tier));
        assertEquals(photons, LensStats.photonPerTick(tier));
        for (SkyObject object : SkyObject.values()) {
            assertEquals(object.ordinal() < objects, LensStats.reaches(tier, object), tier + " " + object);
        }
    }
}
