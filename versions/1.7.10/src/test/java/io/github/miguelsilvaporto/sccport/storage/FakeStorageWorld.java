package io.github.miguelsilvaporto.sccport.storage;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;

/**
 * In-memory {@link StorageWorld} for flood fill tests. Reading anything other than the loaded flag
 * at an unloaded position throws an error so tests catch accesses to unloaded positions.
 */
final class FakeStorageWorld implements StorageWorld {

    private final Map<Position, Cell> cells = new HashMap<Position, Cell>();
    private final Set<Position> loaded = new HashSet<Position>();

    FakeStorageWorld hub(int x, int y, int z) {
        Position position = new Position(x, y, z);
        Cell cell = new Cell();
        cell.hub = true;
        loaded.add(position);
        cells.put(position, cell);
        return this;
    }

    FakeStorageWorld chest(int x, int y, int z, int chestType, TileEntityChest chest) {
        Position position = new Position(x, y, z);
        Cell cell = new Cell();
        cell.tileEntity = chest;
        cell.chestType = Integer.valueOf(chestType);
        loaded.add(position);
        cells.put(position, cell);
        return this;
    }

    FakeStorageWorld tile(int x, int y, int z, TileEntity tileEntity) {
        return tile(x, y, z, tileEntity, null);
    }

    FakeStorageWorld tile(int x, int y, int z, TileEntity tileEntity, String blockName) {
        Position position = new Position(x, y, z);
        Cell cell = new Cell();
        cell.tileEntity = tileEntity;
        cell.blockName = blockName;
        loaded.add(position);
        cells.put(position, cell);
        return this;
    }

    @Override
    public boolean isLoaded(int x, int y, int z) {
        return loaded.contains(new Position(x, y, z));
    }

    @Override
    public boolean isHub(int x, int y, int z) {
        return cellAt(x, y, z).hub;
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

    private Cell cellAt(int x, int y, int z) {
        Position position = new Position(x, y, z);
        if (!loaded.contains(position)) {
            throw new AssertionError("Read content at unloaded position " + position);
        }
        return cells.get(position);
    }

    private static final class Cell {

        private boolean hub;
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
