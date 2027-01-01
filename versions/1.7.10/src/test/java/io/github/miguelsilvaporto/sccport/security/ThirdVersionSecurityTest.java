package io.github.miguelsilvaporto.sccport.security;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.gravity.BlockGravityLift;
import io.github.miguelsilvaporto.sccport.gravity.TileEntityGravityLift;
import io.github.miguelsilvaporto.sccport.processing.BlockProcessingCalculator;
import io.github.miguelsilvaporto.sccport.processing.MultiblockProbeMessage;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakePlayer;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Rights checks on the third-version additions and the cheap path when rights are off. */
class ThirdVersionSecurityTest {

    private static final UUID OWNER = UUID.fromString("30000000-0000-0000-0000-000000000001");
    private static final UUID STRANGER = UUID.fromString("30000000-0000-0000-0000-000000000002");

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

    private static TileEntityCalculatorController controller() {
        TileEntityCalculatorController controller = new TileEntityCalculatorController();
        controller.setOwner(OWNER, "Owner");
        return controller;
    }

    @Test
    void withRightsOffChecksDoNotScanOrSendAnything() {
        ControllerConfig off = oldConfig.copy();
        off.setSecurity(false);
        ControllerConfig.setGlobal(off);
        FakeWorld world = FakeWorld.create();
        world.put(0, 64, 0, new BlockCalculatorController(), 0, controller());
        world.put(1, 64, 0, new BlockCable(), BlockCable.META_CABLE, new TileEntityCable(true));
        FakePlayer stranger = FakePlayer.create(world, "Stranger", STRANGER.toString(), false)
            .at(1.5D, 65.0D, 0.5D);
        NetworkCache.clear();
        long misses = NetworkCache.misses();
        assertTrue(SccSecurity.check(stranger, world, 1, 64, 0, SccSecurity.Right.BUILD));
        assertTrue(SccSecurity.checkNear(stranger, world, 0, 64, 0, SccSecurity.Right.BUILD));
        assertTrue(SccSecurity.checkNear(stranger, world, 2, 64, 0, SccSecurity.Right.TAKE));
        assertTrue(stranger.messages.isEmpty());
        assertTrue(NetworkCache.misses() == misses, "security off still scanned the network");
    }

    @Test
    void gravityLiftActivationAsksForBuild() {
        FakeWorld world = FakeWorld.create();
        world.put(0, 10, 0, new BlockGravityLift(), 0, new TileEntityGravityLift());
        world.put(1, 10, 0, new BlockCalculatorController(), 0, controller());
        FakePlayer stranger = FakePlayer.create(world, "Stranger", STRANGER.toString(), false)
            .at(0.5D, 11.0D, 0.5D);
        BlockGravityLift block = new BlockGravityLift();
        assertTrue(block.onBlockActivated(world, 0, 10, 0, stranger, 1, 0.5F, 0.5F, 0.5F));
        assertTrue(stranger.actionBars.contains("scc.msg.security.denied"), "stranger got the lift status");
        stranger.actionBars.clear();
        ((TileEntityCalculatorController) world.getTileEntity(1, 10, 0))
            .trust(STRANGER, "Stranger", SccSecurity.Right.BUILD.bit());
        assertTrue(block.onBlockActivated(world, 0, 10, 0, stranger, 1, 0.5F, 0.5F, 0.5F));
        assertFalse(stranger.actionBars.contains("scc.msg.security.denied"), "trusted builder was refused");
    }

    @Test
    void multiblockProbeAsksForBuildNearTheNetwork() {
        FakeWorld world = FakeWorld.create();
        world.put(0, 64, 0, new BlockCalculatorController(), 0, controller());
        world.put(1, 64, 0, new BlockCable(), BlockCable.META_CABLE, new TileEntityCable(true));
        FakePlayer stranger = FakePlayer.create(world, "Stranger", STRANGER.toString(), false)
            .at(1.5D, 65.0D, 0.5D);
        stranger.inventory.currentItem = 0;
        stranger.inventory.mainInventory[0] = new ItemStack(
            new ItemBlock(new BlockProcessingCalculator(SccTier.BASIC)));
        MultiblockProbeMessage message = new MultiblockProbeMessage(1, 64, 0);
        new MultiblockProbeMessage.Handler().onMessage(message, SecurityTestSupport.context(stranger));
        assertTrue(stranger.actionBars.contains("scc.msg.security.denied"), "probe was answered without Build");
        stranger.actionBars.clear();
        ((TileEntityCalculatorController) world.getTileEntity(0, 64, 0))
            .trust(STRANGER, "Stranger", SccSecurity.Right.BUILD.bit());
        new MultiblockProbeMessage.Handler().onMessage(message, SecurityTestSupport.context(stranger));
        assertFalse(stranger.actionBars.contains("scc.msg.security.denied"), "trusted builder was refused");
    }
}
