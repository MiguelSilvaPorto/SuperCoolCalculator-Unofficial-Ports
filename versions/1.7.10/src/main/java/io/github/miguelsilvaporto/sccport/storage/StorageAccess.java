package io.github.miguelsilvaporto.sccport.storage;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Set;

import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.inventory.InventoryLargeChest;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.world.World;

/**
 * Entry point for one block of storage touched from one side: what the Storage Connector points
 * at. Unlike a network scan this reads exactly one block, combining both halves of a double chest.
 *
 * <p>
 * A block listed in the config (see {@link StorageConfig}) is refused because it drops or loses
 * what is put into it. Any other {@link IInventory} is accepted; an {@link ISidedInventory} only
 * exposes the slots accessible from the touched side and respects {@code canInsertItem} and
 * {@code canExtractItem}.
 *
 * <p>
 * Shared storages keep one identity: two Ender Storage chests of the same colours return the same
 * underlying storage object, two halves of a double chest return the same canonical chest tile
 * entity, and a Storage Drawers slave returns the identity of its controller.
 */
public final class StorageAccess {

    private static final int[][] HORIZONTAL_OFFSETS = { { -1, 0 }, { 1, 0 }, { 0, -1 }, { 0, 1 } };

    private static volatile Set<String> refusedTypes = normalize(
        Collections.singletonList(StorageConfig.DEFAULT_REFUSED));

    private StorageAccess() {}

    /** Returns the storage at the position touched from {@code side}, or null when there is none. */
    public static BulkStorage at(World world, int x, int y, int z, int side) {
        if (world == null) {
            return null;
        }
        ResolvedStorage resolved = resolve(new WorldStorageWorld(world), x, y, z, side, newSeenDrawers());
        return resolved == null ? null : resolved.storage;
    }

    static BulkStorage at(StorageWorld world, int x, int y, int z, int side) {
        ResolvedStorage resolved = resolve(world, x, y, z, side, newSeenDrawers());
        return resolved == null ? null : resolved.storage;
    }

    static ResolvedStorage resolve(StorageWorld world, int x, int y, int z, int side, Set<Object> seenDrawers) {
        if (world == null || side < 0 || side > 5) {
            return null;
        }
        boolean loaded;
        try {
            loaded = world.isLoaded(x, y, z);
        } catch (RuntimeException e) {
            return null;
        } catch (LinkageError e) {
            return null;
        }
        if (!loaded) {
            return null;
        }
        TileEntity tileEntity;
        try {
            tileEntity = world.getTileEntity(x, y, z);
        } catch (RuntimeException e) {
            StorageFailures.logOnce("world", e);
            return null;
        } catch (LinkageError e) {
            StorageFailures.logOnce("world", e);
            return null;
        }
        if (tileEntity == null || isRefused(world, x, y, z, tileEntity)) {
            return null;
        }
        try {
            if (tileEntity instanceof TileEntityChest) {
                return resolveChest(world, x, y, z, (TileEntityChest) tileEntity);
            }
            Set<Object> drawers = seenDrawers == null ? newSeenDrawers() : seenDrawers;
            IInventory wrapped = StorageAdapters.wrapKnownStorage(tileEntity, drawers);
            if (wrapped != null) {
                BulkStorage storage = wrapped instanceof BulkStorage ? (BulkStorage) wrapped
                    : new InventoryBulkStorage(wrapped);
                return new ResolvedStorage(storage, wrapped);
            }
            if (StorageAdapters.isKnownStorage(tileEntity)) {
                // Creative or otherwise unusable known storage: present in the world, but left out.
                return null;
            }
            if (!(tileEntity instanceof IInventory)) {
                return null;
            }
            IInventory inventory = (IInventory) tileEntity;
            if (!(inventory instanceof ISidedInventory)) {
                IInventory shared = StorageAdapters.sharedStorage(inventory);
                if (shared != null) {
                    inventory = shared;
                }
            }
            BulkStorage storage;
            if (inventory instanceof ISidedInventory) {
                storage = new InventoryBulkStorage(inventory, side);
            } else {
                storage = new InventoryBulkStorage(inventory, inventory);
            }
            return new ResolvedStorage(storage, inventory);
        } catch (RuntimeException e) {
            StorageFailures.logOnce(
                tileEntity.getClass()
                    .getName(),
                e);
            return null;
        } catch (LinkageError e) {
            StorageFailures.logOnce(
                tileEntity.getClass()
                    .getName(),
                e);
            return null;
        }
    }

