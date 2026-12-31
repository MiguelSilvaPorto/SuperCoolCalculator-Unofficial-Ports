package io.github.miguelsilvaporto.sccport.storage;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.inventory.InventoryLargeChest;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;

import io.github.miguelsilvaporto.sccport.fluid.FluidSide;

/**
 * The one place that decides which storage stands at a position and side: what a Storage Connector
 * touches. It reads exactly one block, joins both halves of a double chest, follows the rules of an
 * {@link ISidedInventory} for the touched side and knows the storages of other mods
 * ({@link StorageAdapters}). A block listed in the config ({@link StorageConfig}) is refused because
 * it drops or loses what is put into it.
 *
 * <p>
 * A storage of another mod that throws is left out of that one operation and logged once per type.
 * What really moved is read back from the storage, so nothing is lost or duplicated. Side rules
 * follow Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), StorageConnectorBlockEntity.
 */
public final class StorageAccess {

    private static final int NO_SIDE = -1;
    private static final int[][] HORIZONTAL = { { -1, 0 }, { 1, 0 }, { 0, -1 }, { 0, 1 } };
    /** Stands for "any item" when an empty slot is asked for its size. */
    private static final ItemStack ANY_ITEM = new ItemStack(new Item(), 1);

    private static volatile Set<String> refusedTypes = normalize(
        Collections.singletonList(StorageConfig.DEFAULT_REFUSED));

    private StorageAccess() {}

    /**
     * Says whether two connectors reach the same storage. It holds the storage object itself, so it is
     * only good for one look at the network and must not be kept.
     */
    public static final class StorageKey {

        private final Object worldKey;
        private final Object identity;
        private final int side;

        private StorageKey(Object worldKey, Object identity, int side) {
            this.worldKey = worldKey;
            this.identity = identity;
            this.side = side;
        }

        @Override
        public boolean equals(Object obj) {
            if (!(obj instanceof StorageKey)) {
                return false;
            }
            StorageKey other = (StorageKey) obj;
            return identity == other.identity && side == other.side && Objects.equals(worldKey, other.worldKey);
        }

        @Override
        public int hashCode() {
            return 31 * System.identityHashCode(identity) + side;
        }
    }

    public enum TargetStatus {

        OK,
        UNLOADED,
        NO_CONTAINER,
        REFUSED,
        FOREIGN_ERROR
    }

    /** Read-side connector filter: tells whether an item must stay hidden from this view. */
    interface ItemVisibility {

        boolean hidden(ItemStack stack);
    }

    public static final class Target {

        private final Storage storage;
        private final TargetStatus status;

        private Target(Storage storage, TargetStatus status) {
            this.storage = storage;
            this.status = status;
        }

        public Storage storage() {
            return storage;
        }

        public TargetStatus status() {
            return status;
        }
    }

    /** The fluids of the ME network behind a block, or null when it belongs to none. */
    public static FluidSide meFluids(TileEntity tile, int side) {
        return StorageAdapters.meFluids(tile, side);
    }

    /** Whether Applied Energistics 2 is installed. */
    public static boolean hasMeNetworks() {
        return StorageAdapters.HAS_AE2;
    }

    public static Storage at(StorageWorld world, int x, int y, int z, int side) {
        return inspect(world, x, y, z, side, null).storage();
    }

    public static StorageKey key(StorageWorld world, int x, int y, int z, int side) {
        Storage storage = at(world, x, y, z, side);
        return storage == null ? null : storage.key();
    }

    public static Target inspect(StorageWorld world, int x, int y, int z, int side) {
        return inspect(world, x, y, z, side, null);
    }

    /**
     * Like {@link #inspect(StorageWorld, int, int, int, int)}, but leaves out every drawer and stack that
     * is already in {@code seen} and adds the others. Reading a whole network with one set counts
     * everything once, even when connectors reach the same items through different blocks or sides.
     * Such a storage is only for reading.
     */
    static Target inspect(StorageWorld world, int x, int y, int z, int side, Set<Object> seen) {
        return inspect(world, x, y, z, side, seen, null);
    }

    static Target inspect(StorageWorld world, int x, int y, int z, int side, Set<Object> seen,
        ItemVisibility visibility) {
        if (world == null || side < 0 || side > 5) {
            return new Target(null, TargetStatus.NO_CONTAINER);
        }
        TileEntity tile;
        try {
            if (!world.isLoaded(x, y, z)) {
                return new Target(null, TargetStatus.UNLOADED);
            }
            tile = world.getTileEntity(x, y, z);
        } catch (RuntimeException e) {
            StorageFailures.logOnce("world", e);
            return new Target(null, TargetStatus.FOREIGN_ERROR);
        } catch (LinkageError e) {
            StorageFailures.logOnce("world", e);
            return new Target(null, TargetStatus.FOREIGN_ERROR);
        }
        if (tile == null) {
            return new Target(null, TargetStatus.NO_CONTAINER);
        }
        if (isRefused(world, x, y, z, tile)) {
            return new Target(null, TargetStatus.REFUSED);
        }
        try {
            return resolve(world, x, y, z, side, tile, seen, visibility);
        } catch (RuntimeException e) {
            StorageFailures.logOnce(StorageFailures.typeName(tile), e);
        } catch (LinkageError e) {
            StorageFailures.logOnce(StorageFailures.typeName(tile), e);
        }
        return new Target(null, TargetStatus.FOREIGN_ERROR);
    }

