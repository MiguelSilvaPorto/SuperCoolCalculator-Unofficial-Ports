package io.github.miguelsilvaporto.sccport.sky;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SkySettingsTest {

    @Test
    void defaultsEnableOnlyTheOverworldAtFullBrightness() {
        SkySettings settings = SkySettings.defaults();
        assertTrue(settings.isEnabled());
        assertEquals(100, settings.brightnessPercent());
        assertEquals(1.0F, settings.brightnessFactor(), 0.0F);
        assertTrue(settings.isDimensionAllowed(0));
        assertTrue(settings.isEnabledFor(0));
        assertFalse(settings.isDimensionAllowed(1));
        assertFalse(settings.isDimensionAllowed(-1));
        assertFalse(settings.isDimensionAllowed(7));
        assertFalse(settings.isEnabledFor(1));
        assertArrayEquals(new int[] { 0 }, settings.dimensions());
    }

    @Test
    void dimensionListControlsAllowedDimensions() {
        SkySettings settings = new SkySettings(true, 80, new int[] { 0, -19, 7 });
        assertTrue(settings.isDimensionAllowed(0));
        assertTrue(settings.isDimensionAllowed(-19));
        assertTrue(settings.isDimensionAllowed(7));
        assertFalse(settings.isDimensionAllowed(1));
        assertFalse(settings.isDimensionAllowed(-20));
        assertEquals(0.8F, settings.brightnessFactor(), 1e-7F);
        assertArrayEquals(new int[] { 0, -19, 7 }, settings.dimensions());

        int[] copy = settings.dimensions();
        copy[0] = 99;
        assertTrue(settings.isDimensionAllowed(0), "dimensions must be copied");
        assertFalse(settings.isDimensionAllowed(99));
    }

    @Test
    void onOffAndBrightnessAreClamped() {
        SkySettings off = new SkySettings(false, 50, new int[] { 0 });
        assertFalse(off.isEnabled());
        assertFalse(off.isEnabledFor(0));
        assertEquals(0.5F, off.brightnessFactor(), 1e-7F);

        assertEquals(0, new SkySettings(true, -20, new int[] { 0 }).brightnessPercent());
        assertEquals(0.0F, new SkySettings(true, -20, new int[] { 0 }).brightnessFactor(), 0.0F);
        assertEquals(100, new SkySettings(true, 150, new int[] { 0 }).brightnessPercent());
        assertEquals(1.0F, new SkySettings(true, 150, new int[] { 0 }).brightnessFactor(), 0.0F);
        assertEquals(0.2F, new SkySettings(true, 20, new int[] { 0 }).brightnessFactor(), 1e-7F);
        assertEquals(0.4F, new SkySettings(true, 40, new int[] { 0 }).brightnessFactor(), 1e-7F);
        assertEquals(0.6F, new SkySettings(true, 60, new int[] { 0 }).brightnessFactor(), 1e-7F);
        assertEquals(0.8F, new SkySettings(true, 80, new int[] { 0 }).brightnessFactor(), 1e-7F);

        // Brightness 0 keeps the handler installed (it draws only the normal sky), matching the renderer check.
        assertTrue(new SkySettings(true, 0, new int[] { 0 }).isEnabledFor(0));
        SkySettings noDimensions = new SkySettings(true, 100, null);
        assertFalse(noDimensions.isDimensionAllowed(0));
        assertFalse(noDimensions.isEnabledFor(0));
    }
}
