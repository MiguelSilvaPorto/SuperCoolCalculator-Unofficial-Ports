/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Rights of the fourth-version Job Accelerator and Wormhole Gate.
 */
package io.github.miguelsilvaporto.sccport.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.accelerator.BlockJobAccelerator;
import io.github.miguelsilvaporto.sccport.accelerator.ItemJobAccelerator;
import io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakePlayer;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.wormhole.BlockWormholeGate;
import io.github.miguelsilvaporto.sccport.wormhole.ItemWormholeGate;

/** The fourth-version blocks ask for BUILD when placed beside a secured network. */
class FourthVersionSecurityTest {

    private static final UUID OWNER = UUID.fromString("90000000-0000-0000-0000-000000000001");
    private static final UUID STRANGER = UUID.fromString("90000000-0000-0000-0000-000000000002");

    private ControllerConfig oldConfig;

    @BeforeEach
    void setUp() {
        oldConfig = ControllerConfig.get();
        ControllerConfig config = oldConfig.copy();
        config.setSecurity(true);
        ControllerConfig.setGlobal(config);
        NetworkCache.clear();
    }

    @AfterEach
    void tearDown() {
        ControllerConfig.setGlobal(oldConfig);
        NetworkCache.clear();
    }

    private static FakeWorld securedWorld() {
        FakeWorld world = FakeWorld.create();
        TileEntityCalculatorController controller = new TileEntityCalculatorController();
        controller.setOwner(OWNER, "Owner");
        world.put(1, 64, 0, new BlockCalculatorController(), 0, controller);
        return world;
    }

    @Test
    void placingAJobAcceleratorAsksForBuildBesideASecuredNetwork() {
        FakeWorld world = securedWorld();
        BlockJobAccelerator block = new BlockJobAccelerator();
        ItemJobAccelerator item = new ItemJobAccelerator(block);
        ItemStack stack = new ItemStack(item, 1, 0);
        FakePlayer stranger = FakePlayer.create(world, "Stranger", STRANGER.toString(), false)
            .at(0.5D, 65.0D, 0.5D);
        assertFalse(item.placeBlockAt(stack, stranger, world, 0, 64, 0, 1, 0.5F, 0.5F, 0.5F, 0));
        assertEquals(world.air, world.getBlock(0, 64, 0), "a refused accelerator place changed the world");
        assertTrue(stranger.actionBars.contains("scc.msg.security.denied"));
        assertTrue(stranger.messages.isEmpty());
        ((TileEntityCalculatorController) world.getTileEntity(1, 64, 0))
            .trust(STRANGER, "Stranger", SccSecurity.Right.BUILD.bit());
        assertTrue(item.placeBlockAt(stack, stranger, world, 0, 64, 0, 1, 0.5F, 0.5F, 0.5F, 0));
        assertEquals(block, world.getBlock(0, 64, 0));
    }

    @Test
    void placingAWormholeGateAsksForBuildBesideASecuredNetwork() {
        FakeWorld world = securedWorld();
        BlockWormholeGate block = new BlockWormholeGate();
        ItemWormholeGate item = new ItemWormholeGate(block);
        ItemStack stack = new ItemStack(item, 1, 0);
        FakePlayer stranger = FakePlayer.create(world, "Stranger", STRANGER.toString(), false)
            .at(0.5D, 65.0D, 0.5D);
        assertFalse(item.placeBlockAt(stack, stranger, world, 0, 64, 0, 1, 0.5F, 0.5F, 0.5F, 0));
        assertEquals(world.air, world.getBlock(0, 64, 0), "a refused gate place changed the world");
        assertTrue(stranger.actionBars.contains("scc.msg.security.denied"));
        assertTrue(stranger.messages.isEmpty());
        ((TileEntityCalculatorController) world.getTileEntity(1, 64, 0))
            .trust(STRANGER, "Stranger", SccSecurity.Right.BUILD.bit());
        assertTrue(item.placeBlockAt(stack, stranger, world, 0, 64, 0, 1, 0.5F, 0.5F, 0.5F, 0));
        assertEquals(block, world.getBlock(0, 64, 0));
    }
}
