package io.github.miguelsilvaporto.sccport.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.EnergyEndpoint;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.storage.NetworkScanner;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.storage.StorageWorld;
import io.github.miguelsilvaporto.sccport.transfer.TransferEnergy;

class TransferCalculatorEnergyTest {

    /** CoFH 1.7.10 method shape without referencing the optional CoFH API classes. */
    static final class FakeCoflTile extends TileEntity {

        long stored;
        long capacity;
        boolean connectable = true;
        ForgeDirection lastSide;

        FakeCoflTile(long stored, long capacity) {
            this.stored = stored;
            this.capacity = capacity;
        }

        public boolean canConnectEnergy(ForgeDirection side) {
            return connectable;
        }

        public int getEnergyStored(ForgeDirection side) {
            lastSide = side;
            return (int) stored;
        }

        public int getMaxEnergyStored(ForgeDirection side) {
            lastSide = side;
            return (int) capacity;
        }

        public int receiveEnergy(ForgeDirection side, int maxReceive, boolean simulate) {
            lastSide = side;
            if (maxReceive <= 0) {
                return 0;
            }
            long accepted = Math.min(maxReceive, Math.max(0L, capacity - stored));
            if (!simulate) {
                stored += accepted;
            }
            return (int) accepted;
        }

        public int extractEnergy(ForgeDirection side, int maxExtract, boolean simulate) {
            lastSide = side;
            if (maxExtract <= 0) {
                return 0;
            }
            long taken = Math.min(maxExtract, stored);
            if (!simulate) {
                stored -= taken;
            }
            return (int) taken;
        }
    }

    static final class FakePlainTile extends TileEntity {

        long stored;
        long capacity;

        FakePlainTile(long stored, long capacity) {
            this.stored = stored;
            this.capacity = capacity;
        }

        public int getEnergyStored() {
            return (int) stored;
        }

        public int getMaxEnergyStored() {
            return (int) capacity;
        }

        public int receiveEnergy(int maxReceive, boolean simulate) {
            long accepted = Math.min(maxReceive, Math.max(0L, capacity - stored));
            if (!simulate) {
                stored += accepted;
            }
            return (int) accepted;
        }

        public boolean canReceive() {
            return true;
        }

        public boolean canExtract() {
            return false;
        }
    }

    static final class ThrowingTile extends TileEntity {

        public int getEnergyStored(ForgeDirection side) {
            throw new IllegalStateException("broken storage");
        }

        public int receiveEnergy(ForgeDirection side, int maxReceive, boolean simulate) {
            throw new IllegalStateException("broken storage");
        }
    }

    static final class FakeEndpoint extends TileEntity implements EnergyEndpoint {

        long stored = 100;

        @Override
        public String id() {
            return "test";
        }

        @Override
        public Kind kind() {
            return Kind.BATTERY;
        }

        @Override
        public long stored() {
            return stored;
        }

        @Override
        public long capacity() {
            return 1000L;
        }

        @Override
        public long insert(long amount, boolean simulate) {
            long accepted = Math.min(amount, Math.max(0L, 1000L - stored));
            if (!simulate) {
                stored += accepted;
            }
            return accepted;
        }

        @Override
        public long extract(long amount, boolean simulate) {
            long taken = Math.min(amount, stored);
            if (!simulate) {
                stored -= taken;
            }
            return taken;
        }
    }

    static final class TestWorld implements StorageWorld {

        private static final class Pos {

            final int x;
            final int y;
            final int z;

            Pos(int x, int y, int z) {
                this.x = x;
                this.y = y;
                this.z = z;
            }

            @Override
            public boolean equals(Object obj) {
                if (!(obj instanceof Pos)) {
                    return false;
                }
                Pos other = (Pos) obj;
                return x == other.x && y == other.y && z == other.z;
            }

            @Override
            public int hashCode() {
                return (x * 31 + y) * 31 + z;
            }
        }

        final Map<Pos, TileEntity> tiles = new HashMap<Pos, TileEntity>();
        final Set<Pos> loaded = new HashSet<Pos>();
        final Set<Pos> nodes = new HashSet<Pos>();
        final Set<Pos> cables = new HashSet<Pos>();

        void put(int x, int y, int z, TileEntity tile, boolean node, boolean cable) {
            Pos pos = new Pos(x, y, z);
            tiles.put(pos, tile);
            loaded.add(pos);
            if (node) {
                nodes.add(pos);
            }
            if (cable) {
                cables.add(pos);
            }
        }

        @Override
        public boolean isLoaded(int x, int y, int z) {
            return loaded.contains(new Pos(x, y, z));
        }

        @Override
        public TileEntity getTileEntity(int x, int y, int z) {
            if (!isLoaded(x, y, z)) {
                throw new AssertionError("read unloaded position " + x + "," + y + "," + z);
            }
            return tiles.get(new Pos(x, y, z));
        }

        @Override
        public Integer getChestType(int x, int y, int z) {
            return null;
        }

