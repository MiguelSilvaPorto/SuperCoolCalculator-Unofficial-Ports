package io.github.miguelsilvaporto.sccport.storage;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.block.BlockChest;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.inventory.InventoryLargeChest;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.block.BlockStorageHub;

/** Finds the storage inventories connected to a Storage Hub by flood filling loaded blocks. */
public final class StorageNetworkFinder {

    /** Same limit as the original mod (version 1.7.3). */
    public static final int MAX_NETWORK_BLOCKS = 4096;

    private static final int[][] NEIGHBOUR_OFFSETS = { { 1, 0, 0 }, { -1, 0, 0 }, { 0, 1, 0 }, { 0, -1, 0 },
        { 0, 0, 1 }, { 0, 0, -1 } };
    private static final int[][] HORIZONTAL_OFFSETS = { { -1, 0 }, { 1, 0 }, { 0, -1 }, { 0, 1 } };

    /** Result of a network search, including whether the block limit cut the search short. */
    public static final class Result {

        private final List<IInventory> inventories;
        private final boolean limitReached;

        private Result(List<IInventory> inventories, boolean limitReached) {
            this.inventories = inventories;
            this.limitReached = limitReached;
        }

        public List<IInventory> getInventories() {
            return inventories;
        }

        /**
         * True when the network reached {@link #MAX_NETWORK_BLOCKS} or a further block would have
         * exceeded the limit.
         */
        public boolean isLimitReached() {
            return limitReached;
        }
    }

    private StorageNetworkFinder() {}

    public static List<IInventory> find(World world, int x, int y, int z) {
        return findWithStatus(world, x, y, z).getInventories();
    }

    public static Result findWithStatus(World world, int x, int y, int z) {
        if (world == null) {
            return new Result(new ArrayList<IInventory>(), false);
        }
        return findWithStatus(new WorldStorageWorld(world), x, y, z);
    }

    static List<IInventory> find(StorageWorld world, int x, int y, int z) {
        return findWithStatus(world, x, y, z).getInventories();
    }

    static Result findWithStatus(StorageWorld world, int x, int y, int z) {
        List<IInventory> inventories = new ArrayList<IInventory>();
        if (world == null || !world.isLoaded(x, y, z)) {
            return new Result(inventories, false);
        }

        Set<Position> visited = new HashSet<Position>();
        Queue<Position> queue = new ArrayDeque<Position>();
        Position start = new Position(x, y, z);
        visited.add(start);
        queue.add(start);

        while (!queue.isEmpty()) {
            Position current = queue.poll();
            for (int[] offset : NEIGHBOUR_OFFSETS) {
                int nx = current.x + offset[0];
                int ny = current.y + offset[1];
                int nz = current.z + offset[2];
                if (!world.isLoaded(nx, ny, nz)) {
                    continue;
                }
                Position next = new Position(nx, ny, nz);
                if (visited.contains(next)) {
                    continue;
                }
                if (world.isHub(nx, ny, nz)) {
                    if (visited.size() >= MAX_NETWORK_BLOCKS) {
                        return new Result(inventories, true);
                    }
                    visited.add(next);
                    queue.add(next);
                    continue;
                }

                TileEntity tileEntity = world.getTileEntity(nx, ny, nz);
                if (!isStorageInventory(tileEntity)) {
                    continue;
                }

                if (tileEntity instanceof TileEntityChest) {
                    TileEntityChest chest = (TileEntityChest) tileEntity;
                    Integer chestType = world.getChestType(nx, ny, nz);
                    AdjacentChest adjacent = chestType == null ? null
                        : findAdjacentChest(world, chestType.intValue(), nx, ny, nz, chest);
                    if (adjacent != null) {
                        Position adjacentPosition = adjacent.position;
                        if (!visited.contains(adjacentPosition)) {
                            if (visited.size() + 2 > MAX_NETWORK_BLOCKS) {
                                return new Result(inventories, true);
                            }
                            visited.add(next);
                            visited.add(adjacentPosition);
                            inventories.add(new InventoryLargeChest("container.chestDouble", chest, adjacent.chest));
                            queue.add(next);
                            queue.add(adjacentPosition);
                            continue;
                        }
                    }
                    if (visited.size() + 1 > MAX_NETWORK_BLOCKS) {
                        return new Result(inventories, true);
                    }
                    visited.add(next);
                    inventories.add(chest);
                    queue.add(next);
                } else {
                    if (visited.size() + 1 > MAX_NETWORK_BLOCKS) {
                        return new Result(inventories, true);
                    }
                    visited.add(next);
                    inventories.add((IInventory) tileEntity);
                    queue.add(next);
                }
            }
        }
        return new Result(inventories, visited.size() >= MAX_NETWORK_BLOCKS);
    }

    static boolean isStorageInventory(TileEntity tileEntity) {
        return tileEntity instanceof IInventory && !(tileEntity instanceof ISidedInventory);
    }

    private static AdjacentChest findAdjacentChest(StorageWorld world, int chestType, int x, int y, int z,
        TileEntityChest chest) {
        for (int[] offset : HORIZONTAL_OFFSETS) {
            int nx = x + offset[0];
            int nz = z + offset[1];
            if (!world.isLoaded(nx, y, nz)) {
                continue;
            }
            Integer neighbourType = world.getChestType(nx, y, nz);
            if (neighbourType == null || neighbourType.intValue() != chestType) {
                continue;
            }
            TileEntity neighbour = world.getTileEntity(nx, y, nz);
            if (neighbour instanceof TileEntityChest && neighbour != chest) {
                return new AdjacentChest(new Position(nx, y, nz), (TileEntityChest) neighbour);
            }
        }
        return null;
    }

    private static final class WorldStorageWorld implements StorageWorld {

        private final World world;

        private WorldStorageWorld(World world) {
            this.world = world;
        }

        @Override
        public boolean isLoaded(int x, int y, int z) {
            return world.blockExists(x, y, z);
        }

        @Override
        public boolean isHub(int x, int y, int z) {
            return world.getBlock(x, y, z) instanceof BlockStorageHub;
        }

        @Override
        public TileEntity getTileEntity(int x, int y, int z) {
            return world.getTileEntity(x, y, z);
        }

        @Override
        public Integer getChestType(int x, int y, int z) {
            Block block = world.getBlock(x, y, z);
            if (!(block instanceof BlockChest)) {
                return null;
            }
            return Integer.valueOf(((BlockChest) block).field_149956_a);
        }
    }

    private static final class AdjacentChest {

        private final Position position;
        private final TileEntityChest chest;

        private AdjacentChest(Position position, TileEntityChest chest) {
            this.position = position;
            this.chest = chest;
        }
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
    }
}
