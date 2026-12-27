package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.terminal.network.MonitorReportRequestMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.MonitorSyncMessage;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

class MonitorNetworkTest {

    static {
        TerminalTestSupport.ensureTileMappings();
    }

    @Test
    void monitorSyncMessageRoundTripsAndValidates() {
        NBTTagCompound state = new NBTTagCompound();
        state.setLong("Count", 1234L);
        state.setString("Fluid", "water");
        ByteBuf buf = Unpooled.buffer();
        new MonitorSyncMessage(4, -5, 6, 2, MonitorKind.CALCULATOR.ordinal(), state).toBytes(buf);
        MonitorSyncMessage in = new MonitorSyncMessage();
        in.fromBytes(buf);
        assertTrue(in.isValid());
        assertEquals(4, in.getX());
        assertEquals(-5, in.getY());
        assertEquals(6, in.getZ());
        assertEquals(2, in.getSide());
        assertEquals(MonitorKind.CALCULATOR.ordinal(), in.getKind());
        assertEquals(
            1234L,
            in.getState()
                .getLong("Count"));
        assertEquals(
            "water",
            in.getState()
                .getString("Fluid"));

        MonitorSyncMessage badKind = new MonitorSyncMessage(0, 0, 0, -1, 9, state);
        assertFalse(badKind.isValid());
        MonitorSyncMessage badSide = new MonitorSyncMessage(0, 0, 0, 6, 0, state);
        assertFalse(badSide.isValid());
        assertTrue(new MonitorSyncMessage(0, 0, 0, -1, 0, state).isValid());
    }

    @Test
    void reportRequestRoundTripsAndValidates() {
        ByteBuf buf = Unpooled.buffer();
        new MonitorReportRequestMessage(10, 20, 30, 4).toBytes(buf);
        MonitorReportRequestMessage in = new MonitorReportRequestMessage();
        in.fromBytes(buf);
        assertTrue(in.isValid());
        assertEquals(10, in.getX());
        assertEquals(20, in.getY());
        assertEquals(30, in.getZ());
        assertEquals(4, in.getSide());
        assertTrue(new MonitorReportRequestMessage(0, 0, 0, -1).isValid());
        assertFalse(new MonitorReportRequestMessage(0, 0, 0, 6).isValid());
        assertFalse(new MonitorReportRequestMessage(0, 0, 0, -2).isValid());
    }

    @Test
    void calculatorPanelStateSavesKindReportAndSlot() {
        TerminalPanelState panel = new TerminalPanelState(TerminalPanelState.KIND_CALCULATOR_MONITOR);
        assertTrue(panel.monitor());
        assertTrue(panel.calculatorMonitor());
        assertFalse(panel.storageMonitor());
        assertFalse(panel.craftingMonitor());
        assertNull(panel.monitorState());
        assertNull(panel.gridState());
        assertNotNull(panel.calculatorState());
        assertEquals(MonitorKind.CALCULATOR, panel.monitorKind());
        panel.calculatorState()
            .setReport("scc_unofficial:transfer_calculator|basic|busy|50|0|0||1,2,3");
        panel.calculatorState()
            .setSlot(7);
        NBTTagCompound tag = new NBTTagCompound();
        panel.writeToNBT(tag, false);
        TerminalPanelState loaded = TerminalPanelState.readFromNBT(tag, false);
        assertNotNull(loaded);
        assertEquals(TerminalPanelState.KIND_CALCULATOR_MONITOR, loaded.kind());
        assertNotNull(loaded.calculatorState());
        assertEquals(
            panel.calculatorState()
                .report(),
            loaded.calculatorState()
                .report());
        assertEquals(
            7,
            loaded.calculatorState()
                .slot());
        assertEquals(MonitorKind.CALCULATOR, loaded.monitorKind());
    }

