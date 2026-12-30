/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Power groups of the fourth-version Job Accelerator and Wormhole Gate.
 */
package io.github.miguelsilvaporto.sccport.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.accelerator.BlockJobAccelerator;
import io.github.miguelsilvaporto.sccport.accelerator.TileEntityJobAccelerator;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.wormhole.BlockWormholeGate;
import io.github.miguelsilvaporto.sccport.wormhole.TileEntityWormholeGate;

/** The controller breakdown counts the new parts in their power groups. */
class FourthVersionPowerGroupTest {

    private ControllerConfig oldConfig;

    @BeforeEach
    void setUp() {
        oldConfig = ControllerConfig.get();
        ControllerConfig config = oldConfig.copy();
        config.setPower(true);
        config.setRequireController(false);
        ControllerConfig.setGlobal(config);
        NetworkCache.clear();
    }

    @AfterEach
    void tearDown() {
        ControllerConfig.setGlobal(oldConfig);
        NetworkCache.clear();
    }

    @Test
    void rawCostsAndControllerGroupsIncludeGateAndAccelerator() {
        assertEquals(JobAcceleratorsCost(), ControllerHooks.rawCost(new BlockJobAccelerator()));
        assertEquals(300, ControllerHooks.rawCost(new BlockWormholeGate()));

        FakeWorld world = FakeWorld.create();
        TileEntityCalculatorController controller = new TileEntityCalculatorController();
        world.put(1, 64, 0, new BlockCalculatorController(), 0, controller);
        world.put(0, 64, 0, new BlockCable(), BlockCable.META_CABLE, new TileEntityCable(true));
        world.put(2, 64, 0, new BlockJobAccelerator(), 0, new TileEntityJobAccelerator());
        world.put(3, 64, 0, new BlockWormholeGate(), 0, new TileEntityWormholeGate());
        NetworkCache.clear();
        controller.updateEntity();
        String groups = controller.groupBreakdown();
        assertTrue(groups.contains("accelerators\t1\t500"), "accelerator group missing in " + groups);
        assertTrue(groups.contains("other\t2\t300"), "gate group missing in " + groups);
    }

    private static int JobAcceleratorsCost() {
        return io.github.miguelsilvaporto.sccport.accelerator.JobAccelerators.RAW_COST_HUNDREDTHS;
    }
}
