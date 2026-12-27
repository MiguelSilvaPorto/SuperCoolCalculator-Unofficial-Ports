package io.github.miguelsilvaporto.sccport.sky;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SkyInstallPolicyTest {

    @Test
    void installsOnlyInAllowedDimensionsWithoutForeignRenderer() {
        SkySettings defaults = SkySettings.defaults();
        assertTrue(SkyInstallPolicy.canInstall(false, defaults, 0, false));
        assertFalse(SkyInstallPolicy.canInstall(false, defaults, 1, false));
        assertFalse(SkyInstallPolicy.canInstall(false, defaults, -1, false));
        assertFalse(SkyInstallPolicy.canInstall(false, defaults, 0, true));

        SkySettings custom = new SkySettings(true, 80, new int[] { 0, -19, 7 });
        assertTrue(SkyInstallPolicy.canInstall(false, custom, 0, false));
        assertTrue(SkyInstallPolicy.canInstall(false, custom, -19, false));
        assertTrue(SkyInstallPolicy.canInstall(false, custom, 7, false));
        assertFalse(SkyInstallPolicy.canInstall(false, custom, 1, false));
        assertFalse(SkyInstallPolicy.canInstall(false, custom, 7, true));
    }

    @Test
    void disabledOrFailedSkyIsNeverInstalled() {
        SkySettings defaults = SkySettings.defaults();
        assertFalse(SkyInstallPolicy.canInstall(false, new SkySettings(false, 100, new int[] { 0 }), 0, false));
        assertFalse(SkyInstallPolicy.canInstall(true, defaults, 0, false));
        assertFalse(SkyInstallPolicy.canInstall(true, new SkySettings(true, 100, new int[] { 0 }), 0, false));
        assertFalse(SkyInstallPolicy.canInstall(false, null, 0, false));
    }
}
