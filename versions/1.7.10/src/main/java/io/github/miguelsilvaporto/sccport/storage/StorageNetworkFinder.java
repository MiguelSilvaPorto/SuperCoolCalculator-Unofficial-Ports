package io.github.miguelsilvaporto.sccport.storage;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Queue;
import java.util.Set;

import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.world.World;

/** Finds the storage inventories connected to a Storage Hub by flood filling loaded blocks. */
public final class StorageNetworkFinder {

    /** Same limit as the original mod (version 1.7.3). */
    public static final int MAX_NETWORK_BLOCKS = 4096;

    private static final int[][] NEIGHBOUR_OFFSETS = { { 1, 0, 0 }, { -1, 0, 0 }, { 0, 1, 0 }, { 0, -1, 0 },
        { 0, 0, 1 }, { 0, 0, -1 } };

    private StorageNetworkFinder() {}

    public static List<IInventory> find(World world, int x, int y, int z) {
        if (world == null) {
            return new ArrayList<IInventory>();
        }
        return find(new WorldStorageWorld(world), x, y, z);
    }

    static List<IInventory> find(StorageWorld world, int x, int y, int z) {
        List<IInventory> inventories = new ArrayList<IInventory>();
        if (world == null) {
            return inventories;
        }
        boolean startLoaded;
        try {
            startLoaded = world.isLoaded(x, y, z);
        } catch (RuntimeException e) {
            return inventories;
        } catch (LinkageError e) {
            return inventories;
        }
        if (!startLoaded) {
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

                TileEntity tileEntity;
                try {
                    tileEntity = world.getTileEntity(nx, ny, nz);
                } catch (RuntimeException e) {
                    StorageFailures.logOnce("world", e);
                    continue;
                } catch (LinkageError e) {
                    StorageFailures.logOnce("world", e);
                    continue;
                }
                if (!isStorageInventory(tileEntity)) {
                    continue;
                }
                // A refused block (for example Botania's open crate) is not storage and the flood
                // does not cross it.
                if (StorageAccess.isRefused(world, nx, ny, nz, tileEntity)) {
                    continue;
                }

                StorageAccess.ResolvedStorage resolved;
                try {
                    resolved = StorageAccess.resolve(world, nx, ny, nz, 0, state.seenDrawers);
                } catch (RuntimeException e) {
                    StorageFailures.logOnce(
                        tileEntity.getClass()
                            .getName(),
                        e);
                    resolved = null;
                } catch (LinkageError e) {
                    StorageFailures.logOnce(
                        tileEntity.getClass()
                            .getName(),
                        e);
                    resolved = null;
                }

                if (tileEntity instanceof TileEntityChest) {
                    TileEntityChest chest = (TileEntityChest) tileEntity;
                    if (resolved != null && resolved.hasChestNeighbor) {
                        Position adjacentPosition = new Position(
                            resolved.chestNeighborX,
                            resolved.chestNeighborY,
                            resolved.chestNeighborZ);
                        if (!visited.contains(adjacentPosition)) {
                            if (visited.size() + 2 > MAX_NETWORK_BLOCKS) {
                                return inventories;
                            }
                            visited.add(next);
                            visited.add(adjacentPosition);
                            state.add(resolved.inventory);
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
                    if (resolved != null) {
                        state.add(resolved.inventory);
                    }
                }
            }
        }
        return inventories;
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
        final Set<Object> seenDrawers = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());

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
                Object identity;
                try {
                    identity = ((BulkStorage) inventory).getStorageIdentity();
                } catch (RuntimeException e) {
                    StorageFailures.logOnce(StorageFailures.typeName(inventory), e);
                    return;
                } catch (LinkageError e) {
                    StorageFailures.logOnce(StorageFailures.typeName(inventory), e);
                    return;
                }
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
            ArrayList<ItemStack> references;
            try {
                int size = inventory.getSizeInventory();
                references = new ArrayList<ItemStack>(Math.max(0, size));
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
            } catch (RuntimeException e) {
                StorageFailures.logOnce(
                    inventory.getClass()
                        .getName(),
                    e);
                return;
            } catch (LinkageError e) {
                StorageFailures.logOnce(
                    inventory.getClass()
                        .getName(),
                    e);
                return;
            }
            inventories.put(inventory, Boolean.TRUE);
            for (ItemStack stack : references) {
                stackReferences.put(stack, Boolean.TRUE);
            }
            result.add(inventory);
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
