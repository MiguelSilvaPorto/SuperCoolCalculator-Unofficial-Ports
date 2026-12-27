package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.BlockStorageTerminal;
import io.github.miguelsilvaporto.sccport.controller.ControllerHooks;
import io.github.miguelsilvaporto.sccport.wireless.WirelessRange;

class TerminalPowerCostTest {

    @Test
    void fixedTerminalMonitorAndWirelessBaseCostsMatchTheOriginal() {
        assertEquals(100, ControllerHooks.rawCost(new BlockStorageTerminal()));
        assertEquals(150, ControllerHooks.rawCost(new BlockCraftingTerminal()));
        assertEquals(100, ControllerHooks.rawCost(new BlockTerminalPanel(false)));
        assertEquals(150, ControllerHooks.rawCost(new BlockTerminalPanel(true)));
        assertEquals(50, ControllerHooks.rawCost(new BlockMonitor(false)));
        assertEquals(50, ControllerHooks.rawCost(new BlockMonitor(true)));
        assertEquals(200, ControllerHooks.rawCost(new BlockNetworkAntenna()));
        assertEquals(200, ControllerHooks.rawCost(new BlockWirelessTransmitter()));
        assertEquals(200, ControllerHooks.rawCost(new BlockWirelessReceiver()));
    }

    @Test
    void antennaAndTransmitterAddTheirReachCost() {
        BlockNetworkAntenna antennaBlock = new BlockNetworkAntenna();
        TileEntityNetworkAntenna antenna = new TileEntityNetworkAntenna();
        assertEquals(200, ControllerHooks.rawCost(antennaBlock, antenna));
        antenna.rangeState()
            .addRangeUpgrade();
        assertEquals(200 + WirelessRange.REACH_PER_RANGE, ControllerHooks.rawCost(antennaBlock, antenna));
        antenna.rangeState()
            .addInfiniteUpgrade();
        assertEquals(200 + WirelessRange.REACH_INFINITE, ControllerHooks.rawCost(antennaBlock, antenna));
        antenna.rangeState()
            .addDimensionalUpgrade();
        assertEquals(200 + WirelessRange.REACH_DIMENSIONAL, ControllerHooks.rawCost(antennaBlock, antenna));

        BlockWirelessTransmitter transmitterBlock = new BlockWirelessTransmitter();
        TileEntityWirelessTransmitter transmitter = new TileEntityWirelessTransmitter();
        assertEquals(200, ControllerHooks.rawCost(transmitterBlock, transmitter));
        transmitter.addRangeUpgrade();
        transmitter.addRangeUpgrade();
        assertEquals(200 + 2 * WirelessRange.REACH_PER_RANGE, ControllerHooks.rawCost(transmitterBlock, transmitter));
        transmitter.addInfiniteUpgrade();
        assertEquals(200 + WirelessRange.REACH_INFINITE, ControllerHooks.rawCost(transmitterBlock, transmitter));
        assertEquals(
            200,
            ControllerHooks.rawCost(transmitterBlock, new TileEntityMonitor(false)),
            "wrong tile type falls back to the base cost");
    }
}
