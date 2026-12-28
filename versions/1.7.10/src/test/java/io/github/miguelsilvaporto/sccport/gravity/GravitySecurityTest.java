package io.github.miguelsilvaporto.sccport.gravity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;

/** Gravity Lift rides and the gravity tools ask the network rights when security is on. */
class GravitySecurityTest {

    private static final UUID OWNER = UUID.fromString("70000000-0000-0000-0000-000000000001");

    private ControllerConfig oldConfig;
    private GravityTestWorld world;
    private TileEntityCalculatorController controller;
    private GravityTestWorld.PlayerMP stranger;

    @BeforeEach
    void setUp() {
        oldConfig = ControllerConfig.get();
        ControllerConfig config = oldConfig.copy();
        config.setSecurity(true);
        config.setPower(false);
        ControllerConfig.setGlobal(config);
        GravityLift.clear();
        NetworkCache.clear();
        world = GravityTestWorld.create();
        world.lift(0, 10, 0);
        world.lift(0, 30, 0);
        controller = new TileEntityCalculatorController();
        controller.setOwner(OWNER, "Owner");
        world.put(1, 10, 0, new BlockCalculatorController(), controller);
        stranger = world.playerMP("Stranger", 0.5D, 11.0D, 0.5D);
        NetworkCache.clear();
    }

    @AfterEach
    void tearDown() {
        ControllerConfig.setGlobal(oldConfig);
        GravityLift.clear();
        NetworkCache.clear();
    }

    @Test
    void rideStartAsksForBuildAndCountsNoRideOrPowerWhenRefused() {
        assertFalse(GravityLift.start(stranger, 0, 10, 0, true));
        assertNull(GravityLift.rideOf(stranger.id), "refused rider got a ride");
        controller.trust(stranger.id, "Stranger", SccSecurity.Right.BUILD.bit());
        assertTrue(GravityLift.start(stranger, 0, 10, 0, true));
        assertNotNull(GravityLift.rideOf(stranger.id));
    }

    @Test
    void gravityToolsAskForBuildAroundASecuredNetwork() {
        assertFalse(GravityProtection.mayPlace(stranger, world, 0, 10, 0));
        assertFalse(GravityProtection.mayBreak(stranger, world, 0, 10, 0, GravityTestWorld.STONE, 0));
        assertFalse(GravityProtection.mayPlace(stranger.id, "Stranger", world, 0, 10, 0));
        assertTrue(GravityProtection.mayPlace(OWNER, "Owner", world, 0, 10, 0));
        controller.trust(stranger.id, "Stranger", SccSecurity.Right.BUILD.bit());
        assertTrue(GravityProtection.mayPlace(stranger, world, 0, 10, 0));
        assertTrue(GravityProtection.mayBreak(stranger, world, 0, 10, 0, GravityTestWorld.STONE, 0));
        assertTrue(GravityProtection.mayPlace(stranger.id, "Stranger", world, 0, 10, 0));
    }
}
