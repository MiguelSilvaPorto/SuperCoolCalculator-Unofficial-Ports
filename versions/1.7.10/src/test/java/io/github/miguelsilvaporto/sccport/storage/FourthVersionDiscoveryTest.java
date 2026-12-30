/*
 * Part of Super Cool Calculator (Unofficial Port).
 * The fourth-version blocks are discovered by cached networks when placed or removed.
 */
package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.accelerator.BlockJobAccelerator;
import io.github.miguelsilvaporto.sccport.accelerator.TileEntityJobAccelerator;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;
import io.github.miguelsilvaporto.sccport.wormhole.BlockWormholeGate;
import io.github.miguelsilvaporto.sccport.wormhole.TileEntityWormholeGate;

/** Placement and removal of the gate and accelerator invalidate the cached network view. */
class FourthVersionDiscoveryTest {

    @AfterEach
    void tearDown() {
        NetworkCache.clear();
    }

    private static FakeWorld networkWorld() {
        FakeWorld world = FakeWorld.create();
        world.put(1, 64, 0, new BlockCalculatorController(), 0, new TileEntityCalculatorController());
        world.put(0, 64, 0, new BlockCable(), BlockCable.META_CABLE, new TileEntityCable(true));
        NetworkCache.clear();
        return world;
    }

    @Test
    void gatePlacedBesideACachedNetworkIsDiscoveredAndRemovedAgain() {
        FakeWorld world = networkWorld();
        NetworkView before = NetworkCache.view(world, 0, 64, 0);
        assertFalse(before.hasSite(world, 2, 64, 0));

        BlockWormholeGate gate = new BlockWormholeGate();
        world.put(2, 64, 0, gate, 0, new TileEntityWormholeGate());
        gate.onBlockAdded(world, 2, 64, 0);
        NetworkView afterPlace = NetworkCache.view(world, 0, 64, 0);
        assertTrue(afterPlace.hasSite(world, 2, 64, 0), "a placed gate must be in the cached network");

        gate.breakBlock(world, 2, 64, 0, gate, 0);
        world.remove(2, 64, 0);
        NetworkView afterBreak = NetworkCache.view(world, 0, 64, 0);
        assertFalse(afterBreak.hasSite(world, 2, 64, 0), "a broken gate must leave the cached network");
    }

    @Test
    void acceleratorPlacedBesideACachedNetworkIsDiscoveredAndRemovedAgain() {
        FakeWorld world = networkWorld();
        NetworkView before = NetworkCache.view(world, 0, 64, 0);
        assertFalse(before.hasSite(world, 2, 64, 0));

        BlockJobAccelerator accelerator = new BlockJobAccelerator();
        world.put(2, 64, 0, accelerator, 0, new TileEntityJobAccelerator());
        accelerator.onBlockAdded(world, 2, 64, 0);
        NetworkView afterPlace = NetworkCache.view(world, 0, 64, 0);
        assertTrue(afterPlace.hasSite(world, 2, 64, 0), "a placed accelerator must be in the cached network");

        accelerator.breakBlock(world, 2, 64, 0, accelerator, 0);
        world.remove(2, 64, 0);
        NetworkView afterBreak = NetworkCache.view(world, 0, 64, 0);
        assertFalse(afterBreak.hasSite(world, 2, 64, 0), "a broken accelerator must leave the cached network");
    }
}
