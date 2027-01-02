package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.terminal.TileEntityWirelessReceiver;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityWirelessTransmitter;
import io.github.miguelsilvaporto.sccport.wireless.WirelessLink;

class WirelessScannerTest {

    private static TileEntityWirelessReceiver receiver(int x, int y, int z, int tx, int ty, int tz, int dim) {
        TileEntityWirelessReceiver receiver = new TileEntityWirelessReceiver();
        receiver.xCoord = x;
        receiver.yCoord = y;
        receiver.zCoord = z;
        receiver.link(tx, ty, tz, dim);
        return receiver;
    }

    private static TileEntityWirelessTransmitter transmitter(int x, int y, int z) {
        TileEntityWirelessTransmitter transmitter = new TileEntityWirelessTransmitter();
        transmitter.xCoord = x;
        transmitter.yCoord = y;
        transmitter.zCoord = z;
        return transmitter;
    }

    private static boolean hasSite(NetworkView view, int x, int y, int z) {
        for (NetworkView.Site site : view.sites()) {
            if (site.x() == x && site.y() == y && site.z() == z) {
                return true;
            }
        }
        return false;
    }

    @Test
    void loadedReceiverAndTransmitterInRangeJoinTheSameNetwork() {
        FakeStorageWorld world = new FakeStorageWorld();
        TileEntityWirelessReceiver receiver = receiver(0, 0, 0, 10, 0, 0, 0);
        TileEntityWirelessTransmitter transmitter = transmitter(10, 0, 0);
        assertTrue(transmitter.rememberReceiver(0, 0, 0, 0));
        world.putNode(0, 0, 0, receiver);
        world.putNode(10, 0, 0, transmitter);

        NetworkView fromReceiver = NetworkScanner.scan(world, 0, 0, 0);
        assertEquals(2, fromReceiver.nodeCount());
        assertTrue(hasSite(fromReceiver, 0, 0, 0));
        assertTrue(hasSite(fromReceiver, 10, 0, 0));

        NetworkView fromTransmitter = NetworkScanner.scan(world, 10, 0, 0);
        assertEquals(2, fromTransmitter.nodeCount());
        assertTrue(hasSite(fromTransmitter, 0, 0, 0));
    }

    @Test
    void unloadedEndpointIsNeverReadOrLoaded() {
        FakeStorageWorld world = new FakeStorageWorld();
        world.putNode(0, 0, 0, receiver(0, 0, 0, 10, 0, 0, 0));
        // The transmitter at 10,0,0 was never put/loaded; FakeStorageWorld throws on any read.
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        assertEquals(1, view.nodeCount());
        assertTrue(hasSite(view, 0, 0, 0));
        assertFalse(hasSite(view, 10, 0, 0));

        FakeStorageWorld other = new FakeStorageWorld();
        TileEntityWirelessTransmitter transmitter = transmitter(0, 0, 0);
        assertTrue(transmitter.rememberReceiver(0, 10, 0, 0));
        other.putNode(0, 0, 0, transmitter);
        NetworkView onlyTransmitter = NetworkScanner.scan(other, 0, 0, 0);
        assertEquals(1, onlyTransmitter.nodeCount());
        assertFalse(hasSite(onlyTransmitter, 10, 0, 0));
    }

    @Test
    void outOfRangeAndWrongDimensionLinksDoNotConnect() {
        FakeStorageWorld world = new FakeStorageWorld();
        TileEntityWirelessReceiver receiver = receiver(0, 0, 0, 40, 0, 0, 0);
        TileEntityWirelessTransmitter transmitter = transmitter(40, 0, 0);
        assertTrue(transmitter.rememberReceiver(0, 0, 0, 0));
        world.putNode(0, 0, 0, receiver)
            .putNode(40, 0, 0, transmitter);
        assertEquals(
            1,
            NetworkScanner.scan(world, 0, 0, 0)
                .nodeCount());

        assertTrue(transmitter.addRangeUpgrade());
        assertEquals(
            2,
            NetworkScanner.scan(world, 0, 0, 0)
                .nodeCount());

        receiver.link(40, 0, 0, 1);
        assertEquals(
            1,
            NetworkScanner.scan(world, 0, 0, 0)
                .nodeCount(),
            "a link into a dimension that is not loaded leads nowhere");
    }

