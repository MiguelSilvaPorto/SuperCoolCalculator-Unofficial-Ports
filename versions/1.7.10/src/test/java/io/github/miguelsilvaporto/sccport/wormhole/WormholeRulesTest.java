package io.github.miguelsilvaporto.sccport.wormhole;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;

class WormholeRulesTest {

    @Test
    void distanceIsRoundedEuclidiansAndMinusOneAcrossDimensions() {
        assertEquals(0, WormholeRules.distance(0, 0, 64, 0, 0, 0, 64, 0));
        assertEquals(5, WormholeRules.distance(0, 0, 64, 0, 0, 3, 68, 0));
        assertEquals(2, WormholeRules.distance(0, 0, 64, 0, 0, 2, 64, 0));
        assertEquals(-1, WormholeRules.distance(0, 0, 64, 0, -1, 0, 64, 0));
        assertEquals(-1, WormholeRules.distance(0, 0, 64, 0, 1, 0, 64, 0));
    }

    @Test
    void gateCostsUseTheOriginalFormulas() {
        ControllerConfig config = new ControllerConfig();
        assertEquals(1000L, WormholeRules.gateCost(config, 0, 0, 64, 0, 0, 0, 64, 0));
        assertEquals(1020L, WormholeRules.gateCost(config, 0, 0, 64, 0, 0, 2, 64, 0));
        assertEquals(1050L, WormholeRules.gateCost(config, 0, 0, 64, 0, 0, 5, 64, 0));
        assertEquals(50000L, WormholeRules.gateCost(config, 0, 0, 64, 0, -1, 100, 70, 200));

        config.setWormholeBase(25);
        config.setWormholePerBlock(7);
        config.setWormholeDimension(1234);
        assertEquals(25 + 7 * 5, WormholeRules.gateCost(config, 0, 0, 64, 0, 0, 5, 64, 0));
        assertEquals(1234L, WormholeRules.gateCost(config, 0, 0, 64, 0, 1, 0, 0, 0));

        config.setPowerFactor(50);
        assertEquals((25 + 7 * 5) * 50L / 100L, WormholeRules.gateCost(config, 0, 0, 64, 0, 0, 5, 64, 0));
        config.setPower(false);
        assertEquals(0L, WormholeRules.gateCost(config, 0, 0, 64, 0, 0, 5, 64, 0));
        assertEquals(0L, WormholeRules.gateCost(null, 0, 0, 64, 0, 0, 5, 64, 0));
    }

    @Test
    void remoteCostPercentAppliesWithoutOverflow() {
        ControllerConfig config = new ControllerConfig();
        config.setWormholeBase(1000);
        config.setWormholePerBlock(10);
        long gate = WormholeRules.gateCost(config, 0, 0, 64, 0, 0, 10, 64, 0);
        assertEquals(1100L, gate);
        assertEquals(1650L, WormholeRules.remoteCost(config, gate));
        config.setWormholeRemoteCost(150);
        assertEquals(1650L, WormholeRules.remoteCost(config, gate));
        config.setWormholeRemoteCost(200);
        assertEquals(2200L, WormholeRules.remoteCost(config, gate));
        config.setWormholeRemoteCost(0);
        assertEquals(0L, WormholeRules.remoteCost(config, gate));
        assertEquals(Long.MAX_VALUE, WormholeRules.percent(Long.MAX_VALUE, 200));
        assertEquals(0L, WormholeRules.percent(-10L, 200));
        assertEquals(0L, WormholeRules.percent(10L, -1));
    }

    @Test
    void cooldownIsClampedToConfiguredSeconds() {
        assertEquals(0, WormholeRules.cooldownTicks(100L, 100L, 5));
        assertEquals(0, WormholeRules.cooldownTicks(90L, 100L, 5));
        assertEquals(40, WormholeRules.cooldownTicks(140L, 100L, 5));
        assertEquals(100, WormholeRules.cooldownTicks(10_000L, 100L, 5));
        assertEquals(0, WormholeRules.cooldownTicks(10_000L, 100L, 0));
        assertEquals(0, WormholeRules.cooldownSeconds(0));
        assertEquals(1, WormholeRules.cooldownSeconds(1));
        assertEquals(1, WormholeRules.cooldownSeconds(20));
        assertEquals(2, WormholeRules.cooldownSeconds(21));
    }

