package io.github.miguelsilvaporto.sccport.storage;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraftforge.common.util.ForgeDirection;

import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageConnector;

/**
 * In-memory {@link StorageWorld} for network tests. Reading anything other than the loaded flag
 * at an unloaded position throws an error so tests catch accesses to unloaded positions.
 */
public class FakeStorageWorld implements StorageWorld {

    private final Map<Position, Cell> cells = new HashMap<Position, Cell>();
    private final Set<Position> loaded = new HashSet<Position>();
    private int dimension;

    FakeStorageWorld cable(int x, int y, int z) {
        putCable(x, y, z, true);
        return this;
    }

    TileEntityCable putCable(int x, int y, int z, boolean hasCable) {
        TileEntityCable cable = new TileEntityCable(hasCable);
        Position position = new Position(x, y, z);
        Cell cell = new Cell();
        cell.tileEntity = cable;
        cell.networkNode = true;
        cell.cable = hasCable;
        loaded.add(position);
        cells.put(position, cell);
        return cable;
    }

    TileEntityCable putHost(int x, int y, int z) {
        return putCable(x, y, z, false);
    }

    TileEntityStorageConnector putConnector(int x, int y, int z, int facing) {
        TileEntityStorageConnector connector = new TileEntityStorageConnector(facing);
        Position position = new Position(x, y, z);
        Cell cell = new Cell();
        cell.tileEntity = connector;
        cell.networkNode = true;
        cell.cable = false;
        loaded.add(position);
        cells.put(position, cell);
        return connector;
    }

    TileEntityCable getCable(int x, int y, int z) {
        TileEntity tile = getTileEntity(x, y, z);
        return tile instanceof TileEntityCable ? (TileEntityCable) tile : null;
    }

    TileEntityStorageConnector getConnector(int x, int y, int z) {
        TileEntity tile = getTileEntity(x, y, z);
        return tile instanceof TileEntityStorageConnector ? (TileEntityStorageConnector) tile : null;
    }

    public FakeStorageWorld chest(int x, int y, int z, int chestType, TileEntityChest chest) {
        Position position = new Position(x, y, z);
        Cell cell = new Cell();
        cell.tileEntity = chest;
        cell.chestType = Integer.valueOf(chestType);
        loaded.add(position);
        cells.put(position, cell);
        return this;
    }

    /** The network of one cable at 0, 0, 0 with a connector on every side that touches a loaded block. */
    public NetworkView connected() {
        TileEntityCable cable = putCable(0, 0, 0, true);
        for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
            if (isLoaded(side.offsetX, side.offsetY, side.offsetZ)) {
                cable.addPart(side.ordinal(), new ConnectorState());
            }
        }
        return NetworkScanner.scan(this, 0, 0, 0);
    }

    FakeStorageWorld tile(int x, int y, int z, TileEntity tileEntity) {
        return tile(x, y, z, tileEntity, null);
    }

    FakeStorageWorld tile(int x, int y, int z, TileEntity tileEntity, String blockName) {
        Position position = new Position(x, y, z);
        Cell cell = new Cell();
        cell.tileEntity = tileEntity;
        cell.blockName = blockName;
        if (tileEntity instanceof TileEntityCable) {
            cell.networkNode = true;
            cell.cable = ((TileEntityCable) tileEntity).hasCable();
        } else if (tileEntity instanceof TileEntityStorageConnector) {
            cell.networkNode = true;
        }
        loaded.add(position);
        cells.put(position, cell);
        return this;
    }

    FakeStorageWorld dimension(int value) {
        this.dimension = value;
        return this;
    }

    /** Adds a loaded wireless/network node; the test owns the tile entity coordinates. */
    FakeStorageWorld putNode(int x, int y, int z, TileEntity tileEntity) {
        Position position = new Position(x, y, z);
        Cell cell = new Cell();
        cell.tileEntity = tileEntity;
        cell.networkNode = true;
        loaded.add(position);
        cells.put(position, cell);
        return this;
    }

    FakeStorageWorld remove(int x, int y, int z) {
        Position position = new Position(x, y, z);
        Cell cell = cells.get(position);
        if (cell != null) {
            cell.tileEntity = null;
            cell.networkNode = false;
            cell.cable = false;
            cell.chestType = null;
        }
        return this;
    }

    FakeStorageWorld unload(int x, int y, int z) {
        Position position = new Position(x, y, z);
        loaded.remove(position);
        return this;
    }

    @Override
    public boolean isLoaded(int x, int y, int z) {
        return loaded.contains(new Position(x, y, z));
    }

    @Override
    public boolean isNetworkNode(int x, int y, int z) {
        return cellAt(x, y, z).networkNode;
    }

    @Override
    public boolean isCable(int x, int y, int z) {
        return cellAt(x, y, z).cable;
    }

    @Override
    public TileEntity getTileEntity(int x, int y, int z) {
        return cellAt(x, y, z).tileEntity;
    }

    @Override
    public Integer getChestType(int x, int y, int z) {
        return cellAt(x, y, z).chestType;
    }

    @Override
    public String getBlockName(int x, int y, int z) {
        return cellAt(x, y, z).blockName;
    }

    @Override
    public Object worldKey() {
        return this;
    }

    private final Map<Integer, FakeStorageWorld> others = new HashMap<Integer, FakeStorageWorld>();

    /** Lets both worlds know each other, like loaded dimensions of one server. */
    FakeStorageWorld beside(FakeStorageWorld other) {
        others.put(Integer.valueOf(other.dimension), other);
        other.others.put(Integer.valueOf(dimension), this);
        return this;
    }

    @Override
    public StorageWorld other(int wanted) {
        return others.get(Integer.valueOf(wanted));
    }

    @Override
    public int dimension() {
        return dimension;
    }

    private Cell cellAt(int x, int y, int z) {
        Position position = new Position(x, y, z);
        if (!loaded.contains(position)) {
            throw new AssertionError("Read content at unloaded position " + position);
        }
        return cells.get(position);
    }

    private static final class Cell {

        private boolean networkNode;
        private boolean cable;
        private TileEntity tileEntity;
        private Integer chestType;
        private String blockName;
    }

    private static final class Position {

        private final int x;
        private final int y;
        private final int z;

        private Position(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof Position)) {
                return false;
            }
            Position other = (Position) obj;
            return x == other.x && y == other.y && z == other.z;
        }

        @Override
        public int hashCode() {
            int result = x;
            result = 31 * result + y;
            result = 31 * result + z;
            return result;
        }

        @Override
        public String toString() {
            return "(" + x + ", " + y + ", " + z + ")";
        }
    }
}
