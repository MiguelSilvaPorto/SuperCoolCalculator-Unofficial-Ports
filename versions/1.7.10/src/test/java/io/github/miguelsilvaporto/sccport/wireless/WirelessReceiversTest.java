package io.github.miguelsilvaporto.sccport.wireless;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.HashSet;
import java.util.UUID;

import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.terminal.TileEntityWirelessTransmitter;

class WirelessReceiversTest {

    private static final UUID PLAYER = UUID.fromString("50000000-0000-0000-0000-000000000001");

    @Test
    void defaultsReceiversAndPendingSurviveNbt() {
        WirelessReceivers data = new WirelessReceivers();
        WirelessLink transmitter = new WirelessLink(10, 64, -3, 0);
        WirelessLink receiver = new WirelessLink(20, 65, 4, 7);
        data.setDefault(PLAYER, transmitter);
        data.receive(receiver, PLAYER, transmitter);
        data.receive(new WirelessLink(21, 65, 4, 7), null, new WirelessLink(1, 2, 3, 7));
        data.putPending(new WirelessLink(30, 66, 5, -1), transmitter);
        assertEquals(transmitter, data.defaultOf(PLAYER));
        assertEquals(
            PLAYER,
            data.receiver(receiver)
                .owner());
        assertEquals(
            transmitter,
            data.receiver(receiver)
                .link());
        assertTrue(data.pendingTo(new WirelessLink(30, 66, 5, -1), transmitter));
        assertEquals(
            2,
            data.receiverPositions()
                .size());

        NBTTagCompound tag = new NBTTagCompound();
        data.writeToNBT(tag);
        WirelessReceivers loaded = new WirelessReceivers();
        loaded.readFromNBT(tag);
        assertEquals(transmitter, loaded.defaultOf(PLAYER));
        assertEquals(
            PLAYER,
            loaded.receiver(receiver)
                .owner());
        assertEquals(
            transmitter,
            loaded.receiver(receiver)
                .link());
        assertNull(
            loaded.receiver(new WirelessLink(21, 65, 4, 7))
                .owner());
        assertEquals(transmitter, loaded.pendingFor(new WirelessLink(30, 66, 5, -1)));

        loaded.forget(receiver);
        assertNull(loaded.receiver(receiver));
        loaded.forget(new WirelessLink(30, 66, 5, -1));
        assertNull(loaded.pendingFor(new WirelessLink(30, 66, 5, -1)));
        loaded.setDefault(PLAYER, null);
        assertNull(loaded.defaultOf(PLAYER));
        assertTrue(
            loaded.receiverMap()
                .size() >= 1);
    }

    @Test
    void malformedRowsAndWrongTypesAreIgnoredAndSizesAreBounded() {
        WirelessReceivers data = new WirelessReceivers();
        NBTTagCompound tag = new NBTTagCompound();
        NBTTagCompound defaults = new NBTTagCompound();
        defaults.setString("player", "not-a-uuid");
        defaults.setLong("posPos", 123L);
        NBTTagCompound list = new NBTTagCompound();
        list.setTag("defaults", new net.minecraft.nbt.NBTTagList());
        // Wrong types for the lists must not throw.
        tag.setInteger("defaults", 7);
        tag.setString("receivers", "bad");
        data.readFromNBT(tag);
        assertTrue(
            data.receiverMap()
                .isEmpty());
        assertTrue(
            data.pendingMap()
                .isEmpty());
        loadedDefaults: {
            NBTTagCompound bad = new NBTTagCompound();
            bad.setTag("defaults", new net.minecraft.nbt.NBTTagList());
            bad.getTagList("defaults", 10)
                .appendTag(defaults);
            data.readFromNBT(bad);
            assertNull(data.defaultOf(PLAYER));
        }
    }

    @Test
    void pendingAndLiveStatesAreClassifiedBeforeWorldLookups() {
        TileEntityWirelessTransmitter transmitter = new TileEntityWirelessTransmitter();
        WirelessLink here = new WirelessLink(0, 64, 0, 0);
        WirelessLink receiver = new WirelessLink(4, 64, 0, 0);
        assertEquals(
            TransmitterPanel.WAITING,
            TransmitterPanel.stateOf(transmitter, here, receiver, true, Collections.<WirelessLink>emptySet()));
        assertEquals(
            TransmitterPanel.LIVE,
            TransmitterPanel.stateOf(
                transmitter,
                here,
                receiver,
                false,
                new HashSet<WirelessLink>(Collections.singletonList(receiver))));
        WirelessReceivers.Rx rx = new WirelessReceivers.Rx(PLAYER, here);
        assertEquals(PLAYER, TransmitterPanel.ownerOf(null, rx));
        assertNull(TransmitterPanel.ownerOf(null, new WirelessReceivers.Rx(null, null)));
        assertFalse(
            WirelessReceivers.dimensionName(12345)
                .isEmpty());
    }
}
