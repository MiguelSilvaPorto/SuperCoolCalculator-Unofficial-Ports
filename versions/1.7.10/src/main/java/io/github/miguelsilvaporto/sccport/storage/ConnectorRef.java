package io.github.miguelsilvaporto.sccport.storage;

import java.util.AbstractMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * View of one Storage Connector (either a part of a cable tile entity or a standalone connector
 * block) for the network view. It holds no contents: every read resolves the target storage and
 * its live stacks anew. Connector rules adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * {@code de/scc/calculator/network/StorageConnectorBlockEntity.java}.
 */
public final class ConnectorRef {

    public interface Lifecycle {

        boolean alive();

        void changed();
    }

    private final StorageWorld world;
    private final int x;
    private final int y;
    private final int z;
    private final int side;
    private final ConnectorState state;
    private final Lifecycle lifecycle;
    private final boolean selfTarget;

    public ConnectorRef(StorageWorld world, int x, int y, int z, int side, ConnectorState state, Lifecycle lifecycle) {
        this(world, x, y, z, side, state, lifecycle, false);
    }

    /**
     * @param selfTarget true for a storage block that is its own storage connector: its target is
     *                   its own position instead of the neighbour in front of it (original
     *                   {@code SccStorageBlockEntity.storagePos()})
     */
    public ConnectorRef(StorageWorld world, int x, int y, int z, int side, ConnectorState state, Lifecycle lifecycle,
        boolean selfTarget) {
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.side = side;
        this.state = state;
        this.lifecycle = lifecycle;
        this.selfTarget = selfTarget;
    }

    /** True when this connector reads and writes the block it sits in. */
    public boolean targetsSelf() {
        return selfTarget;
    }

    public StorageWorld world() {
        return world;
    }

    public int x() {
        return x;
    }

    public int y() {
        return y;
    }

    public int z() {
        return z;
    }

    /** Part side on a cable host, or -1 for a standalone connector block. */
    public int side() {
        return side;
    }

    public ConnectorState state() {
        return state;
    }

    public int facing() {
        return state.facing();
    }

    public ForgeDirection direction() {
        return ForgeDirection.getOrientation(facing());
    }

    public int targetX() {
        return selfTarget ? x : x + direction().offsetX;
    }

    public int targetY() {
        return selfTarget ? y : y + direction().offsetY;
    }

    public int targetZ() {
        return selfTarget ? z : z + direction().offsetZ;
    }

    public int targetSide() {
        return selfTarget ? 0
            : direction().getOpposite()
                .ordinal();
    }

    public boolean alive() {
        return lifecycle == null || lifecycle.alive();
    }

    public void markChanged() {
        if (lifecycle != null) {
            lifecycle.changed();
        }
        NetworkCache.invalidate(world);
    }

    public boolean reads() {
        return state.flow()
            .reads();
    }

    public boolean writes() {
        return state.flow()
            .writes();
    }

    public StorageAccess.Storage storage() {
        if (!alive()) {
            return null;
        }
        return StorageAccess.at(world, targetX(), targetY(), targetZ(), targetSide());
    }

    /** De-duplication key; null when this connector does not read. */
    public StorageAccess.StorageKey storeKey() {
        if (!reads()) {
            return null;
        }
        StorageAccess.Storage storage = storage();
        return storage == null ? null : storage.key();
    }

    public boolean hidden(Item item) {
        return item != null && state.hidesFiltered()
            && !state.filter()
                .acceptsItem(item);
    }

    public boolean hidden(ItemStack stack) {
        return stack != null && state.hidesFiltered()
            && !state.filter()
                .accepts(stack);
    }

    public boolean hidden(ItemKey key) {
        return key != null && state.hidesFiltered()
            && !state.filter()
                .acceptsKey(key);
    }

    private StorageAccess.ItemVisibility visibility() {
        if (!state.hidesFiltered()) {
            return null;
        }
        return new StorageAccess.ItemVisibility() {

            @Override
            public boolean hidden(ItemStack stack) {
                return ConnectorRef.this.hidden(stack);
            }
        };
    }

    /** The storage without what {@code seen} holds; see {@link StorageAccess}. */
    private StorageAccess.Storage unseen(Set<Object> seen) {
        return StorageAccess.inspect(world, targetX(), targetY(), targetZ(), targetSide(), seen, visibility())
            .storage();
    }

