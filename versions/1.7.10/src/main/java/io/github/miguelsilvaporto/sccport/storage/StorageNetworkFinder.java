package io.github.miguelsilvaporto.sccport.storage;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Queue;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.block.BlockChest;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.inventory.InventoryLargeChest;
import net.minecraft.item.ItemStack;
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

    private StorageNetworkFinder() {}

    public static List<IInventory> find(World world, int x, int y, int z) {
        if (world == null) {
            return new ArrayList<IInventory>();
        }
        return find(new WorldStorageWorld(world), x, y, z);
    }

    static List<IInventory> find(StorageWorld world, int x, int y, int z) {
        List<IInventory> inventories = new ArrayList<IInventory>();
        if (world == null || !world.isLoaded(x, y, z)) {
            return inventories;
        }

        Set<Position> visited = new HashSet<Position>();
        Queue<Position> queue = new ArrayDeque<Position>();
        Position start = new Position(x, y, z);
        visited.add(start);
        queue.add(start);
        FinderState state = new FinderState(inventories);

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
                        return inventories;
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
                                return inventories;
                            }
                            visited.add(next);
                            visited.add(adjacentPosition);
                            state.add(new InventoryLargeChest("container.chestDouble", chest, adjacent.chest));
                            queue.add(next);
                            queue.add(adjacentPosition);
                            continue;
                        }
                    }
                    if (visited.size() + 1 > MAX_NETWORK_BLOCKS) {
                        return inventories;
                    }
                    visited.add(next);
                    state.add(chest);
                    queue.add(next);
                } else {
                    if (visited.size() + 1 > MAX_NETWORK_BLOCKS) {
                        return inventories;
                    }
                    visited.add(next);
                    queue.add(next);
                    addStorages(tileEntity, state);
                }
            }
        }
        return inventories;
    }

    private static void addStorages(TileEntity tileEntity, FinderState state) {
        IInventory wrapped = StorageAdapters.wrapKnownStorage(tileEntity, state.seenDrawers);
        if (wrapped != null) {
            state.add(wrapped);
            return;
        }
        if (StorageAdapters.isKnownStorage(tileEntity)) {
            return;
        }
        if (!(tileEntity instanceof IInventory)) {
            return;
        }
        IInventory inventory = (IInventory) tileEntity;
        IInventory shared = StorageAdapters.sharedStorage(inventory);
        state.add(shared == null ? inventory : shared);
    }

    static boolean isStorageInventory(TileEntity tileEntity) {
        if (tileEntity == null) {
            return false;
        }
        if (tileEntity instanceof IInventory && !(tileEntity instanceof ISidedInventory)) {
            return true;
        }
        return StorageAdapters.isKnownStorage(tileEntity);
    }

    private static final class FinderState {

        private final List<IInventory> result;
        private final IdentityHashMap<IInventory, Boolean> inventories = new IdentityHashMap<IInventory, Boolean>();
        private final IdentityHashMap<Object, Boolean> storageIdentities = new IdentityHashMap<Object, Boolean>();
        private final IdentityHashMap<ItemStack, Boolean> stackReferences = new IdentityHashMap<ItemStack, Boolean>();
        private final Set<Object> seenDrawers = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());

        private FinderState(List<IInventory> result) {
            this.result = result;
        }

        private void add(IInventory inventory) {
            if (inventory == null) {
                return;
            }
            if (inventory instanceof BulkStorage) {
                if (inventories.containsKey(inventory)) {
                    return;
                }
                Object identity = ((BulkStorage) inventory).getStorageIdentity();
                if (identity != null && storageIdentities.containsKey(identity)) {
                    return;
                }
                inventories.put(inventory, Boolean.TRUE);
                if (identity != null) {
                    storageIdentities.put(identity, Boolean.TRUE);
                }
                result.add(inventory);
                return;
            }
            if (inventories.containsKey(inventory)) {
                return;
            }
            int size = inventory.getSizeInventory();
            ArrayList<ItemStack> references = new ArrayList<ItemStack>(size);
            for (int slot = 0; slot < size; slot++) {
                ItemStack stack = inventory.getStackInSlot(slot);
                if (stack == null) {
                    continue;
                }
                if (stackReferences.containsKey(stack)) {
                    return;
                }
                references.add(stack);
            }
            inventories.put(inventory, Boolean.TRUE);
            for (ItemStack stack : references) {
                stackReferences.put(stack, Boolean.TRUE);
            }
            result.add(inventory);
        }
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
