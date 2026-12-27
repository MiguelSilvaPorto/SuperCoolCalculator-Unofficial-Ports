package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.CableBoxes;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;

class MonitorStateTest {

    static {
        TerminalTestSupport.ensureTileMappings();
    }

    private final Item item = TerminalTestSupport.registeredItem(64);

    @Test
    void watchedItemIsNormalizedAndSavedWithoutCount() {
        StorageMonitorState state = new StorageMonitorState();
        assertFalse(state.hasWatched());
        assertNull(state.watched());
        state.setWatched(new ItemStack(item, 17, 2));
        assertTrue(state.hasWatched());
        assertEquals(1, state.watched().stackSize);
        assertEquals(
            2,
            state.watched()
                .getItemDamage());

        NBTTagCompound tag = new NBTTagCompound();
        state.writeToNBT(tag);
        StorageMonitorState loaded = new StorageMonitorState();
        loaded.readFromNBT(tag);
        assertTrue(loaded.hasWatched());
        assertEquals(1, loaded.watched().stackSize);
        assertEquals(
            2,
            loaded.watched()
                .getItemDamage());

        loaded.clear();
        assertFalse(loaded.hasWatched());
        loaded.readFromNBT(new NBTTagCompound());
        assertFalse(loaded.hasWatched(), "empty tag clears the old watched item");
    }

    @Test
    void monitorPanelStateSavesKindAndWatchedItemEvenInDescriptionPackets() {
        TerminalPanelState state = new TerminalPanelState(TerminalPanelState.KIND_STORAGE_MONITOR);
        assertTrue(state.monitor());
        assertTrue(state.storageMonitor());
        assertFalse(state.craftingMonitor());
        assertFalse(state.crafting());
        assertNull(state.gridState());
        assertNotNull(state.monitorState());
        state.monitorState()
            .setWatched(new ItemStack(item, 4, 1));

        NBTTagCompound tag = new NBTTagCompound();
        state.writeToNBT(tag, false);
        assertEquals(TerminalPanelState.KIND_STORAGE_MONITOR, tag.getInteger("Kind"));
        TerminalPanelState loaded = TerminalPanelState.readFromNBT(tag, false);
        assertNotNull(loaded);
        assertEquals(TerminalPanelState.KIND_STORAGE_MONITOR, loaded.kind());
        assertTrue(loaded.storageMonitor());
        assertNotNull(loaded.monitorState());
        assertEquals(
            1,
            loaded.monitorState()
                .watched().stackSize);

        TerminalPanelState craftingMonitor = new TerminalPanelState(TerminalPanelState.KIND_CRAFTING_MONITOR);
        assertTrue(craftingMonitor.monitor());
        assertTrue(craftingMonitor.craftingMonitor());
        assertFalse(craftingMonitor.storageMonitor());
        assertNull(craftingMonitor.monitorState());
        NBTTagCompound otherTag = new NBTTagCompound();
        craftingMonitor.writeToNBT(otherTag, true);
        TerminalPanelState otherLoaded = TerminalPanelState.readFromNBT(otherTag, true);
        assertEquals(TerminalPanelState.KIND_CRAFTING_MONITOR, otherLoaded.kind());
        assertNull(otherLoaded.monitorState());

        TerminalPanelState old = TerminalPanelState.readFromNBT(new NBTTagCompound(), true);
        assertEquals(TerminalPanelState.KIND_TERMINAL, old.kind());
        assertFalse(old.monitor());
    }

    @Test
    void monitorTileEntityRoundTripsItsKindAndWatchedItem() {
        TileEntityMonitor storage = new TileEntityMonitor(false);
        storage.monitorState()
            .setWatched(new ItemStack(item, 1, 0));
        NBTTagCompound tag = new NBTTagCompound();
        storage.writeToNBT(tag);
        TileEntityMonitor loaded = new TileEntityMonitor(true);
        loaded.readFromNBT(tag);
        assertFalse(loaded.craftingMonitor());
        assertTrue(
            loaded.monitorState()
                .hasWatched());

        TileEntityMonitor crafting = new TileEntityMonitor(true);
        NBTTagCompound craftingTag = new NBTTagCompound();
        crafting.writeToNBT(craftingTag);
        TileEntityMonitor craftingLoaded = new TileEntityMonitor(false);
        craftingLoaded.monitorState()
            .setWatched(new ItemStack(item, 1, 0));
        craftingLoaded.readFromNBT(craftingTag);
        assertTrue(craftingLoaded.craftingMonitor());
        assertFalse(
            craftingLoaded.monitorState()
                .hasWatched());
        assertTrue(crafting.canUpdate());
        assertFalse(new TileEntityMonitor(false).canUpdate());
    }

