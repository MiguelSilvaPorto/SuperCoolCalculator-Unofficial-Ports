/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Load shedding: block-to-group classification, as the original.
 */
package io.github.miguelsilvaporto.sccport.controller;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.accelerator.BlockJobAccelerator;
import io.github.miguelsilvaporto.sccport.accelerator.TileEntityJobAccelerator;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.crafter.BlockCalculationCrafter;
import io.github.miguelsilvaporto.sccport.crafter.TileEntityCalculationCrafter;
import io.github.miguelsilvaporto.sccport.distributor.BlockStellarDistributor;
import io.github.miguelsilvaporto.sccport.distributor.TileEntityStellarDistributor;
import io.github.miguelsilvaporto.sccport.forge.BlockStarForge;
import io.github.miguelsilvaporto.sccport.forge.TileEntityStarForge;
import io.github.miguelsilvaporto.sccport.processing.BlockProcessingCalculator;
import io.github.miguelsilvaporto.sccport.processing.TileEntityProcessingCalculator;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;
import io.github.miguelsilvaporto.sccport.sky.BlockSkyHarvester;
import io.github.miguelsilvaporto.sccport.sky.TileEntitySkyHarvester;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.terminal.BlockNetworkAntenna;
import io.github.miguelsilvaporto.sccport.terminal.BlockWirelessTransmitter;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityNetworkAntenna;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityWirelessTransmitter;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.wormhole.BlockWormholeGate;
import io.github.miguelsilvaporto.sccport.wormhole.TileEntityWormholeGate;

/** Blocks are counted in the same groups as the original. */
class PowerGroupClassificationTest {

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
    void classifiesBlocksIntoOriginalGroups() {
        FakeWorld world = FakeWorld.create();
        TileEntityCalculatorController controller = new TileEntityCalculatorController();
        world.put(1, 64, 0, new BlockCalculatorController(), 0, controller);
        world.put(0, 64, 0, new BlockCable(), BlockCable.META_CABLE, new TileEntityCable(true));
        world.put(2, 64, 0, new BlockWirelessTransmitter(), 0, new TileEntityWirelessTransmitter());
        world.put(3, 64, 0, new BlockNetworkAntenna(), 0, new TileEntityNetworkAntenna());
        world.put(4, 64, 0, new BlockCalculationCrafter(SccTier.BASIC), 0, new TileEntityCalculationCrafter());
        world.put(5, 64, 0, new BlockJobAccelerator(), 0, new TileEntityJobAccelerator());
        world.put(6, 64, 0, new BlockProcessingCalculator(SccTier.BASIC), 0, new TileEntityProcessingCalculator());
        world.put(7, 64, 0, new BlockSkyHarvester(), 0, new TileEntitySkyHarvester());
        world.put(8, 64, 0, new BlockStellarDistributor(SccTier.BASIC), 0, new TileEntityStellarDistributor());
        world.put(9, 64, 0, new BlockStarForge(), 0, new TileEntityStarForge());
        world.put(10, 64, 0, new BlockWormholeGate(), 0, new TileEntityWormholeGate());
        NetworkCache.clear();
        controller.updateEntity();

        String groups = controller.groupBreakdown();
        assertTrue(groups.contains("cables\t"), "cables missing: " + groups);
        assertTrue(groups.contains("wireless\t"), "wireless missing: " + groups);
        assertTrue(groups.contains("crafters\t"), "crafters missing: " + groups);
        assertTrue(groups.contains("accelerators\t"), "accelerators missing: " + groups);
        assertTrue(groups.contains("machines\t"), "machines missing: " + groups);
        assertTrue(groups.contains("harvesters\t"), "harvesters missing: " + groups);
        assertTrue(groups.contains("distributor\t"), "distributor missing: " + groups);
        assertTrue(groups.contains("other\t"), "other missing: " + groups);
        // Star Forge has no base FE cost in the original, so it may not appear in the cost breakdown.
        assertTrue(
            !groups.contains("machines\t3\t"),
            "wireless/harvester/distributor should not be in machines: " + groups);
    }
}
