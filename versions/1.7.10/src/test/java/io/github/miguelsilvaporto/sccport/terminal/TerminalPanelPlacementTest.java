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
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;

class TerminalPanelPlacementTest {

    static {
        TerminalTestSupport.ensureTileMappings();
    }

    private final Item item = TerminalTestSupport.registeredItem(64);

    @Test
    void panelStateSavesKindAndOptionallyTheCraftingGrid() {
        TerminalPanelState crafting = new TerminalPanelState(true);
        crafting.gridState()
            .setStackAndPattern(0, new ItemStack(item, 7, 0));
        NBTTagCompound full = new NBTTagCompound();
        crafting.writeToNBT(full, true);
        TerminalPanelState loaded = TerminalPanelState.readFromNBT(full, true);
        assertNotNull(loaded);
        assertTrue(loaded.crafting());
        assertEquals(
            7,
            loaded.gridState()
                .stack(0).stackSize);

        NBTTagCompound description = new NBTTagCompound();
        crafting.writeToNBT(description, false);
        assertFalse(description.hasKey("GridState"), "description packet must not even carry the grid tag");
        TerminalPanelState client = TerminalPanelState.readFromNBT(description, false);
        assertNotNull(client);
        assertTrue(client.crafting());
        assertFalse(
            client.gridState()
                .hasItems(),
            "description packet must not carry grid contents");
        assertFalse(
            client.gridState()
                .hasPattern());

        TerminalPanelState storage = new TerminalPanelState(false);
        NBTTagCompound plain = new NBTTagCompound();
        storage.writeToNBT(plain, true);
        TerminalPanelState plainLoaded = TerminalPanelState.readFromNBT(plain, true);
        assertNotNull(plainLoaded);
        assertFalse(plainLoaded.crafting());
        assertNull(plainLoaded.gridState());
        assertNull(TerminalPanelState.readFromNBT(null, true));
    }

    @Test
    void standalonePanelTileEntityRoundTripsCraftingGrid() {
        TileEntityTerminalPanel tile = new TileEntityTerminalPanel(true);
        tile.gridState()
            .setStackAndPattern(4, new ItemStack(item, 3, 1));
        NBTTagCompound tag = new NBTTagCompound();
        tile.writeToNBT(tag);
        TileEntityTerminalPanel loaded = new TileEntityTerminalPanel(false);
        loaded.readFromNBT(tag);
        assertTrue(loaded.crafting());
        assertEquals(
            3,
            loaded.gridState()
                .stack(4).stackSize);
        assertEquals(
            1,
            loaded.gridState()
                .stack(4)
                .getItemDamage());

        TileEntityTerminalPanel storage = new TileEntityTerminalPanel(false);
        NBTTagCompound storageTag = new NBTTagCompound();
        storage.writeToNBT(storageTag);
        TileEntityTerminalPanel storageLoaded = new TileEntityTerminalPanel(true);
        storageLoaded.readFromNBT(storageTag);
        assertFalse(storageLoaded.crafting());
        assertNull(storageLoaded.gridState());
    }

    @Test
    void cablePanelsShareOccupiedSidesWithConnectorsAndSaveInTheCable() {
        TileEntityCable cable = new TileEntityCable(true);
        TerminalPanelState crafting = new TerminalPanelState(true);
        crafting.gridState()
            .setStackAndPattern(2, new ItemStack(item, 9, 0));
        assertNotNull(cable.addPanel(2, crafting));
        assertEquals(1, cable.panelCount());
        assertEquals(1, cable.partCount());
        assertEquals(0, cable.connectorCount());
        assertEquals(1, cable.panelSides().length);
        assertEquals(2, cable.panelSides()[0]);
        assertTrue(cable.addPart(2, new ConnectorState()) == null, "a connector cannot share the panel side");

        TerminalPanelState healthy = new TerminalPanelState(false);
        assertNotNull(cable.addPanel(5, healthy));
        assertNull(cable.addPanel(5, new TerminalPanelState(false)), "one part per side");
        assertEquals(2, cable.partCount());
        assertFalse(
            cable.getPanel(5)
                .crafting());

        ConnectorState connector = cable.addPart(0, new ConnectorState());
        assertNotNull(connector);
        assertEquals(3, cable.partCount());
        assertNull(cable.addPanel(0, new TerminalPanelState(false)));
        assertEquals(1, cable.connectorCount());

        NBTTagCompound saved = new NBTTagCompound();
        cable.writeState(saved, true);
        TileEntityCable loaded = new TileEntityCable(false);
        loaded.readState(saved, true);
        assertEquals(2, loaded.panelCount());
        assertEquals(1, loaded.connectorCount());
        assertEquals(
            9,
            loaded.getPanel(2)
                .gridState()
                .stack(2).stackSize);

        NBTTagCompound packet = new NBTTagCompound();
        cable.writeState(packet, false);
        for (int i = 0; i < packet.getTagList("Panels", 10)
            .tagCount(); i++) {
            NBTTagCompound panelTag = packet.getTagList("Panels", 10)
                .getCompoundTagAt(i);
            assertFalse(
                panelTag.getCompoundTag("State")
                    .hasKey("GridState"),
                "cable description packet must not carry panel grids");
        }
        TileEntityCable client = new TileEntityCable(false);
        client.readState(packet, false);
        assertNotNull(client.getPanel(2));
        assertFalse(
            client.getPanel(2)
                .gridState()
                .hasItems());
        assertNotNull(client.getPanel(5));

        TerminalPanelState removed = cable.removePanel(2);
        assertNotNull(removed);
        assertNull(cable.getPanel(2));
        assertNull(cable.removePanel(2));
    }

    @Test
    void panelBoxesCoverPlateAndNeckAndPickThePanelInTheCable() {
        List<double[]> standalone = CableBoxes.panelPartBoxes(2, false, true);
        assertEquals(1, standalone.size());
        assertEquals(2.0D / 16.0D, standalone.get(0)[0]);
        assertEquals(2.0D / 16.0D, standalone.get(0)[1]);
        assertEquals(0.0D, standalone.get(0)[2]);
        assertEquals(14.0D / 16.0D, standalone.get(0)[3]);
        assertEquals(14.0D / 16.0D, standalone.get(0)[4]);
        assertEquals(2.0D / 16.0D, standalone.get(0)[5]);

        List<double[]> hosted = CableBoxes.panelPartBoxes(2, true, true);
        assertEquals(2, hosted.size());
        List<double[]> model = CableBoxes.panelBlockBoxes(2, true, false);
        assertEquals(2, model.size());

        TileEntityCable cable = new TileEntityCable(false);
        cable.addPanel(2, new TerminalPanelState(true));
        assertEquals(2, BlockCable.hitPartLocal(cable, false, 5, 0.5F, 0.5F, 0.05F));
        assertEquals(2, BlockCable.hitPartLocal(cable, false, 2, 0.5F, 0.5F, 0.5F));
        assertEquals(-1, BlockCable.hitPartLocal(cable, false, 5, 0.5F, 0.5F, 0.5F));

        int[] sides = { 0, 1, 2, 3, 4, 5 };
        for (int side : sides) {
            assertEquals(side, BlockTerminalPanel.facingOf(side));
            assertEquals(side, ConnectorState.normalizeFacing(side));
        }
        assertEquals(2, BlockTerminalPanel.modelSideOf(2, 2));
        assertEquals(3, BlockTerminalPanel.modelSideOf(3, 2));
        assertEquals(2, BlockTerminalPanel.modelSideOf(3, 3));
    }
}
