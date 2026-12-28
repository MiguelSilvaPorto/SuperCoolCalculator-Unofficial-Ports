package io.github.miguelsilvaporto.sccport.client.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.gear.StellarGear;

/** Armour slot table, scales, rotation and scanline formulas of the module window hologram. */
class GearHologramRulesTest {

    @Test
    void radiusAndItemScaleFollowOriginalStageNumbers() {
        assertEquals(Math.min(80 * 0.36F, 120 * 0.32F), GearHologramRules.radius(120, 80), 0.0F);
        assertEquals(28.8F, GearHologramRules.radius(120, 80), 1.0E-5F);
        assertEquals(18.0F, GearHologramRules.radius(200, 50), 1.0E-5F);
        float radius = 32.0F;
        assertEquals(48.0F, GearHologramRules.itemScale(radius), 1.0E-5F);
        assertEquals(1.5F, GearHologramRules.ITEM_SCALE_FACTOR, 0.0F);
        assertEquals(12.0F, GearHologramRules.ITEM_TILT_DEGREES, 0.0F);
        assertEquals(-12.0F, GearHologramRules.ARMOR_TILT_DEGREES, 0.0F);
        assertEquals(120, GearHologramRules.HOLOGRAM_Z);
    }

    @Test
    void armorPieceHeightsOffsetsAndScaleMatchTheOriginalTable() {
        float[] heights = { 11.0F, 19.0F, 17.0F, 8.0F };
        float[] offsets = { -4.5F, 6.0F, 16.0F, 21.5F };
        for (int piece = 0; piece < 4; piece++) {
            assertEquals(heights[piece], GearHologramRules.ARMOR_HEIGHT[piece], 0.0F);
            assertEquals(offsets[piece], GearHologramRules.ARMOR_OFFSET[piece], 0.0F);
            assertEquals(offsets[piece] / 16.0F, GearHologramRules.armorOffsetBlocks(piece), 1.0E-6F);
            assertEquals(32.0F / heights[piece] * 16.0F, GearHologramRules.armorScale(32.0F, piece), 1.0E-4F);
        }
        assertEquals(32.0F / 11.0F * 16.0F, GearHologramRules.armorScale(32.0F, -1), 1.0E-4F, "clamps below");
        assertEquals(32.0F / 8.0F * 16.0F, GearHologramRules.armorScale(32.0F, 99), 1.0E-4F, "clamps above");
        assertEquals(-4.5F / 16.0F, GearHologramRules.armorOffsetBlocks(-3), 0.0F);
        assertEquals(21.5F / 16.0F, GearHologramRules.armorOffsetBlocks(99), 0.0F);
    }

    @Test
    void yawSpinAndDragMatchTheOriginalSpeeds() {
        assertEquals(1.6F * 10.0F, GearHologramRules.yaw(10.0F, 0.0F), 1.0E-5F);
        assertEquals(16.0F + 25.0F, GearHologramRules.yaw(10.0F, 25.0F), 1.0E-5F);
        assertEquals(2.5F * -4.0F, GearHologramRules.drag(0.0F, -4.0F), 1.0E-5F);
        assertEquals(10.0F + 2.5F * 6.0F, GearHologramRules.drag(10.0F, 6.0F), 1.0E-5F);
        assertEquals(1.6F, GearHologramRules.TURN_SPEED, 0.0F);
        assertEquals(2.5F, GearHologramRules.DRAG_SPEED, 0.0F);
    }

    @Test
    void stageColourUsesTierZeroOverrideAndTierColoursOtherwise() {
        assertEquals(14722618, GearHologramRules.stageColor(0));
        assertEquals(14722618, GearHologramRules.TIER0_STAGE_RGB);
        for (int tier = 1; tier <= StellarGear.MAX_TIER; tier++) {
            assertEquals(StellarGear.tierColor(tier), GearHologramRules.stageColor(tier));
        }
    }

    @Test
    void scanlineBoundsConeStripesAndBandMatchTheOriginalNumbers() {
        int cx = 100;
        int cy = 100;
        float radius = 32.0F;
        assertEquals(76, GearHologramRules.scanX1(cx, radius));
        assertEquals(124, GearHologramRules.scanX2(cx, radius));
        assertEquals((int) (100 - 32 * 0.62F), GearHologramRules.scanY1(cy, radius));
        assertEquals(80, GearHologramRules.scanY1(cy, radius));
        assertEquals((int) (100 + 32 * 0.6F), GearHologramRules.scanY2(cy, radius));
        assertEquals(119, GearHologramRules.scanY2(cy, radius));
        assertEquals(120, GearHologramRules.scanFloorY(cy, 60), "cy + min(44, 60 / 3)");
        assertEquals(144, GearHologramRules.scanFloorY(cy, 150), "cy + 44 cap");

        int y1 = 80;
        int y2 = 119;
        int floorY = 120;
        assertEquals(0.0F, GearHologramRules.coneProgress(y1, y1, floorY), 0.0F);
        assertEquals(1.0F, GearHologramRules.coneProgress(floorY, y1, floorY), 0.0F);
        assertEquals(-0.5F, GearHologramRules.coneProgress(y1 - 20, y1, floorY), 0.0F);
        assertEquals(0.035F, GearHologramRules.coneAlpha(y1, y1, floorY), 0.0F);
        assertEquals(0.065F, GearHologramRules.coneAlpha(floorY, y1, floorY), 0.0F);
        assertEquals(0.05F, GearHologramRules.SCAN_STRIPE_ALPHA, 0.0F);
        int half = 24;
        assertEquals(24, GearHologramRules.coneHalfWidth(half, y1, y1, floorY));
        assertEquals(6, GearHologramRules.coneHalfWidth(half, floorY, y1, floorY), "24 * 0.25");
        assertEquals(15, GearHologramRules.coneHalfWidth(half, (y1 + floorY) / 2, y1, floorY));
        assertEquals(24, GearHologramRules.coneHalfWidth(half, y1 - 50, y1, floorY), "clamped below");
        assertEquals(6, GearHologramRules.coneHalfWidth(half, floorY + 50, y1, floorY), "clamped above");

        assertEquals(y1, GearHologramRules.stripeStart(y1, 0.0F));
        assertEquals(y1, GearHologramRules.stripeStart(y1, 10.0F));
        assertEquals(y1 + 2, GearHologramRules.stripeStart(y1, 4.0F));
        assertEquals(y1 + 11 - 10, GearHologramRules.bandStart(y1, y2, 10.0F));
        assertEquals(y1 - 10, GearHologramRules.bandStart(y1, y2, 0.0F));
        int span = y2 - y1 + 20;
        assertEquals(y1 + 51 - 10, GearHologramRules.bandStart(y1, y2, 100.0F));
        assertEquals(59, span);

        assertEquals(0.16F, GearHologramRules.bandAlpha(0), 1.0E-6F);
        assertEquals(0.16F * (1.0F - 5.0F / 6.0F), GearHologramRules.bandAlpha(5), 1.0E-6F);
        assertEquals(0.0F, GearHologramRules.bandAlpha(6), 1.0E-6F);
        assertEquals(6, GearHologramRules.SCAN_BAND_BARS);
        assertEquals(0.16F, GearHologramRules.SCAN_BAND_ALPHA, 0.0F);
    }
}