    @Test
    void forbiddenDimensionsDefaultToGalacticraftAndGtnhRocketDimensions() {
        ControllerConfig config = new ControllerConfig();
        for (int blocked : new int[] { -28, -29, -30, -31, -32 }) {
            assertTrue(WormholeRules.departureForbidden(config, blocked), "dim " + blocked);
            assertTrue(WormholeRules.targetForbidden(config, blocked), "dim " + blocked);
            assertTrue(WormholeRules.departureForbidden(config, blocked), "dim " + blocked);
        }
        assertFalse(WormholeRules.departureForbidden(config, 0));
        assertFalse(WormholeRules.departureForbidden(config, -1));
        assertFalse(WormholeRules.departureForbidden(config, 1));

        config.setWormholeBlockedDimensions(new int[] { 7, -28 });
        assertTrue(WormholeRules.departureForbidden(config, 7));
        assertTrue(WormholeRules.targetForbidden(config, -28));
        assertFalse(WormholeRules.departureForbidden(config, -29));
        assertFalse(WormholeRules.departureForbidden(config, 0));

        config.setWormholeBlockedDimensions(new int[0]);
        assertFalse(WormholeRules.departureForbidden(config, 7));
        assertFalse(WormholeRules.departureForbidden(config, -28));
        assertFalse(WormholeRules.departureForbidden(null, -28));
    }

    @Test
    void costForJumpChoosesGateOrRemotePrice() {
        ControllerConfig config = new ControllerConfig();
        assertEquals(1020L, WormholeRules.costForJump(config, 0, 0, 64, 0, 0, 2, 64, 0, false));
        assertEquals(1530L, WormholeRules.costForJump(config, 0, 0, 64, 0, 0, 2, 64, 0, true));
        assertEquals(50000L, WormholeRules.costForJump(config, 0, 0, 64, 0, -1, 0, 64, 0, false));
        assertEquals(75000L, WormholeRules.costForJump(config, 0, 0, 64, 0, -1, 0, 64, 0, true));
    }

    @Test
    void blockedDimensionsParserDeduplicatesAndClamps() {
        ControllerConfig parsed = new ControllerConfig();
        parsed.setWormholeBlockedDimensions(ControllerConfig.parseDimensions(" 5, -28 ;5 "));
        assertEquals("[5, -28]", Arrays.toString(parsed.wormholeBlockedDimensions()));
        assertEquals("-28,5", ControllerConfig.showDimensions(ControllerConfig.parseDimensions(" -28 5 ")));
        assertEquals("none", ControllerConfig.showDimensions(ControllerConfig.parseDimensions(" off ")));
        assertEquals(0, ControllerConfig.parseDimensions(" none ").length);
        assertEquals(null, ControllerConfig.parseDimensions("1,x"));
        assertEquals(
            null,
            ControllerConfig.parseDimensions(
                "1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17 18 19 20 21 22 23 24 25 26 27 28 29 30 31 32 33 34 35 36 37 38 39 40 41 42 43 44 45 46 47 48 49 50 51 52 53 54 55 56 57 58 59 60 61 62 63 64 65"));
        ControllerConfig config = new ControllerConfig();
        config.setWormholeBlockedDimensions(new int[] { 5, 5, -28, 5 });
        assertEquals("[5, -28]", Arrays.toString(config.wormholeBlockedDimensions()));
        assertEquals("-28", ControllerConfig.showDimensions(new int[] { -28 }));
        assertEquals("none", ControllerConfig.showDimensions(new int[0]));
        int[] many = new int[ControllerConfig.MAX_WORMHOLE_BLOCKED_DIMENSIONS + 10];
        for (int i = 0; i < many.length; i++) {
            many[i] = i - 20;
        }
        config.setWormholeBlockedDimensions(many);
        assertEquals(ControllerConfig.MAX_WORMHOLE_BLOCKED_DIMENSIONS, config.wormholeBlockedDimensions().length);
        config.setWormholeBlockedDimensions(null);
        assertEquals(0, config.wormholeBlockedDimensions().length);
    }
}
