package io.github.miguelsilvaporto.sccport.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController;

/** Start/stop rules of the drill_whir and network_hum loops as plain logic. */
class LoopRulesTest {

    @Test
    void networkHumStartsOnlyForActiveNearbyControllerAndContinuesUntilStopRange() {
        assertFalse(LoopRules.networkHumSetting(true, false, false), "networkHum defaults off");
        assertTrue(LoopRules.networkHumSetting(true, true, false));
        assertFalse(LoopRules.networkHumSetting(false, true, false));
        assertFalse(LoopRules.networkHumSetting(true, true, true));
        assertTrue(LoopRules.humStartable(true, true, true, 256.0D, false, 0));
        assertFalse(LoopRules.humStartable(true, true, true, 256.01D, false, 0));
        assertFalse(LoopRules.humStartable(true, true, false, 4.0D, false, 0), "block broken/offline");
        assertFalse(LoopRules.humStartable(true, false, true, 4.0D, false, 0), "chunk unloaded");
        assertFalse(LoopRules.humStartable(false, true, true, 4.0D, false, 0), "setting off");
        assertFalse(LoopRules.humStartable(true, true, true, 4.0D, true, 0), "never two for one source");
        assertFalse(LoopRules.humStartable(true, true, true, 4.0D, false, LoopRules.HUM_MAX), "at most three");

        assertTrue(LoopRules.humContinues(true, true, true, 576.0D));
        assertFalse(LoopRules.humContinues(true, true, true, 576.01D));
        assertFalse(LoopRules.humContinues(true, true, false, 1.0D), "block breaks/offline");
        assertFalse(LoopRules.humContinues(true, false, true, 1.0D), "chunk unloads");
        assertFalse(LoopRules.humContinues(false, true, true, 1.0D), "setting off");
    }

    @Test
    void drillWhirStartsAndStopsAsTheOriginalRulesSay() {
        assertTrue(LoopRules.drillSpinning(true, true));
        assertFalse(LoopRules.drillSpinning(true, false));
        assertFalse(LoopRules.drillSpinning(false, true));
        assertTrue(LoopRules.drillWhirSetting(true, false));
        assertFalse(LoopRules.drillWhirSetting(false, false));
        assertFalse(LoopRules.drillWhirSetting(true, true));

        assertTrue(LoopRules.drillLoopStartable(true, true, 0.001F, false, 576.0D));
        assertFalse(LoopRules.drillLoopStartable(true, true, 0.001F, false, 576.01D));
        assertFalse(LoopRules.drillLoopStartable(true, true, 0.0F, false, 4.0D));
        assertFalse(LoopRules.drillLoopStartable(true, false, 0.02F, false, 4.0D), "item put away");
        assertFalse(LoopRules.drillLoopStartable(true, true, 0.02F, true, 4.0D), "never two for one source");
        assertFalse(LoopRules.drillLoopStartable(false, true, 0.02F, false, 4.0D), "setting off");

        assertTrue(LoopRules.drillLoopContinues(true, true, 0.02F, true));
        assertFalse(LoopRules.drillLoopContinues(true, false, 0.02F, true), "item put away stops at once");
        assertFalse(LoopRules.drillLoopContinues(true, true, 0.0F, true), "spin reached zero");
        assertFalse(LoopRules.drillLoopContinues(true, true, 0.02F, false), "entity removed");
        assertFalse(LoopRules.drillLoopContinues(false, true, 0.02F, true), "setting off");
    }

    @Test
    void drillLoopVolumeAndPitchFollowTheOriginalFormulas() {
        assertEquals(0.01F, LoopRules.DRILL_START_VOLUME, 1.0E-6F);
        assertEquals(0.5F, LoopRules.DRILL_START_PITCH, 1.0E-6F);
        assertEquals(0.08F, LoopRules.drillVolume(0.0F), 1.0E-6F);
        assertEquals(0.58F, LoopRules.drillVolume(LoopRules.SPIN_MAX), 1.0E-6F);
        assertEquals(0.55F, LoopRules.drillPitch(0.0F, 0.0F), 1.0E-6F);
        assertEquals(1.25F, LoopRules.drillPitch(LoopRules.SPIN_MAX, 1.0F), 1.0E-6F);
        assertEquals(0.55F + 0.55F * 0.5F + 0.15F * 0.4F, LoopRules.drillPitch(0.0125F, 0.4F), 1.0E-6F);
    }

    @Test
    void controllerActiveBitMatchesTheMetadataActiveState() {
        assertEquals(1, BlockCalculatorController.withActive(0, true));
        assertTrue(BlockCalculatorController.isActive(BlockCalculatorController.withActive(0, true)));
        assertEquals(0, BlockCalculatorController.withActive(1, false));
        assertFalse(BlockCalculatorController.isActive(BlockCalculatorController.withActive(1, false)));
        assertEquals(8, BlockCalculatorController.withActive(9, false) & ~1);
        assertEquals(9, BlockCalculatorController.withActive(8, true));
    }
}