    private static final class SubnetKey {

        private final Object identity;

        private SubnetKey(Object identity) {
            this.identity = identity;
        }

        @Override
        public boolean equals(Object obj) {
            return obj instanceof SubnetKey && ((SubnetKey) obj).identity == identity;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(identity);
        }
    }

    private static Target resolve(StorageWorld world, int x, int y, int z, int side, TileEntity tile, Set<Object> seen,
        ItemVisibility visibility) {
        if (tile instanceof SubnetStorage) {
            BulkStorage subnet = ((SubnetStorage) tile).subnetStorage();
            if (subnet == null) {
                return new Target(null, TargetStatus.NO_CONTAINER);
            }
            if (seen != null && !seen.add(new SubnetKey(subnet.getStorageIdentity()))) {
                return new Target(null, TargetStatus.REFUSED);
            }
            Storage storage = new Storage(
                subnet,
                new StorageKey(world.worldKey(), subnet.getStorageIdentity(), NO_SIDE));
            return new Target(storage, subnet.getSlotCount() == 0 ? TargetStatus.REFUSED : TargetStatus.OK);
        }
        BulkStorage bulk;
        int keySide = NO_SIDE;
        IInventory known = tile instanceof TileEntityChest || tile instanceof BulkStorage ? null
            : StorageAdapters.wrapKnownStorage(tile, seen == null ? newSeen() : seen, visibility);
        if (tile instanceof TileEntityChest) {
            bulk = chest(world, x, y, z, (TileEntityChest) tile);
        } else if (tile instanceof BulkStorage) {
            // Own vault storage blocks expose long counts directly; wrapping them as a plain
            // IInventory would cap each slot at int stack size and lose kinds.
            bulk = (BulkStorage) tile;
        } else if (known != null) {
            bulk = known instanceof BulkStorage ? (BulkStorage) known : new InventoryBulkStorage(known);
        } else if (StorageAdapters.isKnownStorage(tile)) {
            // Creative, or every drawer of it was seen already.
            return new Target(null, TargetStatus.REFUSED);
        } else if ((bulk = StorageAdapters.meNetwork(tile, side)) != null) {
            keySide = NO_SIDE;
        } else if (!(tile instanceof IInventory)) {
            return new Target(null, TargetStatus.NO_CONTAINER);
        } else if (tile instanceof ISidedInventory) {
            bulk = new InventoryBulkStorage((IInventory) tile, side);
            keySide = side;
        } else {
            IInventory shared = StorageAdapters.sharedStorage((IInventory) tile);
            IInventory inventory = shared == null ? (IInventory) tile : shared;
            if (inventory instanceof ISidedInventory) {
                bulk = new InventoryBulkStorage(inventory, side);
                keySide = side;
            } else {
                bulk = new InventoryBulkStorage(inventory, inventory);
            }
        }

        if (seen != null) {
            if (bulk instanceof InventoryBulkStorage) {
                ((InventoryBulkStorage) bulk).countOnce(seen, visibility);
            } else if (bulk instanceof SingleItemBulkStorage) {
                ((SingleItemBulkStorage) bulk).countOnce(seen, visibility);
            }
        }
        Storage storage = new Storage(bulk, new StorageKey(world.worldKey(), bulk.getStorageIdentity(), keySide));
        int slots = bulk.getSlotCount();
        if (bulk instanceof GuardedStorage) {
            Throwable failure = ((GuardedStorage) bulk).takeFailure();
            if (failure != null) {
                StorageFailures.logOnce(StorageFailures.typeName(bulk), failure);
                return new Target(null, TargetStatus.FOREIGN_ERROR);
            }
        }
        return new Target(storage, slots == 0 ? TargetStatus.REFUSED : TargetStatus.OK);
    }

    /** Both halves of a double chest give the same storage, in the same order. */
    private static BulkStorage chest(StorageWorld world, int x, int y, int z, TileEntityChest chest) {
        Integer type = world.getChestType(x, y, z);
        if (type != null) {
            for (int[] offset : HORIZONTAL) {
                int nx = x + offset[0];
                int nz = z + offset[1];
                if (!world.isLoaded(nx, y, nz) || !type.equals(world.getChestType(nx, y, nz))) {
                    continue;
                }
                TileEntity neighbour = world.getTileEntity(nx, y, nz);
                if (neighbour instanceof TileEntityChest && neighbour != chest) {
                    TileEntityChest other = (TileEntityChest) neighbour;
                    boolean otherFirst = offset[0] + offset[1] < 0;
                    TileEntityChest first = otherFirst ? other : chest;
                    TileEntityChest second = otherFirst ? chest : other;
                    return new InventoryBulkStorage(
                        new InventoryLargeChest("container.chestDouble", first, second),
                        first);
                }
            }
        }
        return new InventoryBulkStorage(chest, chest);
    }

