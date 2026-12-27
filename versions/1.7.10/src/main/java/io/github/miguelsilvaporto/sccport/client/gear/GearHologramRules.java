/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Numbers of the module window hologram adapted from Super Cool Calculator 1.7.3 by
 * XxRonaldxX (MIT), client/gear/GearHologram.java and client/gear/ModuleScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.gear;

import io.github.miguelsilvaporto.sccport.gear.StellarGear;

/** Pure geometry, scale and scanline formulas of the module window hologram. */
public final class GearHologramRules {

    /** Piece order follows ExoArmorModel: head, chest, legs, feet. */
    public static final float[] ARMOR_HEIGHT = { 11.0F, 19.0F, 17.0F, 8.0F };
    public static final float[] ARMOR_OFFSET = { -4.5F, 6.0F, 16.0F, 21.5F };
    public static final float ITEM_TILT_DEGREES = 12.0F;
    public static final float ARMOR_TILT_DEGREES = -12.0F;
    public static final float ITEM_SCALE_FACTOR = 1.5F;
    public static final float TURN_SPEED = 1.6F;
    public static final float DRAG_SPEED = 2.5F;
    public static final float RADIUS_HEIGHT_FACTOR = 0.36F;
    public static final float RADIUS_WIDTH_FACTOR = 0.32F;
    public static final int HOLOGRAM_Z = 120;
    public static final float SCAN_CONE_TOP_ALPHA = 0.035F;
    public static final float SCAN_CONE_BOTTOM_ALPHA = 0.065F;
    public static final float SCAN_STRIPE_ALPHA = 0.05F;
    public static final float SCAN_BAND_ALPHA = 0.16F;
    public static final int SCAN_BAND_BARS = 6;
    public static final int TIER0_STAGE_RGB = 14722618;

    private GearHologramRules() {}

    public static float radius(int stageW, int stageH) {
        return Math.min(stageH * 0.36F, stageW * 0.32F);
    }

    public static float itemScale(float radius) {
        return radius * ITEM_SCALE_FACTOR;
    }

    public static float armorScale(float radius, int piece) {
        int index = Math.max(0, Math.min(ARMOR_HEIGHT.length - 1, piece));
        return radius / ARMOR_HEIGHT[index] * 16.0F;
    }

    public static float armorOffsetBlocks(int piece) {
        int index = Math.max(0, Math.min(ARMOR_OFFSET.length - 1, piece));
        return ARMOR_OFFSET[index] / 16.0F;
    }

    public static float yaw(float time, float dragYaw) {
        return time * TURN_SPEED + dragYaw;
    }

    public static float drag(float dragYaw, float mouseDelta) {
        return dragYaw + mouseDelta * DRAG_SPEED;
    }

    public static int stageColor(int tier) {
        return tier == 0 ? TIER0_STAGE_RGB : StellarGear.tierColor(tier);
    }

    public static int scanX1(int cx, float radius) {
        return cx - (int) (radius * 0.75F);
    }

    public static int scanX2(int cx, float radius) {
        return cx + (int) (radius * 0.75F);
    }

    public static int scanY1(int cy, float radius) {
        return (int) (cy - radius * 0.62F);
    }

    public static int scanY2(int cy, float radius) {
        return (int) (cy + radius * 0.6F);
    }

    public static int scanFloorY(int cy, int stageH) {
        return cy + Math.min(44, stageH / 3);
    }

    public static float coneProgress(int y, int y1, int floorY) {
        return (float) (y - y1) / Math.max(1, floorY - y1);
    }

    public static float coneAlpha(int y, int y1, int floorY) {
        float progress = Math.max(0.0F, Math.min(1.0F, coneProgress(y, y1, floorY)));
        return SCAN_CONE_TOP_ALPHA + 0.03F * progress;
    }

    public static int coneHalfWidth(int half, int y, int y1, int floorY) {
        float progress = Math.max(0.0F, Math.min(1.0F, coneProgress(y, y1, floorY)));
        return Math.round(half * (1.0F - progress * 0.75F));
    }

    public static int stripeStart(int y1, float time) {
        return y1 + (int) (time * 0.6F) % 3;
    }

    public static int bandStart(int y1, int y2, float time) {
        return y1 + (int) (time * 1.1F % Math.max(1, y2 - y1 + 20)) - 10;
    }

    /** Original ModuleScreen.flash: fades from 1 to 0 within a second after a module was installed. */
    public static float flash(long elapsedMillis) {
        return Math.max(0.0F, Math.min(1.0F, 1.0F - elapsedMillis / 1000.0F));
    }

    public static float bandAlpha(int index) {
        return SCAN_BAND_ALPHA * (1.0F - index / 6.0F);
    }
}
