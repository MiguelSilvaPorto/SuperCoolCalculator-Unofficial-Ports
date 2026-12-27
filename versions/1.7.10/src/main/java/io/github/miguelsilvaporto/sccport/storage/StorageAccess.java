package io.github.miguelsilvaporto.sccport.storage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * The one place that decides which storage stands at a position and side. A connector reads the
 * block directly in front of it through the side it touches ({@link ISidedInventory} rules for
 * insert and extract), combines both halves of a double chest, and produces the key used to count
 * a storage only once even when several connectors reach it.
 *
 * <p>
 * A storage of another mod that throws is left out and logged once per storage type; an insert
 * or extract that fails half way is rolled back from a snapshot before the exception is swallowed,
 * so items are never lost or duplicated by a broken container. Side rules and store keys follow
 * Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), StorageConnectorBlockEntity.
 */
public final class StorageAccess {

    public static final int NO_SIDE = -1;
    private static final Logger LOG = LogManager.getLogger("scc_unofficial");
    private static final Set<Class<?>> LOGGED_TYPES = Collections
        .newSetFromMap(new ConcurrentHashMap<Class<?>, Boolean>());
    private static final Map<Class<?>, AtomicInteger> LOG_COUNTS = new ConcurrentHashMap<Class<?>, AtomicInteger>();
    private static final Map<Object, Boolean> FAILED = Collections.synchronizedMap(new WeakHashMap<Object, Boolean>());
    private static final int[][] HORIZONTAL = { { -1, 0 }, { 1, 0 }, { 0, -1 }, { 0, 1 } };

    private StorageAccess() {}

    public static final class StorageKey {

        private final Object worldKey;
        private final int x;
        private final int y;
        private final int z;
        private final int side;