    private static ResolvedStorage resolveChest(StorageWorld world, int x, int y, int z, TileEntityChest chest) {
        AdjacentChest adjacent = findAdjacentChest(world, x, y, z, chest);
        if (adjacent == null) {
            return new ResolvedStorage(new InventoryBulkStorage(chest, chest), chest);
        }
        TileEntityChest first;
        TileEntityChest second;
        if (isBeforeOrEqual(adjacent.x, adjacent.y, adjacent.z, x, y, z)) {
            first = adjacent.chest;
            second = chest;
        } else {
            first = chest;
            second = adjacent.chest;
        }
        InventoryLargeChest large = new InventoryLargeChest("container.chestDouble", first, second);
        ResolvedStorage resolved = new ResolvedStorage(new InventoryBulkStorage(large, first), large);
        resolved.hasChestNeighbor = true;
        resolved.chestNeighborX = adjacent.x;
        resolved.chestNeighborY = adjacent.y;
        resolved.chestNeighborZ = adjacent.z;
        return resolved;
    }

    private static AdjacentChest findAdjacentChest(StorageWorld world, int x, int y, int z, TileEntityChest chest) {
        Integer chestType;
        try {
            chestType = world.getChestType(x, y, z);
        } catch (RuntimeException e) {
            StorageFailures.logOnce(
                chest.getClass()
                    .getName(),
                e);
            return null;
        } catch (LinkageError e) {
            StorageFailures.logOnce(
                chest.getClass()
                    .getName(),
                e);
            return null;
        }
        if (chestType == null) {
            return null;
        }
        for (int[] offset : HORIZONTAL_OFFSETS) {
            int nx = x + offset[0];
            int nz = z + offset[1];
            boolean loaded;
            try {
                loaded = world.isLoaded(nx, y, nz);
            } catch (RuntimeException e) {
                continue;
            } catch (LinkageError e) {
                continue;
            }
            if (!loaded) {
                continue;
            }
            try {
                Integer neighborType = world.getChestType(nx, y, nz);
                if (neighborType == null || neighborType.intValue() != chestType.intValue()) {
                    continue;
                }
                TileEntity neighbor = world.getTileEntity(nx, y, nz);
                if (neighbor instanceof TileEntityChest && neighbor != chest) {
                    return new AdjacentChest(nx, y, nz, (TileEntityChest) neighbor);
                }
            } catch (RuntimeException e) {
                StorageFailures.logOnce(
                    chest.getClass()
                        .getName(),
                    e);
                return null;
            } catch (LinkageError e) {
                StorageFailures.logOnce(
                    chest.getClass()
                        .getName(),
                    e);
                return null;
            }
        }
        return null;
    }

    private static boolean isBeforeOrEqual(int ax, int ay, int az, int bx, int by, int bz) {
        if (ax != bx) {
            return ax < bx;
        }
        if (ay != by) {
            return ay < by;
        }
        return az <= bz;
    }

    static boolean isRefused(StorageWorld world, int x, int y, int z, TileEntity tileEntity) {
        Set<String> refused = refusedTypes;
        if (refused.isEmpty() || tileEntity == null) {
            return false;
        }
        String tileName = tileEntity.getClass()
            .getName()
            .toLowerCase(Locale.ROOT);
        if (refused.contains(tileName)) {
            return true;
        }
        String blockName = null;
        try {
            blockName = world.getBlockName(x, y, z);
        } catch (RuntimeException e) {
            // An unknown block name still leaves the tile entity class as the key.
        } catch (LinkageError e) {
            // Same as above.
        }
        return blockName != null && refused.contains(
            blockName.trim()
                .toLowerCase(Locale.ROOT));
    }

    static void setRefusedStorages(Collection<String> names) {
        refusedTypes = normalize(names);
    }

    static void resetRefusedStorages() {
        setRefusedStorages(Collections.singletonList(StorageConfig.DEFAULT_REFUSED));
    }

    static int refusedCount() {
        return refusedTypes.size();
    }

    private static Set<String> normalize(Collection<String> names) {
        Set<String> normalized = new HashSet<String>();
        if (names != null) {
            for (String name : names) {
                if (name == null) {
                    continue;
                }
                String trimmed = name.trim();
                if (trimmed.length() > 0) {
                    normalized.add(trimmed.toLowerCase(Locale.ROOT));
                }
            }
        }
        return Collections.unmodifiableSet(normalized);
    }

    private static Set<Object> newSeenDrawers() {
        return Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
    }

    static final class ResolvedStorage {

        final BulkStorage storage;
        final IInventory inventory;
        boolean hasChestNeighbor;
        int chestNeighborX;
        int chestNeighborY;
        int chestNeighborZ;

        ResolvedStorage(BulkStorage storage, IInventory inventory) {
            this.storage = storage;
            this.inventory = inventory;
        }
    }

    private static final class AdjacentChest {

        private final int x;
        private final int y;
        private final int z;
        private final TileEntityChest chest;

        private AdjacentChest(int x, int y, int z, TileEntityChest chest) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.chest = chest;
        }
    }
}
