package io.github.miguelsilvaporto.sccport.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSource;
import net.minecraft.util.EntityDamageSourceIndirect;

import org.junit.jupiter.api.Test;

class GearProtectionTest {

    @Test
    void exoRatioFollowsArmourToughnessFormulaWithinBounds() {
        assertEquals(0.0D, GearProtection.exoRatio(0.0D, 0.0D, 10.0D), 1.0E-9D);
        assertEquals(0.0D, GearProtection.exoRatio(20.0D, 5.0D, 0.0D), 1.0E-9D);
        assertEquals(0.0D, GearProtection.exoRatio(-3.0D, 5.0D, 10.0D), 1.0E-9D);
        assertEquals(0.0D, GearProtection.exoRatio(20.0D, Double.NaN, 10.0D), 1.0E-9D);
        double expected = (8.0D - 10.0D / (2.0D + 3.5D / 4.0D)) / 25.0D;
        assertEquals(expected, GearProtection.exoRatio(8.0D, 3.5D, 10.0D), 1.0E-12D);
        assertEquals(20.0D * 0.2D / 25.0D, GearProtection.exoRatio(20.0D, 0.0D, 100000.0D), 1.0E-12D);
        assertEquals(0.8D, GearProtection.exoRatio(100.0D, 100.0D, 1.0D), 1.0E-12D);
        for (double defense = 0.0D; defense <= 40.0D; defense += 0.5D) {
            for (double toughness = 0.0D; toughness <= 20.0D; toughness += 0.5D) {
                for (double damage = 0.01D; damage <= 500.0D; damage *= 2.0D) {
                    double ratio = GearProtection.exoRatio(defense, toughness, damage);
                    assertTrue(ratio >= 0.0D, "non-negative ratio");
                    assertTrue(ratio <= 0.8D, "ratio capped at 0.8");
                    assertFalse(Double.isNaN(ratio), "no NaN ratio");
                }
            }
        }
    }

    @Test
    void fourSingularityPiecesAbsorbAWholeHit() {
        int[] tiers = { 5, 5, 5, 5 };
        int[] energy = { 8000000, 8000000, 8000000, 8000000 };
        int[] unbreaking = { 0, 0, 0, 0 };
        GearProtection.HullResult result = GearProtection.planHull(20.0F, tiers, energy, unbreaking, true, false);
        assertEquals(20.0F, result.original, 1.0E-6F);
        assertEquals(20.0F, result.absorbed, 1.0E-6F);
        assertEquals(0.0F, result.remaining, 1.0E-6F);
        assertTrue(result.fullyBlocked);
        for (int i = 0; i < 4; i++) {
            assertTrue(result.used[i]);
            assertEquals(40000, result.rawCost[i]);
            assertEquals(40000, result.effectiveCost[i]);
            assertEquals(5.0F, result.pieceAbsorbed[i], 1.0E-6F);
        }
        GearProtection.HullResult large = GearProtection.planHull(100.0F, tiers, energy, unbreaking, true, false);
        assertEquals(100.0F, large.absorbed, 1.0E-6F);
        assertEquals(0.0F, large.remaining, 1.0E-6F);
        assertTrue(large.fullyBlocked);
        for (int i = 0; i < 4; i++) {
            assertEquals(200000, large.rawCost[i]);
        }
    }

    @Test
    void lowerTierHullAbsorbsItsShareAndChargesPerPiece() {
        int[] tiers = { 0, 0, 0, 0 };
        int[] energy = { 250000, 250000, 250000, 250000 };
        int[] unbreaking = { 0, 0, 0, 0 };
        GearProtection.HullResult result = GearProtection.planHull(20.0F, tiers, energy, unbreaking, true, false);
        assertEquals(3.0F, result.absorbed, 1.0E-6F);
        assertEquals(17.0F, result.remaining, 1.0E-6F);
        assertFalse(result.fullyBlocked);
        for (int i = 0; i < 4; i++) {
            assertTrue(result.used[i]);
            assertEquals(188, result.rawCost[i]);
            assertEquals(188, result.effectiveCost[i]);
            assertEquals(0.75F, result.pieceAbsorbed[i], 1.0E-6F);
        }
    }

    @Test
    void hullSkipsUnpoweredPiecesAndAppliesUnbreakingDiscountedCost() {
        int[] tiers = { 0, 0, 0, 0 };
        int[] energy = { 188, 0, 187, 1000 };
        int[] unbreaking = { 0, 0, 0, 0 };
        GearProtection.HullResult result = GearProtection.planHull(20.0F, tiers, energy, unbreaking, true, false);
        assertTrue(result.used[0]);
        assertFalse(result.used[1]);
        assertFalse(result.used[2]);
        assertTrue(result.used[3]);
        assertEquals(1.5F, result.absorbed, 1.0E-6F);
        assertEquals(18.5F, result.remaining, 1.0E-6F);

        int[] unbreaking3 = { 3, 3, 3, 3 };
        int[] justEnough = { 47, 47, 47, 47 };
        GearProtection.HullResult discounted = GearProtection
            .planHull(20.0F, tiers, justEnough, unbreaking3, true, false);
        for (int i = 0; i < 4; i++) {
            assertTrue(discounted.used[i], "piece " + i + " should be powered at exactly the discounted cost");
            assertEquals(188, discounted.rawCost[i]);
            assertEquals(47, discounted.effectiveCost[i]);
        }
        assertEquals(3.0F, discounted.absorbed, 1.0E-6F);
        GearProtection.HullResult shortByOne = GearProtection
            .planHull(20.0F, tiers, new int[] { 46, 46, 46, 46 }, unbreaking3, true, false);
        for (int i = 0; i < 4; i++) {
            assertFalse(shortByOne.used[i]);
        }
        assertEquals(0.0F, shortByOne.absorbed, 1.0E-6F);
        assertEquals(20.0F, shortByOne.remaining, 1.0E-6F);
        assertEquals(0, GearProtection.effectiveCost(0, 5));
        assertEquals(1, GearProtection.effectiveCost(1, 0));
        assertEquals(25, GearProtection.effectiveCost(100, 3));
    }

