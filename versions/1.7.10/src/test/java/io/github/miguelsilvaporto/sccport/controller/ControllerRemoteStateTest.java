package io.github.miguelsilvaporto.sccport.controller;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

/** The window must get both: whether power mode is on, and the list of what uses power. */
class ControllerRemoteStateTest {

    @Test
    void powerModeSurvivesTheTripToTheWindow() {
        TileEntityCalculatorController from = new TileEntityCalculatorController();
        NBTTagCompound state = from.remoteState();
        for (boolean on : new boolean[] { true, false }) {
            state.setBoolean("CPower", on);
            TileEntityCalculatorController shown = new TileEntityCalculatorController();
            shown.readRemoteState(state);
            if (on) {
                assertTrue(shown.powerEnabled());
            } else {
                assertFalse(shown.powerEnabled());
            }
        }
        assertTrue(
            state.getTag("CPower")
                .getId() == 1);
        assertTrue(state.hasKey("CLedger", 10));
    }
}