        public StorageKey(Object worldKey, int x, int y, int z, int side) {
            this.worldKey = worldKey;
            this.x = x;
            this.y = y;
            this.z = z;
            this.side = side;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof StorageKey)) {
                return false;
            }
            StorageKey other = (StorageKey) obj;
            return x == other.x && y == other.y
                && z == other.z
                && side == other.side
                && Objects.equals(worldKey, other.worldKey);
        }

        @Override
        public int hashCode() {
            int result = Objects.hashCode(worldKey);
            result = 31 * result + x;
            result = 31 * result + y;
            result = 31 * result + z;
            result = 31 * result + side;
            return result;
        }

        @Override
        public String toString() {
            return "StorageKey[" + x + "," + y + "," + z + " side=" + side + "]";
        }
    }

    public enum TargetStatus {

        OK,
        UNLOADED,
        NO_CONTAINER,
        REFUSED,
        FOREIGN_ERROR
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

    public static Storage at(StorageWorld world, int x, int y, int z, int side) {
        return inspect(world, x, y, z, side).storage();
    }

    /**
     * Inspects the storage at a position/side without touching its contents. Distinguishes a
     * missing container, an unloaded chunk, a container that refuses this side and a container
     * of another mod that threw.
     */
    public static Target inspect(StorageWorld world, int x, int y, int z, int side) {
        if (world == null || !safeLoaded(world, x, y, z)) {
            return new Target(null, TargetStatus.UNLOADED);
        }
        TileEntity tile;
        try {
            tile = world.getTileEntity(x, y, z);
        } catch (Throwable thrown) {
            LOG.warn("A storage at {}, {}, {} could not be read and is left out: {}", x, y, z, thrown.toString());
            return new Target(null, TargetStatus.FOREIGN_ERROR);
        }
        if (!(tile instanceof IInventory)) {
            return new Target(null, TargetStatus.NO_CONTAINER);
        }
        if (isFailed(tile)) {
            return new Target(null, TargetStatus.FOREIGN_ERROR);
        }
        IInventory main = (IInventory) tile;
        if (main != tile && isFailed(main)) {
            return new Target(null, TargetStatus.FOREIGN_ERROR);
        }

        List<Object> identities = new ArrayList<Object>(4);
        identities.add(tile);
        if (main != tile) {
            identities.add(main);
        }

        int normX = x;
        int normY = y;
        int normZ = z;
        List<IInventory> inventories = new ArrayList<IInventory>(2);
        inventories.add(main);

        if (tile instanceof TileEntityChest) {
            DoubleChest doubleChest;
            try {
                doubleChest = findDoubleChest(world, x, y, z, (TileEntityChest) tile);
            } catch (Throwable thrown) {
                fail(identities, main.getClass(), "locate a double chest", thrown);
                return new Target(null, TargetStatus.FOREIGN_ERROR);
            }
            if (doubleChest != null) {
                TileEntityChest other = doubleChest.chest;
                if (isFailed(other)) {
                    return new Target(null, TargetStatus.FOREIGN_ERROR);
                }
                identities.add(other);
                inventories.add(other);
                if (compare(doubleChest.x, doubleChest.y, doubleChest.z, normX, normY, normZ) < 0) {
                    normX = doubleChest.x;
                    normY = doubleChest.y;
                    normZ = doubleChest.z;
                }
            }
        }

        int accessSide = side < 0 || side > 5 ? 0 : side;
        List<Source> sources = new ArrayList<Source>(inventories.size());
        for (IInventory inventory : inventories) {
            try {
                sources.add(new Source(inventory, accessSide));
            } catch (Throwable thrown) {
                fail(identities, inventory.getClass(), "inspect", thrown);
                return new Target(null, TargetStatus.FOREIGN_ERROR);
            }
        }

        boolean sided = false;
        for (Source source : sources) {
            if (source.sided != null) {
                sided = true;
                break;
            }
        }

        List<SlotRef> slots = new ArrayList<SlotRef>();
        for (Source source : sources) {
            for (int slot : source.slots) {
                slots.add(new SlotRef(source, slot));
            }
        }
        Object worldKey = world.worldKey();
        int keySide = sided ? accessSide : NO_SIDE;
        StorageKey key = new StorageKey(worldKey, normX, normY, normZ, keySide);
        Storage storage = new Storage(
            identities,
            sources,
            slots,
            accessSide,
            sided,
            key,
            sources.get(0).stackLimit,
            inventories.get(0)
                .getClass());
        return new Target(storage, storage.slotCount() == 0 ? TargetStatus.REFUSED : TargetStatus.OK);
    }

    /** Key of the storage at a position/side, without reading any contents. */
    public static StorageKey key(StorageWorld world, int x, int y, int z, int side) {
        Storage storage = at(world, x, y, z, side);
        return storage == null ? null : storage.key;
    }

    private static boolean safeLoaded(StorageWorld world, int x, int y, int z) {
        try {
            return world.isLoaded(x, y, z);
        } catch (Throwable thrown) {
            return false;
        }
    }

    private static DoubleChest findDoubleChest(StorageWorld world, int x, int y, int z, TileEntityChest chest) {
        Integer type = world.getChestType(x, y, z);
        if (type == null) {
            return null;
        }
        for (int[] offset : HORIZONTAL) {
            int nx = x + offset[0];
            int nz = z + offset[1];
            if (!safeLoaded(world, nx, y, nz)) {
                continue;
            }
            Integer neighbourType = world.getChestType(nx, y, nz);
            if (neighbourType == null || neighbourType.intValue() != type.intValue()) {
                continue;
            }
            TileEntity neighbour = world.getTileEntity(nx, y, nz);
            if (neighbour instanceof TileEntityChest && neighbour != chest) {
                return new DoubleChest(nx, y, nz, (TileEntityChest) neighbour);
            }
        }
        return null;
    }

    private static int compare(int x1, int y1, int z1, int x2, int y2, int z2) {
        if (x1 != x2) {
            return Integer.compare(x1, x2);
        }
        if (y1 != y2) {
            return Integer.compare(y1, y2);
        }
        return Integer.compare(z1, z2);
    }

    private static boolean isFailed(Object identity) {
        if (identity == null) {
            return false;
        }
        synchronized (FAILED) {
            return FAILED.containsKey(identity);
        }
    }

    private static void fail(List<Object> identities, Class<?> type, String operation, Throwable thrown) {
        synchronized (FAILED) {
            for (Object identity : identities) {
                if (identity != null) {
                    FAILED.put(identity, Boolean.TRUE);
                }
            }
        }
        logFailure(type, operation, thrown);
    }

    static void logFailure(Class<?> type, String operation, Throwable thrown) {
        Class<?> safeType = type == null ? Object.class : type;
        AtomicInteger count = LOG_COUNTS.computeIfAbsent(safeType, k -> new AtomicInteger());
        if (LOGGED_TYPES.add(safeType)) {
            count.incrementAndGet();
            LOG.warn(
                "Storage type {} failed during {} - leaving this storage out of the network: {}",
                safeType.getName(),
                operation,
                thrown == null ? "unknown error" : thrown.toString());
        }
    }

    static boolean failureLogged(Class<?> type) {
        return LOGGED_TYPES.contains(type);
    }

    static int failureLogCount(Class<?> type) {
        AtomicInteger count = LOG_COUNTS.get(type);
        return count == null ? 0 : count.get();
    }

    static void resetFailuresForTests() {
        synchronized (FAILED) {
            FAILED.clear();
        }
        LOGGED_TYPES.clear();
        LOG_COUNTS.clear();
    }

    private static final class DoubleChest {

        private final int x;
        private final int y;
        private final int z;
        private final TileEntityChest chest;

        private DoubleChest(int x, int y, int z, TileEntityChest chest) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.chest = chest;
        }
    }

    private static final class Source {

        private final IInventory inventory;
        private final ISidedInventory sided;
        private final int stackLimit;
        private final int[] slots;

        private Source(IInventory inventory, int side) {
            this.inventory = inventory;
            this.sided = inventory instanceof ISidedInventory ? (ISidedInventory) inventory : null;
            int size = inventory.getSizeInventory();
            if (size < 0) {
                throw new IllegalArgumentException("negative inventory size " + size);
            }
            this.stackLimit = inventory.getInventoryStackLimit();
            int[] accessible;
            if (sided != null) {
                accessible = sided.getAccessibleSlotsFromSide(side);
                if (accessible == null) {
                    accessible = new int[0];
                }
            } else {
                accessible = new int[size];
                for (int i = 0; i < size; i++) {
                    accessible[i] = i;
                }
            }
            List<Integer> valid = new ArrayList<Integer>(accessible.length);
            for (int slot : accessible) {
                if (slot >= 0 && slot < size) {
                    valid.add(Integer.valueOf(slot));
                }
            }
            this.slots = new int[valid.size()];
            for (int i = 0; i < slots.length; i++) {
                slots[i] = valid.get(i)
                    .intValue();
            }
        }
    }

    private static final class SlotRef {

        private final Source source;
        private final int slot;

        private SlotRef(Source source, int slot) {
            this.source = source;
            this.slot = slot;
        }
    }

    private enum Mode {
        READ,
        INSERT,
        EXTRACT
    }

    public static final class Storage {

        private final List<Object> identities;
        private final List<Source> sources;
        private final List<SlotRef> slots;
        private final int side;
        private final boolean sided;
        private final StorageKey key;
        private final int stackLimit;
        private final Class<?> type;
        private boolean broken;

        private Storage(List<Object> identities, List<Source> sources, List<SlotRef> slots, int side, boolean sided,
            StorageKey key, int stackLimit, Class<?> type) {
            this.identities = identities;
            this.sources = sources;
            this.slots = slots;
            this.side = side;
            this.sided = sided;
            this.key = key;
            this.stackLimit = stackLimit;
            this.type = type;
        }

        public StorageKey key() {
            return key;
        }

        public boolean isSided() {
            return sided;
        }

        public int slotCount() {
            return slots.size();
        }

        public int stackLimit() {
            return stackLimit;
        }

        public boolean isBroken() {
            if (broken) {
                return true;
            }
            synchronized (FAILED) {
                for (Object identity : identities) {
                    if (FAILED.containsKey(identity)) {
                        broken = true;
                        return true;
                    }
                }
            }
            return false;
        }

        private void markBroken(Source source, String operation, Throwable thrown) {
            broken = true;
            Class<?> failedType = source == null || source.inventory == null ? type : source.inventory.getClass();
            synchronized (FAILED) {
                for (Object identity : identities) {
                    if (identity != null) {
                        FAILED.put(identity, Boolean.TRUE);
                    }
                }
            }
            logFailure(failedType, operation, thrown);
        }

        public Map<ItemKey, Long> list() {
            if (isBroken()) {
                return new LinkedHashMap<ItemKey, Long>();
            }
            View view = new View(this, Mode.READ);
            Map<ItemKey, Long> totals;
            try {
                totals = StorageLogic.list(Collections.<IInventory>singletonList(view));
            } catch (Throwable thrown) {
                markBroken(view.failedSource(), "list items", thrown);
                return new LinkedHashMap<ItemKey, Long>();
            }
            if (view.failed || isBroken()) {
                return new LinkedHashMap<ItemKey, Long>();
            }
            return totals;
        }

        public long count(ItemKey wanted) {
            if (wanted == null || isBroken()) {
                return 0L;
            }
            View view = new View(this, Mode.READ);
            long total = 0L;
            for (int i = 0; i < slots.size(); i++) {
                ItemStack stack = view.getStackInSlot(i);
                if (view.failed) {
                    return 0L;
                }
                if (stack != null && stack.stackSize > 0 && wanted.matches(stack)) {
                    total += stack.stackSize;
                }
            }
            if (isBroken()) {
                return 0L;
            }
            return total;
        }

        public long[] slotUsage() {
            if (isBroken()) {
                return new long[] { 0L, 0L };
            }
            View view = new View(this, Mode.READ);
            long used = 0L;
            for (int i = 0; i < slots.size(); i++) {
                ItemStack stack = view.getStackInSlot(i);
                if (view.failed) {
                    return new long[] { 0L, 0L };
                }
                if (stack != null && stack.stackSize > 0 && stack.getItem() != null) {
                    used++;
                }
            }
            return new long[] { used, slots.size() };
        }

        public ItemStack insert(ItemStack input, boolean simulate) {
            if (input == null || input.stackSize <= 0 || isBroken() || slots.isEmpty()) {
                return input == null ? null : input.copy();
            }
            View view = new View(this, Mode.INSERT);
            if (simulate) {
                ItemStack remainder;
                try {
                    remainder = StorageLogic.insert(Collections.<IInventory>singletonList(view), input, true);
                } catch (Throwable thrown) {
                    markBroken(view.failedSource(), "insert items", thrown);
                    return input.copy();
                }
                if (view.failed || isBroken()) {
                    return input.copy();
                }
                return remainder;
            }

            List<ItemStack> snapshot = snapshot(view);
            if (snapshot == null) {
                return input.copy();
            }
            ItemStack remainder;
            try {
                remainder = StorageLogic.insert(Collections.<IInventory>singletonList(view), input, false);
            } catch (Throwable thrown) {
                markBroken(view.failedSource(), "insert items", thrown);
                restore(snapshot);
                return input.copy();
            }
            if (view.failed || isBroken()) {
                restore(snapshot);
                return input.copy();
            }
            return remainder;
        }

        public ItemStack extract(ItemKey key, int amount, boolean simulate) {
            if (key == null || amount <= 0 || isBroken() || slots.isEmpty()) {
                return null;
            }
            ItemStack prototype = key.toStack(1);
            if (prototype == null) {
                return null;
            }
            View view = new View(this, Mode.EXTRACT);
            if (simulate) {
                ItemStack result;
                try {
                    result = StorageLogic
                        .extractMany(Collections.<IInventory>singletonList(view), prototype, amount, true);
                } catch (Throwable thrown) {
                    markBroken(view.failedSource(), "extract items", thrown);
                    return null;
                }
                if (view.failed || isBroken()) {
                    return null;
                }
                return result;
            }

            List<ItemStack> snapshot = snapshot(view);
            if (snapshot == null) {
                return null;
            }
            ItemStack result;
            try {
                result = StorageLogic
                    .extractMany(Collections.<IInventory>singletonList(view), prototype, amount, false);
            } catch (Throwable thrown) {
                markBroken(view.failedSource(), "extract items", thrown);
                restore(snapshot);
                return null;
            }
            if (view.failed || isBroken()) {
                restore(snapshot);
                return null;
            }
            return result;
        }

        private List<ItemStack> snapshot(View view) {
            List<ItemStack> snapshot = new ArrayList<ItemStack>(slots.size());
            for (SlotRef ref : slots) {
                try {
                    ItemStack stack = ref.source.inventory.getStackInSlot(ref.slot);
                    snapshot.add(stack == null ? null : stack.copy());
                } catch (Throwable thrown) {
                    markBroken(ref.source, "read items", thrown);
                    return null;
                }
            }
            return snapshot;
        }

        private void restore(List<ItemStack> snapshot) {
            for (int i = 0; i < slots.size() && i < snapshot.size(); i++) {
                SlotRef ref = slots.get(i);
                try {
                    ref.source.inventory.setInventorySlotContents(ref.slot, snapshot.get(i));
                } catch (Throwable thrown) {
                    LOG.error("Could not restore a slot of a failed storage at {}: {}", key, thrown.toString());
                }
            }
        }
    }

    private static final class View implements IInventory {

        private final Storage storage;
        private final Mode mode;
        private boolean failed;
        private Source failedSource;

        private View(Storage storage, Mode mode) {
            this.storage = storage;
            this.mode = mode;
        }

        private Source failedSource() {
            return failedSource;
        }

        private void fail(Source source, String operation, Throwable thrown) {
            failed = true;
            if (failedSource == null) {
                failedSource = source;
            }
            storage.markBroken(source, operation, thrown);
        }

        @Override
        public int getSizeInventory() {
            return storage.slots.size();
        }

        @Override
        public ItemStack getStackInSlot(int index) {
            if (failed || index < 0 || index >= storage.slots.size()) {
                return null;
            }
            SlotRef ref = storage.slots.get(index);
            try {
                ItemStack stack = ref.source.inventory.getStackInSlot(ref.slot);
                if (mode == Mode.EXTRACT && ref.source.sided != null
                    && stack != null
                    && stack.stackSize > 0
                    && !ref.source.sided.canExtractItem(ref.slot, stack, storage.side)) {
                    return null;
                }
                return stack;
            } catch (Throwable thrown) {
                fail(ref.source, "get a stack", thrown);
                return null;
            }
        }

        @Override
        public ItemStack decrStackSize(int index, int count) {
            ItemStack stack = getStackInSlot(index);
            if (stack == null || failed) {
                return null;
            }
            ItemStack taken;
            if (stack.stackSize <= count) {
                taken = stack;
                setInventorySlotContents(index, null);
            } else {
                taken = stack.splitStack(count);
                setInventorySlotContents(index, stack);
            }
            if (failed) {
                return null;
            }
            markDirty();
            return taken;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int index) {
            return getStackInSlot(index);
        }

        @Override
        public void setInventorySlotContents(int index, ItemStack stack) {
            if (failed || index < 0 || index >= storage.slots.size()) {
                return;
            }
            SlotRef ref = storage.slots.get(index);
            try {
                ref.source.inventory.setInventorySlotContents(ref.slot, stack);
            } catch (Throwable thrown) {
                fail(ref.source, "set a stack", thrown);
            }
        }

        @Override
        public String getInventoryName() {
            return "scc_connector";
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }

        @Override
        public int getInventoryStackLimit() {
            return storage.stackLimit;
        }

        @Override
        public void markDirty() {
            if (failed) {
                return;
            }
            for (Source source : storage.sources) {
                try {
                    source.inventory.markDirty();
                } catch (Throwable thrown) {
                    fail(source, "mark changed", thrown);
                    return;
                }
            }
        }

        @Override
        public boolean isUseableByPlayer(EntityPlayer player) {
            return false;
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int index, ItemStack stack) {
            if (failed || mode != Mode.INSERT || index < 0 || index >= storage.slots.size()) {
                return false;
            }
            SlotRef ref = storage.slots.get(index);
            try {
                if (ref.source.sided != null && !ref.source.sided.canInsertItem(ref.slot, stack, storage.side)) {
                    return false;
                }
                return ref.source.inventory.isItemValidForSlot(ref.slot, stack);
            } catch (Throwable thrown) {
                fail(ref.source, "check a slot", thrown);
                return false;
            }
        }
    }

}