        @Override
        public boolean isNetworkNode(int x, int y, int z) {
            return isLoaded(x, y, z) && nodes.contains(new Pos(x, y, z));
        }

        @Override
        public boolean isCable(int x, int y, int z) {
            return isLoaded(x, y, z) && cables.contains(new Pos(x, y, z));
        }

        @Override
        public Object worldKey() {
            return this;
        }
    }

    @Test
    void reflectedNodeFollowsCoflSideMethodsAndPlainMethods() {
        FakeCoflTile tile = new FakeCoflTile(250L, 1000L);
        int west = ForgeDirection.WEST.ordinal();
        TransferEnergy.Node node = TransferCalculatorEnergy.nodeOf(tile, west);
        assertNotNull(node);
        assertEquals(250L, node.stored());
        assertEquals(1000L, node.capacity());
        assertTrue(node.canExtract());
        assertTrue(node.canReceive());
        assertEquals(500L, node.receive(500L, true));
        assertEquals(250L, tile.stored);
        assertEquals(500L, node.receive(500L, false));
        assertEquals(750L, tile.stored);
        assertEquals(ForgeDirection.WEST, tile.lastSide);
        assertEquals(200L, node.extract(200L, true));
        assertEquals(750L, tile.stored);
        assertEquals(200L, node.extract(200L, false));
        assertEquals(550L, tile.stored);

        tile.connectable = false;
        assertFalse(node.canExtract());
        assertFalse(node.canReceive());
        assertEquals(0L, node.extract(10L, false));
        assertEquals(0L, node.receive(10L, false));

        FakePlainTile plain = new FakePlainTile(40L, 200L);
        TransferEnergy.Node plainNode = TransferCalculatorEnergy.nodeOf(plain, -1);
        assertNotNull(plainNode);
        assertEquals(40L, plainNode.stored());
        assertEquals(200L, plainNode.capacity());
        assertTrue(plainNode.canReceive());
        assertFalse(plainNode.canExtract());
        assertEquals(100L, plainNode.receive(100L, false));
        assertEquals(140L, plain.stored);

        TransferEnergy.Node broken = TransferCalculatorEnergy.nodeOf(new ThrowingTile(), 2);
        assertNotNull(broken);
        assertEquals(0L, broken.stored());
        assertEquals(0L, broken.receive(10L, false));

        FakeEndpoint endpoint = new FakeEndpoint();
        TransferEnergy.Node endpointNode = TransferCalculatorEnergy.nodeOf(endpoint, 0);
        assertNotNull(endpointNode);
        assertEquals(100L, endpointNode.stored());
        assertTrue(endpointNode.canExtract());
        assertTrue(endpointNode.canReceive());
        assertEquals(50L, endpointNode.extract(50L, false));
        assertEquals(25L, endpointNode.receive(25L, false));
        assertEquals(75L, endpoint.stored);
        assertNull(TransferCalculatorEnergy.nodeOf(new Object(), 0));
        assertNull(TransferCalculatorEnergy.nodeOf(new TileEntity(), 0));
    }

    @Test
    void networkSumsConnectorStoragesAndControllersWithFlowPermissions() {
        TestWorld world = new TestWorld();
        TileEntityCable cable = new TileEntityCable(true);
        cable.addPart(ForgeDirection.EAST.ordinal(), new ConnectorState());
        world.put(0, 0, 0, cable, true, true);
        FakeCoflTile storage = new FakeCoflTile(200L, 1000L);
        world.put(1, 0, 0, storage, false, false);
        TileEntityCalculatorController controller = new TileEntityCalculatorController();
        controller.energy()
            .refill(1000000L);
        world.put(0, 0, 1, controller, true, false);

        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        assertEquals(
            1,
            view.storages()
                .size());
        TransferEnergy.Node network = TransferCalculatorEnergy.network(view);
        assertNotNull(network);
        assertTrue(network.isOnline());
        assertEquals(1000200L, network.stored());
        assertEquals(4001000L, network.capacity());

        assertEquals(500L, network.receive(500L, true));
        assertEquals(200L, storage.stored, "simulated receive changed nothing");
        assertEquals(
            1000000L,
            controller.energy()
                .stored());

        assertEquals(1000L, network.receive(1000L, false));
        assertEquals(1000L, storage.stored, "connector storage filled first");
        assertEquals(
            1000200L,
            controller.energy()
                .stored(),
            "the rest went to the controller");
        assertEquals(1001200L, network.stored());

        assertEquals(500L, network.extract(500L, false));
        assertEquals(500L, storage.stored, "connector storage supplies extraction first");
        assertEquals(
            1000200L,
            controller.energy()
                .stored());

        assertEquals(600700L, network.extract(700000L, false));
        assertEquals(0L, storage.stored);
        assertEquals(
            400000L,
            controller.energy()
                .stored(),
            "controller spare energy keeps its reserve");
    }
}