    static Set<Object> newSeen() {
        return new HashSet<Object>();
    }

    static Set<Object> newSeen(int expectedEntries) {
        return new HashSet<Object>(Math.max(16, expectedEntries));
    }

    private static boolean isRefused(StorageWorld world, int x, int y, int z, TileEntity tile) {
        Set<String> refused = refusedTypes;
        if (refused.isEmpty()) {
            return false;
        }
        if (refused.contains(
            tile.getClass()
                .getName()
                .toLowerCase(Locale.ROOT))) {
            return true;
        }
        try {
            String name = world.getBlockName(x, y, z);
            return name != null && refused.contains(
                name.trim()
                    .toLowerCase(Locale.ROOT));
        } catch (RuntimeException e) {
            return false;
        } catch (LinkageError e) {
            return false;
        }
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

    /** Configured refused storage names, for the diagnostics report. */
    public static Set<String> refusedStorages() {
        return Collections.unmodifiableSet(new java.util.TreeSet<String>(refusedTypes));
    }

    private static Set<String> normalize(Collection<String> names) {
        Set<String> normalized = new HashSet<String>();
        if (names != null) {
            for (String name : names) {
                if (name != null && !name.trim()
                    .isEmpty()) {
                    normalized.add(
                        name.trim()
                            .toLowerCase(Locale.ROOT));
                }
            }
        }
        return Collections.unmodifiableSet(normalized);
    }

    /** One storage as seen through one connector. */
    public static final class Storage {

        private final BulkStorage bulk;
        private final StorageKey key;
        private boolean broken;

        private Storage(BulkStorage bulk, StorageKey key) {
            this.bulk = bulk;
            this.key = key;
        }

        public BulkStorage bulk() {
            return bulk;
        }

        public StorageKey key() {
            return key;
        }

        public boolean isSided() {
            return key.side != NO_SIDE;
        }

        public int slotCount() {
            return bulk.getSlotCount();
        }

        /** True when the last reading failed. */
        public boolean isBroken() {
            return broken;
        }

        /** How many items fit in all: the real size of a slot that has an item, a normal stack for others. */
        public long capacity() {
            long fixed = bulk.totalCapacity();
            if (fixed >= 0L) {
                return fixed;
            }
            long total = 0L;
            for (int slot = 0; slot < bulk.getSlotCount(); slot++) {
                ItemStack stored = bulk.getPrototype(slot);
                total += Math.max(0L, bulk.getCapacity(slot, stored == null ? ANY_ITEM : stored));
            }
            if (bulk instanceof GuardedStorage) {
                Throwable failure = ((GuardedStorage) bulk).takeFailure();
                if (failure != null) {
                    broken = true;
                    StorageFailures.logOnce(StorageFailures.typeName(bulk), failure);
                    return 0L;
                }
            }
            return total;
        }

        public Map<ItemKey, Long> list() {
            Map<ItemKey, Long> items = StorageLogic.listOne(bulk);
            broken = items == null;
            return broken ? new LinkedHashMap<ItemKey, Long>() : items;
        }

        public long count(ItemKey wanted) {
            return wanted == null ? 0L : StorageLogic.countOne(bulk, wanted);
        }

        /** Used slots and all slots. */
        public long[] slotUsage() {
            StorageSummary summary = StorageLogic.summarize(Collections.singletonList(bulk));
            return new long[] { summary.getSlotsUsed(), summary.getSlotsTotal() };
        }

        /** Returns what did not fit, or null. */
        public ItemStack insert(ItemStack input, boolean simulate) {
            return StorageLogic.insert(Collections.singletonList(bulk), input, simulate);
        }

        ItemStack insertTracked(ItemStack input, boolean simulate, List<StorageLogic.SlotChange> changes) {
            return StorageLogic.insert(Collections.singletonList(bulk), input, simulate, changes);
        }

        /** Takes up to {@code amount}, also more than one stack. Returns null when there is nothing. */
        public ItemStack extract(ItemKey wanted, int amount, boolean simulate) {
            if (wanted == null || amount <= 0) {
                return null;
            }
            long taken = StorageLogic.extractKey(Collections.singletonList(bulk), wanted, amount, simulate);
            return taken <= 0L ? null : wanted.toStack((int) taken);
        }

        ItemStack extractTracked(ItemKey wanted, int amount, boolean simulate, List<StorageLogic.SlotChange> changes) {
            if (wanted == null || amount <= 0) {
                return null;
            }
            long taken = StorageLogic.extractKey(Collections.singletonList(bulk), wanted, amount, simulate, changes);
            return taken <= 0L ? null : wanted.toStack((int) taken);
        }
    }
}