    /** From play: a quarry in the Nether was "connected" and its items went nowhere. */
    @Test
    void storagesAreSharedAcrossDimensionsInBothDirections() {
        FakeStorageWorld home = new FakeStorageWorld();
        FakeStorageWorld nether = new FakeStorageWorld().dimension(-1);
        home.beside(nether);
        TileEntityWirelessTransmitter transmitter = transmitter(10, 0, 0);
        assertTrue(transmitter.addInfiniteUpgrade());
        assertTrue(transmitter.addDimensionalUpgrade());
        assertTrue(transmitter.rememberReceiver(-1, 0, 0, 0));
        home.putNode(10, 0, 0, transmitter);
        home.putConnector(11, 0, 0, 5);
        net.minecraft.tileentity.TileEntityChest chest = new net.minecraft.tileentity.TileEntityChest();
        home.tile(12, 0, 0, chest);
        nether.putNode(0, 0, 0, receiver(0, 0, 0, 10, 0, 0, 0));
        nether.cable(1, 0, 0);

        NetworkView far = NetworkCache.view(nether, 1, 0, 0);
        assertEquals(2, far.nodeCount(), "positions stay those of the own world");
        assertEquals(
            2,
            far.remote()
                .size());
        assertEquals(
            1,
            far.storages()
                .size());
        net.minecraft.item.Item item = new net.minecraft.item.Item();
        assertEquals(null, far.insert(new net.minecraft.item.ItemStack(item, 5), false));
        assertEquals(5, chest.getStackInSlot(0).stackSize);

        NetworkView near = NetworkCache.view(home, 11, 0, 0);
        assertEquals(
            2,
            near.remote()
                .size());
        NetworkCache.invalidateChunk(home, 50, 50);
        assertEquals(far, NetworkCache.peek(nether, 1, 0, 0), "a far chunk changes nothing");
        NetworkCache.invalidate(home);
        assertEquals(null, NetworkCache.peek(nether, 1, 0, 0), "both are read again");
        NetworkCache.clear();
    }

    @Test
    void transmitterOnlyFollowsKnownReceiversThatPointBack() {
        FakeStorageWorld world = new FakeStorageWorld();
        TileEntityWirelessTransmitter transmitter = transmitter(10, 0, 0);
        assertTrue(transmitter.rememberReceiver(0, 0, 0, 0));
        world.putNode(10, 0, 0, transmitter)
            .putNode(0, 0, 0, receiver(0, 0, 0, 9, 0, 0, 0));
        NetworkView view = NetworkScanner.scan(world, 10, 0, 0);
        assertEquals(1, view.nodeCount());
        assertFalse(hasSite(view, 0, 0, 0));

        world.remove(0, 0, 0);
        world.putNode(0, 0, 0, receiver(0, 0, 0, 10, 0, 0, 0));
        NetworkView linked = NetworkScanner.scan(world, 10, 0, 0);
        assertEquals(2, linked.nodeCount());
        assertTrue(hasSite(linked, 0, 0, 0));
    }

    @Test
    void knownReceiverListIsBoundedAndDeduplicated() {
        TileEntityWirelessTransmitter transmitter = transmitter(0, 0, 0);
        assertTrue(transmitter.rememberReceiver(0, 0, 0, 0));
        assertTrue(transmitter.rememberReceiver(0, 0, 0, 0), "duplicate returns true");
        for (int i = 1; i < 256; i++) {
            assertTrue(transmitter.rememberReceiver(0, i, 0, 0), "receiver " + i);
        }
        assertEquals(
            256,
            transmitter.knownReceivers()
                .size());
        assertFalse(transmitter.rememberReceiver(0, 256, 0, 0));
        assertEquals(
            256,
            transmitter.knownReceivers()
                .size());
        assertEquals(
            new WirelessLink(255, 0, 0, 0),
            transmitter.knownReceivers()
                .get(255));
    }
}
