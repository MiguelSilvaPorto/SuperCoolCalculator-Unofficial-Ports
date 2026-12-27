package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageConnector;

class ConnectorSaveTest {

    private Item itemA;
    private Item itemB;

    @BeforeEach
    void setUp() {
        itemA = TestItems.item(64);
        itemB = TestItems.item(64);
    }

    @Test
    void cableWithPartsSavesAndLoadsAllSettingsAndRotation() {
        TileEntityCable cable = new TileEntityCable(true);
        ConnectorState down = new ConnectorState();
        down.setFlow(ConnectorState.Flow.IMPORT);
        down.setPriority(-7);
        down.setExtractPriority(12);
        down.filter()
            .set(0, "i:" + TestItems.id(itemA));
        down.filter()
            .set(1, "!i:" + TestItems.id(itemB));
        down.filter()
            .set(2, "t:ingot*");
        down.setFilterReads(true);
        ConnectorState north = new ConnectorState();
        north.setFlow(ConnectorState.Flow.EXPORT);
        north.setPriority(999);
        north.filter()
            .setBlacklist(true);
        north.filter()
            .set(5, "t:gem*");
        ConnectorState east = new ConnectorState();
        east.setFlow(ConnectorState.Flow.BOTH);
        east.setPriority(3);
        east.setExtractPriority(-999);
        assertSame(down, cable.addPart(0, down));
        assertNotNull(cable.addPart(2, north));
        assertNotNull(cable.addPart(5, east));
        assertEquals(3, cable.partCount());

        NBTTagCompound tag = new NBTTagCompound();
        cable.writeState(tag);

        TileEntityCable loaded = new TileEntityCable(false);
        loaded.readState(tag);

        assertTrue(loaded.hasCable());
        assertEquals(3, loaded.partCount());
        assertPartEquals(down, loaded.getPart(0), 0);
        assertPartEquals(north, loaded.getPart(2), 2);
        assertPartEquals(east, loaded.getPart(5), 5);
        assertNull(loaded.getPart(1));

        ConnectorState removed = loaded.removePart(2);
        assertNotNull(removed);
        assertEquals(ConnectorState.Flow.EXPORT, removed.flow());
        assertEquals(2, loaded.partCount());
        assertNotNull(loaded.getPart(0));
        assertNotNull(loaded.getPart(5));
        assertNull(loaded.getPart(2));
        assertTrue(loaded.hasCable());

        ConnectorState first = loaded.removePart(0);
        assertNotNull(first);
        ConnectorState last = loaded.removePart(5);
        assertNotNull(last);
        assertEquals(0, loaded.partCount());
        immediateRoundTrip(first, 0);
        immediateRoundTrip(last, 5);
    }

    @Test
    void hostWithoutCableSavesItsPartsAndCableFlag() {
        TileEntityCable host = new TileEntityCable(false);
        ConnectorState state = new ConnectorState();
        state.setFlow(ConnectorState.Flow.IMPORT);
        host.addPart(3, state);
        NBTTagCompound tag = new NBTTagCompound();
        host.writeState(tag);
        TileEntityCable loaded = new TileEntityCable(true);
        loaded.readState(tag);
        assertFalse(loaded.hasCable());
        assertEquals(1, loaded.partCount());
        assertEquals(
            ConnectorState.Flow.IMPORT,
            loaded.getPart(3)
                .flow());
        assertEquals(
            3,
            loaded.getPart(3)
                .facing());
    }

    @Test
    void standaloneConnectorSavesAndLoads() {
        TileEntityStorageConnector connector = new TileEntityStorageConnector(4);
        connector.state()
            .setFlow(ConnectorState.Flow.EXPORT);
        connector.state()
            .setPriority(42);
        connector.state()
            .setExtractPriority(-13);
        connector.state()
            .filter()
            .set(7, "i:" + TestItems.id(itemB));
        connector.state()
            .setFilterReads(true);
        NBTTagCompound tag = new NBTTagCompound();
        connector.writeState(tag);

        TileEntityStorageConnector loaded = new TileEntityStorageConnector(0);
        loaded.readState(tag);

        assertEquals(4, loaded.facing());
        assertEquals(
            ConnectorState.Flow.EXPORT,
            loaded.state()
                .flow());
        assertEquals(
            42,
            loaded.state()
                .priority());
        assertEquals(
            -13,
            loaded.state()
                .extractPriority());
        assertTrue(
            loaded.state()
                .hasOwnExtractPriority());
        assertEquals(
            "i:" + TestItems.id(itemB),
            loaded.state()
                .filter()
                .entry(7));
        assertTrue(
            loaded.state()
                .filterReads());
    }

    @Test
    void stateRoundTripsAllSixRotations() {
        for (int side = 0; side < 6; side++) {
            ConnectorState state = new ConnectorState();
            state.setFacing(side);
            state.filter()
                .set(0, "t:ingot*");
            state.filter()
                .set(1, "!i:" + TestItems.id(itemA));
            state.filter()
                .setBlacklist(true);
            NBTTagCompound tag = new NBTTagCompound();
            state.save(tag);
            ConnectorState loaded = new ConnectorState();
            loaded.load(tag);
            assertEquals(side, loaded.facing());
            assertEquals(state, loaded);
        }
    }

    @Test
    void loadFromEmptyTagRestoresDefaults() {
        ConnectorState state = new ConnectorState();
        state.setFlow(ConnectorState.Flow.EXPORT);
        state.setPriority(9);
        state.setExtractPriority(10);
        state.filter()
            .set(0, "i:x");
        state.filter()
            .setBlacklist(true);
        state.setFilterReads(true);
        state.setFacing(5);
        state.load(new NBTTagCompound());
        assertEquals(ConnectorState.Flow.BOTH, state.flow());
        assertEquals(0, state.priority());
        assertFalse(state.hasOwnExtractPriority());
        assertEquals(0, state.extractPriority());
        assertFalse(
            state.filter()
                .blacklist());
        assertTrue(
            state.filter()
                .isEmpty());
        assertFalse(state.filterReads());
        assertEquals(ConnectorState.NORTH, state.facing());
    }

    private void immediateRoundTrip(ConnectorState original, int side) {
        NBTTagCompound tag = new NBTTagCompound();
        original.save(tag);
        ConnectorState loaded = new ConnectorState();
        loaded.load(tag);
        assertPartEquals(original, loaded, side);
    }

    private static void assertPartEquals(ConnectorState expected, ConnectorState actual, int side) {
        assertNotNull(actual);
        assertEquals(expected.flow(), actual.flow());
        assertEquals(expected.priority(), actual.priority());
        assertEquals(expected.extractPriority(), actual.extractPriority());
        assertEquals(expected.hasOwnExtractPriority(), actual.hasOwnExtractPriority());
        assertEquals(expected.filterReads(), actual.filterReads());
        assertEquals(expected.filter(), actual.filter());
        assertEquals(side, actual.facing());
    }
}