    /** Read-side storage with the shared dedup set, or null when this connector does not read. */
    StorageAccess.Storage readStorage(Set<Object> seen) {
        if (!alive() || !reads()) {
            return null;
        }
        return unseen(seen);
    }

    /**
     * Our own storage blocks belong to the network by themselves; with a connector on them too they would be counted
     * twice. Item by item, since the filter of one connector may hide what another one shows.
     */
    private static boolean firstLook(StorageAccess.Storage storage, Set<Object> seen, ItemKey key) {
        return seen == null || !(storage.bulk() instanceof TileEntity)
            || seen.add(new AbstractMap.SimpleImmutableEntry<Object, Object>(storage.key(), key));
    }

    void collect(Map<ItemKey, Long> totals, Set<Object> seen) {
        if (!alive() || !reads()) {
            return;
        }
        StorageAccess.Storage storage = unseen(seen);
        if (storage == null) {
            return;
        }
        Map<ItemKey, Long> here = storage.list();
        boolean hide = state.hidesFiltered();
        for (Map.Entry<ItemKey, Long> entry : here.entrySet()) {
            ItemKey key = entry.getKey();
            if (hide && hidden(key) || !firstLook(storage, seen, key)) {
                continue;
            }
            Long current = totals.get(key);
            totals.put(
                key,
                Long.valueOf(
                    (current == null ? 0L : current.longValue()) + entry.getValue()
                        .longValue()));
        }
    }

    long count(ItemKey key, Set<Object> seen) {
        if (key == null || !alive() || !reads() || hidden(key)) {
            return 0L;
        }
        StorageAccess.Storage storage = unseen(seen);
        return storage == null || !firstLook(storage, seen, key) ? 0L : storage.count(key);
    }

    long[] slotUsage(Set<Object> seen) {
        if (!alive() || !reads()) {
            return new long[] { 0L, 0L };
        }
        StorageAccess.Storage storage = unseen(seen);
        if (storage == null || !firstLook(storage, seen, null)) {
            return new long[] { 0L, 0L };
        }
        return storage.slotUsage();
    }

    public ItemStack insert(ItemStack input, boolean simulate) {
        if (input == null || input.stackSize <= 0) {
            return input;
        }
        if (!alive() || !writes()) {
            return input;
        }
        if (!state.filter()
            .accepts(input)) {
            return input;
        }
        StorageAccess.Storage storage = storage();
        if (storage == null) {
            return input;
        }
        return storage.insert(input, simulate);
    }

    ItemStack insertTracked(ItemStack input, boolean simulate, List<StorageLogic.SlotChange> changes) {
        if (input == null || input.stackSize <= 0) {
            return input;
        }
        if (!alive() || !writes()) {
            return input;
        }
        if (!state.filter()
            .accepts(input)) {
            return input;
        }
        StorageAccess.Storage storage = storage();
        if (storage == null) {
            return input;
        }
        return storage.insertTracked(input, simulate, changes);
    }

    public ItemStack extract(ItemKey key, int amount, boolean simulate) {
        if (key == null || amount <= 0 || !alive() || !reads() || hidden(key)) {
            return null;
        }
        StorageAccess.Storage storage = storage();
        if (storage == null) {
            return null;
        }
        return storage.extract(key, amount, simulate);
    }

    ItemStack extractTracked(ItemKey key, int amount, boolean simulate, List<StorageLogic.SlotChange> changes) {
        if (key == null || amount <= 0 || !alive() || !reads() || hidden(key)) {
            return null;
        }
        StorageAccess.Storage storage = storage();
        if (storage == null) {
            return null;
        }
        return storage.extractTracked(key, amount, simulate, changes);
    }

    /**
     * Takes back what this connector accepted moments ago, even when it is export-only and never
     * read by the network. Used only to undo a failed insert.
     */
    public ItemStack extractForRollback(ItemKey key, int amount, boolean simulate) {
        if (key == null || amount <= 0 || !alive()) {
            return null;
        }
        StorageAccess.Storage storage = storage();
        if (storage == null) {
            return null;
        }
        return storage.extract(key, amount, simulate);
    }

    public boolean prefers(ItemStack stack) {
        return alive() && writes()
            && state.filter()
                .prefers(stack);
    }

    /** True when this connector targets a block that currently offers an inventory. */
    public boolean hasStorage() {
        return storage() != null;
    }
}