    @Test
    void calculatorTileRoundTripsKindReportSlotAndDescription() {
        TileEntityMonitor calculator = new TileEntityMonitor(MonitorKind.CALCULATOR);
        assertTrue(calculator.calculatorMonitor());
        assertFalse(calculator.craftingMonitor());
        assertTrue(calculator.canUpdate());
        calculator.calculatorState()
            .setReport("report");
        calculator.calculatorState()
            .setSlot(3);
        NBTTagCompound tag = new NBTTagCompound();
        calculator.writeToNBT(tag);
        TileEntityMonitor loaded = new TileEntityMonitor(MonitorKind.STORAGE);
        loaded.readFromNBT(tag);
        assertTrue(loaded.calculatorMonitor());
        assertTrue(loaded.canUpdate());
        assertEquals(
            "report",
            loaded.calculatorState()
                .report());
        assertEquals(
            3,
            loaded.calculatorState()
                .slot());
        assertFalse(
            loaded.monitorState()
                .hasWatched(),
            "calculator kind clears the storage state");

        S35PacketUpdateTileEntity packet = (S35PacketUpdateTileEntity) calculator.getDescriptionPacket();
        assertNotNull(packet);
        NBTTagCompound sent = packet.func_148857_g();
        assertTrue(sent.hasKey("Calculator", 10));
        TileEntityMonitor client = new TileEntityMonitor(MonitorKind.STORAGE);
        client.onDataPacket(null, packet);
        assertTrue(client.calculatorMonitor());
        assertEquals(
            "report",
            client.calculatorState()
                .report());
        assertEquals(
            3,
            client.calculatorState()
                .slot());
        assertFalse(
            sent.getCompoundTag("Calculator")
                .hasKey("wallStamp"));
    }

    @Test
    void storageTileCanUpdateAndCraftingStillDoesNot() {
        assertTrue(new TileEntityMonitor(MonitorKind.STORAGE).canUpdate());
        assertTrue(new TileEntityMonitor(MonitorKind.CALCULATOR).canUpdate());
        assertFalse(new TileEntityMonitor(MonitorKind.CRAFTING).canUpdate());
    }

    @Test
    void monitorStateSurvivesChunkUnloadAndRestart() {
        TileEntityMonitor storage = new TileEntityMonitor(MonitorKind.STORAGE);
        storage.monitorState()
            .setWatched(new ItemStack(TerminalTestSupport.registeredItem(64), 1, 0));
        storage.monitorState()
            .setCount(17L);
        storage.monitorState()
            .setDisplay3d(true);
        NBTTagCompound before = new NBTTagCompound();
        storage.writeToNBT(before);
        storage.onChunkUnload();
        NBTTagCompound after = new NBTTagCompound();
        storage.writeToNBT(after);
        assertEquals(
            17L,
            storage.monitorState()
                .count(),
            "unloading a chunk must not clear the monitor");
        assertTrue(
            storage.monitorState()
                .hasWatched());
        assertTrue(before.equals(after), "the saved state is identical before and after unload");

        TileEntityCable cable = new TileEntityCable(true);
        TerminalPanelState panel = new TerminalPanelState(TerminalPanelState.KIND_CALCULATOR_MONITOR);
        panel.calculatorState()
            .setReport("scc_unofficial:transfer_calculator|basic|busy|50|0|0||1,2,3");
        panel.calculatorState()
            .setSlot(6);
        assertNotNull(cable.addPanel(2, panel));
        NBTTagCompound savedCable = new NBTTagCompound();
        cable.writeState(savedCable, true);
        cable.onChunkUnload();
        TileEntityCable reloaded = new TileEntityCable(false);
        reloaded.readState(savedCable, true);
        assertNotNull(reloaded.getPanel(2));
        assertTrue(
            reloaded.getPanel(2)
                .calculatorMonitor());
        assertEquals(
            6,
            reloaded.getPanel(2)
                .calculatorState()
                .slot());
        assertEquals(
            panel.calculatorState()
                .report(),
            reloaded.getPanel(2)
                .calculatorState()
                .report());
        assertTrue(reloaded.canUpdate(), "a cable with a monitor panel still ticks after reload");
    }

    @Test
    void calculatorMonitorBlockIdentityAndPickBlockArePreserved() {
        BlockMonitor calculator = new BlockMonitor(MonitorKind.CALCULATOR);
        assertTrue(calculator.calculatorMonitor());
        assertFalse(calculator.craftingMonitor());
        assertEquals(MonitorKind.CALCULATOR, calculator.monitorKind());
        assertEquals("tile.calculator_monitor", calculator.getUnlocalizedName());
        assertNotNull(new ItemMonitor(calculator));
        TileEntityMonitor tile = (TileEntityMonitor) calculator.createNewTileEntity(null, 0);
        assertNotNull(tile);
        assertTrue(tile.calculatorMonitor());
        assertTrue(tile.canUpdate());
    }
}