    @Test
    void monitorShapesUseTheFullPlateAndNeck() {
        List<double[]> standalone = CableBoxes.monitorStandaloneBoxes(2);
        assertEquals(2, standalone.size());
        assertEquals(0.0D, standalone.get(0)[0]);
        assertEquals(0.0D, standalone.get(0)[1]);
        assertEquals(0.0D, standalone.get(0)[2]);
        assertEquals(1.0D, standalone.get(0)[3]);
        assertEquals(1.0D, standalone.get(0)[4]);
        assertEquals(3.0D / 16.0D, standalone.get(0)[5]);
        double[] neck = standalone.get(1);
        assertEquals(5.0D / 16.0D, neck[0]);
        assertEquals(5.0D / 16.0D, neck[1]);
        assertEquals(3.0D / 16.0D, neck[2]);
        assertEquals(11.0D / 16.0D, neck[3]);
        assertEquals(11.0D / 16.0D, neck[4]);
        assertEquals(11.0D / 16.0D, neck[5]);

        assertEquals(
            1,
            CableBoxes.monitorPartBoxes(2, false)
                .size());
        assertEquals(
            2,
            CableBoxes.monitorPartBoxes(2, true)
                .size());
        assertEquals(5.0D / 16.0D, CableBoxes.monitorNeck(2)[0]);
        assertEquals(13.0D / 16.0D, CableBoxes.monitorPlate(5)[0]);
    }

    @Test
    void monitorPanelsArePickedAtTheirFullWidthInTheCable() {
        TileEntityCable cable = new TileEntityCable(false);
        assertNotNull(cable.addPanel(2, new TerminalPanelState(TerminalPanelState.KIND_STORAGE_MONITOR)));
        assertEquals(2, BlockCable.hitPartLocal(cable, false, 0, 0.05F, 0.05F, 0.05F));
        assertEquals(2, BlockCable.hitPartLocal(cable, false, 0, 0.95F, 0.95F, 0.05F));

        TileEntityCable old = new TileEntityCable(false);
        assertNotNull(old.addPanel(2, new TerminalPanelState(false)));
        assertEquals(
            -1,
            BlockCable.hitPartLocal(old, false, 0, 0.05F, 0.05F, 0.05F),
            "the 2..14 terminal panel does not cover a corner the monitor covers");
        assertEquals(2, BlockCable.hitPartLocal(old, false, 0, 0.5F, 0.5F, 0.1F));
    }

    @Test
    void monitorBlocksAreNetworkNodesWithExpectedNames() {
        BlockMonitor storage = new BlockMonitor(false);
        BlockMonitor crafting = new BlockMonitor(true);
        assertFalse(storage.craftingMonitor());
        assertTrue(crafting.craftingMonitor());
        assertTrue(NetworkBlocks.isNetworkBlock(storage));
        assertTrue(NetworkBlocks.isNetworkBlock(crafting));
        assertEquals("tile.storage_monitor", storage.getUnlocalizedName());
        assertEquals("tile.crafting_monitor", crafting.getUnlocalizedName());
        assertNotNull(storage.createNewTileEntity(null, 0));
        assertTrue(crafting.createNewTileEntity(null, 0) instanceof TileEntityMonitor);
        assertTrue(((TileEntityMonitor) crafting.createNewTileEntity(null, 0)).craftingMonitor());
        assertNotNull(new ItemMonitor(storage));
        assertNotNull(new ItemMonitor(crafting));
    }

    @Test
    void panelBlocksStillRoundTripOldTerminalKinds() {
        TerminalPanelState terminal = new TerminalPanelState(false);
        TerminalPanelState crafting = new TerminalPanelState(true);
        assertEquals(TerminalPanelState.KIND_TERMINAL, terminal.kind());
        assertEquals(TerminalPanelState.KIND_CRAFTING, crafting.kind());
        assertFalse(terminal.crafting());
        assertTrue(crafting.crafting());
        assertNotNull(crafting.gridState());
        assertEquals(ConnectorState.NORTH, ConnectorState.normalizeFacing(6));
        assertEquals(ConnectorState.NORTH, ConnectorState.normalizeFacing(-1));
    }
}
