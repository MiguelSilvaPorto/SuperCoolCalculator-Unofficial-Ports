package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.crafter.CrafterNetwork;
import io.github.miguelsilvaporto.sccport.crafter.TileEntityCalculationCrafter;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityWirelessReceiver;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityWirelessTransmitter;

class RemoteWorkTest {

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
        transmitter.addInfiniteUpgrade();
        transmitter.addDimensionalUpgrade();
        return transmitter;
    }

    private static NetworkView linked(FakeStorageWorld home, FakeStorageWorld far) {
        home.beside(far);
        TileEntityWirelessTransmitter transmitter = transmitter(10, 0, 0);
        transmitter.rememberReceiver(far.dimension(), 0, 0, 0);
        home.putNode(10, 0, 0, transmitter);
        far.putNode(0, 0, 0, receiver(0, 0, 0, 10, 0, 0, 0));
        return NetworkScanner.scan(home, 10, 0, 0);
    }

    @Test
    void remoteCrafterIsFound() {
        FakeStorageWorld home = new FakeStorageWorld();
        FakeStorageWorld nether = new FakeStorageWorld().dimension(-1);
        TileEntityCalculationCrafter crafter = new TileEntityCalculationCrafter();
        nether.putNode(1, 0, 0, crafter);
        NetworkView view = linked(home, nether);

        List<TileEntityCalculationCrafter> found = CrafterNetwork.crafters(view);

        assertEquals(1, found.size());
        assertSame(crafter, found.get(0));
    }

    @Test
    void remoteCrafterIsIgnoredWhenItsChunkIsNotLoaded() {
        FakeStorageWorld home = new FakeStorageWorld();
        FakeStorageWorld nether = new FakeStorageWorld().dimension(-1);
        TileEntityCalculationCrafter crafter = new TileEntityCalculationCrafter();
        nether.putNode(1, 0, 0, crafter);
        NetworkView view = linked(home, nether);
        nether.unload(1, 0, 0);

        List<TileEntityCalculationCrafter> found = CrafterNetwork.crafters(view);

        assertEquals(0, found.size());
    }
}
