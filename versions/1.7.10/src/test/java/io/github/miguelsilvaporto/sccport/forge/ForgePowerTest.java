package io.github.miguelsilvaporto.sccport.forge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerEnergy;

class ForgePowerTest {

    @Test
    void scanPositionsCoverUnderTheCoreAndEveryFrameNeighbor() {
        int[][] positions = ForgePower.scanPositions(10, 64, 20);
        java.util.Set<String> keys = new java.util.HashSet<String>();
        for (int[] position : positions) {
            assertTrue(keys.add(position[0] + "," + position[1] + "," + position[2]), "duplicate position");
        }
        assertTrue(keys.contains("10,63,20"), "cable under the core must be scanned");
        assertTrue(keys.contains("12,64,20"), "cable on the east side of frame (11,64,20) must be scanned");
        assertTrue(keys.contains("9,64,20"), "cable on the west side of frame (11,64,20) must be scanned");
        assertTrue(keys.contains("11,65,20"), "cable above frame (11,64,20) must be scanned");
        assertTrue(keys.contains("11,63,20"), "cable below frame (11,64,20) must be scanned");
        assertTrue(keys.contains("11,64,21"), "cable north of frame (11,64,20) must be scanned");
        assertTrue(keys.contains("11,64,19"), "cable south of frame (11,64,20) must be scanned");
        assertTrue(positions.length > 20);
    }

    @Test
    void drawUsesControllerSpareEnergyAndKeepsReserve() {
        ControllerEnergy energy = new ControllerEnergy();
        assertEquals(4_000_000, energy.capacity());
        energy.setStored(1_000_000L);

        ForgePower.Draw simulated = ForgePower.drawControllers(Collections.singletonList(energy), 600_000L, true);
        assertTrue(simulated.hasController());
        assertEquals(600_000L, simulated.drawn());
        assertEquals(1_000_000L, energy.stored(), "simulate must not consume");

        ForgePower.Draw real = ForgePower.drawControllers(Collections.singletonList(energy), 600_000L, false);
        assertTrue(real.hasController());
        assertEquals(600_000L, real.drawn());
        assertEquals(400_000L, energy.stored(), "10% reserve must stay");

        ForgePower.Draw empty = ForgePower.drawControllers(Collections.singletonList(energy), 500_000L, false);
        assertTrue(empty.hasController());
        assertEquals(0L, empty.drawn());
        assertEquals(400_000L, energy.stored());

        ForgePower.Draw zeroWant = ForgePower.drawControllers(Collections.singletonList(energy), 0L, false);
        assertTrue(zeroWant.hasController());
        assertEquals(0L, zeroWant.drawn());
    }

    @Test
    void drawSplitsAcrossControllersAndReportsNoController() {
        ControllerEnergy first = new ControllerEnergy();
        first.setStored(1_000_000L);
        ControllerEnergy second = new ControllerEnergy();
        second.setStored(4_000_000L);

        ForgePower.Draw both = ForgePower.drawControllers(Arrays.asList(first, second), 1_000_000L, false);
        assertTrue(both.hasController());
        assertEquals(1_000_000L, both.drawn());
        assertEquals(400_000L, first.stored());
        assertEquals(3_600_000L, second.stored(), "second controller supplies 400k after the first 600k");

        ForgePower.Draw none = ForgePower.drawControllers(Collections.<ControllerEnergy>emptyList(), 100L, false);
        assertFalse(none.hasController());
        assertEquals(0L, none.drawn());
        assertFalse(
            ForgePower.drawControllers(null, 100L, false)
                .hasController());
        assertFalse(
            ForgePower.draw(null, 0, 0, 0, 100L, false)
                .hasController());
        assertTrue(
            ForgePower.collect(null, 0, 0, 0)
                .isEmpty());
        assertEquals(0L, new ForgePower.Draw(-5L, false).drawn());
    }
}
