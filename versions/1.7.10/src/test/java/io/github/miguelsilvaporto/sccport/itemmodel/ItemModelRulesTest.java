package io.github.miguelsilvaporto.sccport.itemmodel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ItemModelRulesTest {

    @Test
    void terminalOpenEasesByAQuarterPerTickAndClamps() {
        assertEquals(0.25F, ItemModelRules.easeOpen(0.0F, true), 1.0E-6F);
        assertEquals(0.5F, ItemModelRules.easeOpen(0.25F, true), 1.0E-6F);
        assertEquals(1.0F, ItemModelRules.easeOpen(0.9F, true), 1.0E-6F);
        assertEquals(0.75F, ItemModelRules.easeOpen(1.0F, false), 1.0E-6F);
        assertEquals(0.0F, ItemModelRules.easeOpen(0.1F, false), 1.0E-6F);
    }

    @Test
    void wrenchSpinValuesFollowThreeTickPhases() {
        assertEquals(0.25F, ItemModelRules.wrenchSpin(0L), 1.0E-6F);
        assertEquals(0.25F, ItemModelRules.wrenchSpin(2L), 1.0E-6F);
        assertEquals(0.5F, ItemModelRules.wrenchSpin(3L), 1.0E-6F);
        assertEquals(0.5F, ItemModelRules.wrenchSpin(5L), 1.0E-6F);
        assertEquals(0.75F, ItemModelRules.wrenchSpin(6L), 1.0E-6F);
        assertEquals(0.75F, ItemModelRules.wrenchSpin(8L), 1.0E-6F);
        assertEquals(0.0F, ItemModelRules.wrenchSpin(9L), 1.0E-6F);
        assertEquals(0.0F, ItemModelRules.wrenchSpin(11L), 1.0E-6F);
        assertEquals(0.0F, ItemModelRules.wrenchSpin(12L), 1.0E-6F);
        assertEquals(0.0F, ItemModelRules.wrenchSpin(-1L), 1.0E-6F);
    }

    @Test
    void bladeIgniteIsFullFor90msThenHalfUntil180ms() {
        assertEquals(1.0F, ItemModelRules.igniteStage(0L), 1.0E-6F);
        assertEquals(1.0F, ItemModelRules.igniteStage(89L), 1.0E-6F);
        assertEquals(0.5F, ItemModelRules.igniteStage(90L), 1.0E-6F);
        assertEquals(0.5F, ItemModelRules.igniteStage(179L), 1.0E-6F);
        assertEquals(0.0F, ItemModelRules.igniteStage(180L), 1.0E-6F);
    }

    @Test
    void bowPullIsUsedTicksOverDrawTicks() {
        assertEquals(0.0F, ItemModelRules.bowPull(0, 16), 1.0E-6F);
        assertEquals(0.5F, ItemModelRules.bowPull(8, 16), 1.0E-6F);
        assertEquals(1.0F, ItemModelRules.bowPull(16, 16), 1.0E-6F);
        assertEquals(0.0F, ItemModelRules.bowPull(5, 0), 1.0E-6F);
    }

    @Test
    void drillSpinAndHeatMatchGearLookConstants() {
        DrillSpinState state = new DrillSpinState();
        state.last = 1000L;
        // dt 100 ms active: speed 0.01, phase 1.0, heat 0.0667 -> frame 2 -> 2/8 = 0.25
        assertEquals(0.25F, state.property(1100L, true), 1.0E-5F);
        assertEquals(0.0100000005F, state.speed, 1.0E-6F);
        assertEquals(1.0F, state.phase, 1.0E-4F);
        assertEquals(100.0F / 1500.0F, state.heat, 1.0E-5F);

        // Hot frame: heat above 0.6 adds 4 to the frame number.
        state.last = 2000L;
        state.speed = 0.02F;
        state.phase = 0.0F;
        state.heat = 0.7F;
        assertEquals(5.0F / 8.0F, state.property(2000L, true), 1.0E-5F);

        // Idle decay: speed decreases by 4.1666666e-5 * dt and heat goes down by dt/2000.
        state.last = 3000L;
        assertEquals(6.0F / 8.0F, state.property(3100L, false), 1.0E-5F);
        assertEquals(0.02F - 4.1666666E-5F * 100.0F, state.speed, 1.0E-6F);
        assertEquals(0.7F - 100.0F / 2000.0F, state.heat, 1.0E-5F);

        // Eventually idle reaches speed 0 -> frame 0.
        state.speed = 0.001F;
        state.heat = 0.0F;
        state.last = 4000L;
        assertEquals(0.0F, state.property(5000L, false), 1.0E-6F);
    }
}
