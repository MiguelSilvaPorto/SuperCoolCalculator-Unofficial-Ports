package io.github.miguelsilvaporto.sccport.wormhole;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityWirelessReceiver;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityWirelessTransmitter;

class WormholeNetworksTest extends WormholeTestBase {

    private static final class Bridge {

        final WormholeTestWorld overworld = WormholeTestWorld.create(0);
        final WormholeTestWorld target = WormholeTestWorld.create(-1);
        final TileEntityWirelessTransmitter transmitter = new TileEntityWirelessTransmitter();
        final TileEntityWirelessReceiver receiver = new TileEntityWirelessReceiver();
        final WormholeNetworks.Visit visit;

        Bridge(boolean dimensional) {
            overworld.putGate(0, GATE_Y, 0, 0);
            overworld.putController(1, GATE_Y, 0, 100_000);
            overworld.putTile(2, GATE_Y, 0, WormholeTestWorld.TRANSMITTER, 0, transmitter);
            target.putTile(0, 70, 0, WormholeTestWorld.RECEIVER, 0, receiver);
            target.putGate(1, 70, 0, 0);
            target.putController(2, 70, 0, 100_000);
            if (dimensional) {
                assertTrue(transmitter.addDimensionalUpgrade());
            }
            receiver.link(2, GATE_Y, 0, 0);
            assertTrue(transmitter.rememberReceiver(-1, 0, 70, 0));
            WormholeNetworks.worldLookup = (current, dimension) -> {
                if (dimension == 0) {
                    return overworld;
                }
                if (dimension == -1) {
                    return target;
                }
                return null;
            };
            NetworkCache.clear();
            visit = WormholeNetworks.visit(overworld, 0, GATE_Y, 0);
        }
    }

    @Test
    void dimensionalWirelessBridgeJoinsBothWorldsIntoOneNetwork() {
        smallControllerConfig();
        Bridge bridge = new Bridge(true);
        assertEquals(
            2,
            bridge.visit.segments()
                .size());
        assertEquals(
            2,
            bridge.visit.controllers()
                .size());
        assertTrue(bridge.visit.online());
        assertFalse(
            bridge.visit.networkKey()
                .isEmpty());
        List<WormholeDestination> destinations = WormholeTravel
            .destinations(bridge.overworld, bridge.visit, 0, 0, GATE_Y, 0, false, 100, ControllerConfig.get());
        WormholeDestination found = null;
        for (WormholeDestination each : destinations) {
            if (each.isAt(-1, 1, 70, 0)) {
                found = each;
            }
        }
        assertTrue(found != null, "target gate across the wireless bridge must be listed");
        assertEquals(50_000L, found.cost());
        assertEquals(-1, found.distance());
    }

    @Test
    void wirelessBridgeWithoutDimensionalUpgradeStaysInOneWorld() {
        smallControllerConfig();
        Bridge bridge = new Bridge(false);
        assertEquals(
            1,
            bridge.visit.segments()
                .size());
        assertTrue(bridge.visit.online());
        List<WormholeDestination> destinations = WormholeTravel
            .destinations(bridge.overworld, bridge.visit, 0, 0, GATE_Y, 0, false, 100, ControllerConfig.get());
        for (WormholeDestination each : destinations) {
            assertFalse(each.dimension() == -1, "no cross-dimension gate without the upgrade");
        }
    }
}