    @Test
    void hullNeverHealsOrGoesNegativeForAnyInput() {
        float[] amounts = { -100.0F, -1.0F, 0.0F, 0.001F, 0.5F, 1.0F, 7.3F, 20.0F, 100.0F, 1000.0F, Float.NaN };
        int[][] tierSets = { { 0, 0, 0, 0 }, { 1, 2, 3, 4 }, { 5, 5, 5, 5 }, { -1, 3, -1, 5 }, { 0, -1, 0, -1 } };
        int[][] energySets = { { 0, 0, 0, 0 }, { 1, 1, 1, 1 }, { 250000, 250000, 250000, 250000 },
            { 8000000, 8000000, 8000000, 8000000 }, { 100, 1000, 50000, 0 } };
        for (float amount : amounts) {
            for (int[] tiers : tierSets) {
                for (int[] energy : energySets) {
                    for (boolean blockable : new boolean[] { true, false }) {
                        for (boolean creative : new boolean[] { false, true }) {
                            GearProtection.HullResult result = GearProtection
                                .planHull(amount, tiers, energy, new int[] { 3, 0, 2, 1 }, blockable, creative);
                            float safeAmount = amount > 0.0F && !Float.isNaN(amount) ? amount : 0.0F;
                            assertTrue(result.absorbed >= 0.0F, "absorbed non-negative");
                            assertTrue(result.remaining >= 0.0F, "remaining non-negative");
                            assertTrue(result.absorbed <= safeAmount, "never absorbs more than the hit");
                            assertTrue(result.remaining <= safeAmount, "never leaves more than the hit");
                            assertEquals(
                                safeAmount,
                                result.absorbed + result.remaining,
                                0.002F,
                                "absorbed + remaining stays the hit for amount " + amount);
                            if (result.fullyBlocked) {
                                assertEquals(0.0F, result.remaining, 0.0F);
                            }
                            if (!blockable) {
                                assertEquals(0.0F, result.absorbed, 0.0F);
                            }
                            if (amount <= 0.0F || Float.isNaN(amount)) {
                                assertEquals(0.0F, result.absorbed, 0.0F);
                                assertEquals(0.0F, result.remaining, 0.0F);
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    void shieldableAcceptsExplosionAndEntitySourcesAndRejectsVoidAndUnblockable() {
        assertFalse(GearProtection.shieldable(null));
        assertFalse(GearProtection.shieldable(DamageSource.outOfWorld));
        assertFalse(GearProtection.shieldable(DamageSource.onFire));
        assertFalse(GearProtection.shieldable(DamageSource.magic));
        assertFalse(GearProtection.shieldable(DamageSource.inFire));
        assertTrue(GearProtection.shieldable(new DamageSource("explosion").setExplosion()));
        @SuppressWarnings("deprecation")
        Entity dummy = new EntityArrow(null);
        assertTrue(GearProtection.shieldable(new EntityDamageSource("player", dummy)));
        assertTrue(GearProtection.shieldable(new EntityDamageSourceIndirect("arrow", dummy, null)));
    }

    @Test
    void coreHeatFactorOnlyAppliesToActiveFireWithPower() {
        assertEquals(0.25F, GearProtection.coreHeatFactor(true, true, true), 0.0F);
        assertEquals(1.0F, GearProtection.coreHeatFactor(false, true, true), 0.0F);
        assertEquals(1.0F, GearProtection.coreHeatFactor(true, false, true), 0.0F);
        assertEquals(1.0F, GearProtection.coreHeatFactor(true, true, false), 0.0F);
    }

    @Test
    void fourPiecesTogetherProtectLikeOneSuit() {
        for (int tier = 0; tier <= StellarGear.MAX_TIER; tier++) {
            double suit = GearProtection.exoRatio(20.0D, 4.0D * StellarGear.EXO_TOUGHNESS[tier], 10.0D);
            double sum = 0.0D;
            for (int defense : StellarGear.EXO_DEFENSE) {
                sum += GearProtection.pieceRatio(suit, defense, 20.0D);
            }
            org.junit.jupiter.api.Assertions.assertEquals(suit, sum, 1.0E-9D);
            org.junit.jupiter.api.Assertions.assertTrue(sum <= 0.8D, "never immune");
        }
        org.junit.jupiter.api.Assertions.assertEquals(0.0D, GearProtection.pieceRatio(0.5D, 3.0D, 0.0D));
    }
}
