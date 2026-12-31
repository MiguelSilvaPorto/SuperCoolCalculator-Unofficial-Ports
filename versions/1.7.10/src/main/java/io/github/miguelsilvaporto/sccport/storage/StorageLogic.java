package io.github.miguelsilvaporto.sccport.storage;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;

/**
 * Storage operations on a plain list of storages. This class is independent of the world so it
 * can be used by the network finder, by Storage Connector code and by tests without a running
 * game.
 *
 * <p>
 * A storage that throws is left out for the rest of the current operation and logged once per
 * storage type; it is tried again by the next operation.
 */
public final class StorageLogic {

    private StorageLogic() {}

    /** One slot that really lost or gained items in a storage operation. */
    static final class SlotChange {

        final BulkStorage storage;
        final int slot;
        final boolean insert;
        final long amount;

        SlotChange(BulkStorage storage, int slot, boolean insert, long amount) {
            this.storage = storage;
            this.slot = slot;
            this.insert = insert;
            this.amount = amount;
        }
    }

    /** Result of extracting from a known set of slots. */
    static final class SlotExtraction {

        long taken;
        int attempted;
        boolean storageFailed;
        final List<SlotChange> changes = new ArrayList<SlotChange>();
    }

    public static Map<ItemKey, Long> list(List<IInventory> inventories) {
        Operation operation = new Operation();
        return listResolved(resolveInventories(inventories, operation), operation);
    }

    public static Map<ItemKey, Long> list(Collection<? extends BulkStorage> storages) {
        Operation operation = new Operation();
        return listResolved(resolveStorages(storages, operation), operation);
    }

    public static ItemStack insert(List<IInventory> inventories, ItemStack input, boolean simulate) {
        Operation operation = new Operation();
        return insertResolved(resolveInventories(inventories, operation), input, simulate, operation, null);
    }

    public static ItemStack insert(Collection<? extends BulkStorage> storages, ItemStack input, boolean simulate) {
        Operation operation = new Operation();
        return insertResolved(resolveStorages(storages, operation), input, simulate, operation, null);
    }

    /** Like {@link #insert(Collection, ItemStack, boolean)} and records every slot that changed. */
    static ItemStack insert(Collection<? extends BulkStorage> storages, ItemStack input, boolean simulate,
        List<SlotChange> changes) {
        Operation operation = new Operation();
        return insertResolved(resolveStorages(storages, operation), input, simulate, operation, changes);
    }

    /** Inserts up to {@code amount} and returns the accepted amount. */
    public static long insertBulk(List<IInventory> inventories, ItemStack prototype, long amount, boolean simulate) {
        Operation operation = new Operation();
        return insertBulkResolved(resolveInventories(inventories, operation), prototype, amount, simulate, operation);
    }

    /** Inserts up to {@code amount} and returns the accepted amount. */
    public static long insertBulk(Collection<? extends BulkStorage> storages, ItemStack prototype, long amount,
        boolean simulate) {
        Operation operation = new Operation();
        return insertBulkResolved(resolveStorages(storages, operation), prototype, amount, simulate, operation);
    }

    public static ItemStack extract(List<IInventory> inventories, ItemStack prototype, int amount, boolean simulate) {
        Operation operation = new Operation();
        return extractResolved(resolveInventories(inventories, operation), prototype, amount, simulate, operation);
    }

    public static ItemStack extract(Collection<? extends BulkStorage> storages, ItemStack prototype, int amount,
        boolean simulate) {
        Operation operation = new Operation();
        return extractResolved(resolveStorages(storages, operation), prototype, amount, simulate, operation);
    }

    /** Extracts up to {@code amount} and returns the extracted amount. */
    public static long extractBulk(List<IInventory> inventories, ItemStack prototype, long amount, boolean simulate) {
        Operation operation = new Operation();
        return extractFrom(
            resolveInventories(inventories, operation),
            prototype,
            ItemKey.of(prototype),
            amount,
            simulate,
            operation,
            null);
    }

    /** Extracts up to {@code amount} and returns the extracted amount. */
    public static long extractBulk(Collection<? extends BulkStorage> storages, ItemStack prototype, long amount,
        boolean simulate) {
        Operation operation = new Operation();
        return extractFrom(
            resolveStorages(storages, operation),
            prototype,
            ItemKey.of(prototype),
            amount,
            simulate,
            operation,
            null);
    }

    /**
     * Extracts by key without building a prototype stack when the storage is keyed; storages without
     * a keyed index still get a prototype stack built lazily for their slot scan.
     */
    public static long extractKey(Collection<? extends BulkStorage> storages, ItemKey key, long amount,
        boolean simulate) {
        return extractKey(storages, key, amount, simulate, null);
    }

    /** Extracts by key and records every slot that lost items. */
    static long extractKey(Collection<? extends BulkStorage> storages, ItemKey key, long amount, boolean simulate,
        List<SlotChange> changes) {
        if (key == null || amount <= 0L) {
            return 0L;
        }
        Operation operation = new Operation();
        return extractFrom(resolveStorages(storages, operation), null, key, amount, simulate, operation, changes);
    }

    /** Extracts by key from plain inventories; the prototype is only built if a slot scan is needed. */
    public static long extractKey(List<IInventory> inventories, ItemKey key, long amount, boolean simulate) {
        if (key == null || amount <= 0L) {
            return 0L;
        }
        Operation operation = new Operation();
        return extractFrom(resolveInventories(inventories, operation), null, key, amount, simulate, operation, null);
    }

    public static StorageSummary summarize(List<IInventory> inventories) {
        Operation operation = new Operation();
        return summarizeResolved(resolveInventories(inventories, operation), operation);
    }

    public static StorageSummary summarize(Collection<? extends BulkStorage> storages) {
        Operation operation = new Operation();
        return summarizeResolved(resolveStorages(storages, operation), operation);
    }

    /** Contents of one storage, or null when it failed. */
    static Map<ItemKey, Long> listOne(BulkStorage storage) {
        Operation operation = new Operation();
        List<BulkStorage> resolved = resolveStorages(Collections.singletonList(storage), operation);
        Map<ItemKey, Long> items = listResolved(resolved, operation);
        return resolved.isEmpty() || !operation.check(storage) ? null : items;
    }

    /** Amount of one item in one storage; the same slots count as in a listing. */
    static long countOne(BulkStorage storage, ItemKey wanted) {
        Operation operation = new Operation();
        long total = 0L;
        if (wanted == null) {
            return 0L;
        }
        for (BulkStorage each : resolveStorages(Collections.singletonList(storage), operation)) {
            try {
                if (each.isKeyed()) {
                    long count = each.countKey(wanted);
                    if (!operation.check(each)) {
                        continue;
                    }
                    if (count > 0L) {
                        total += count;
                    }
                    continue;
                }
                for (int slot = 0; slot < each.getSlotCount(); slot++) {
                    long count = each.isCreative(slot) ? 0L : each.getCount(slot);
                    if (count > 0L && wanted.matches(each.getPrototype(slot))) {
                        total += count;
                    }
                }
            } catch (RuntimeException e) {
                operation.fail(each, e);
            } catch (LinkageError e) {
                operation.fail(each, e);
            }
        }
        return operation.check(storage) ? total : 0L;
    }

    private static Map<ItemKey, Long> listResolved(List<BulkStorage> storages, Operation operation) {
        Map<ItemKey, Long> totals = new LinkedHashMap<ItemKey, Long>();
        for (BulkStorage storage : storages) {
            if (!operation.check(storage)) {
                continue;
            }
            Map<ItemKey, Long> local = new LinkedHashMap<ItemKey, Long>();
            boolean ok = true;
            try {
                boolean visited = false;
                if (storage.isKeyed()) {
                    visited = storage.visitKeys(new BulkStorage.KeyVisitor() {

                        @Override
                        public boolean accept(ItemKey key, long count) {
                            if (key == null || count <= 0L) {
                                return true;
                            }
                            Long current = local.get(key);
                            local.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + count));
                            return true;
                        }
                    });
                }
                if (!operation.check(storage)) {
                    ok = false;
                }
                int size = visited || !ok ? 0 : storage.getSlotCount();
                for (int slot = 0; ok && slot < size; slot++) {
                    if (storage.isCreative(slot)) {
                        if (!operation.check(storage)) {
                            ok = false;
                        }
                        continue;
                    }
                    long count = storage.getCount(slot);
                    if (!operation.check(storage)) {
                        ok = false;
                        break;
                    }
                    if (count <= 0L) {
                        continue;
                    }
                    ItemStack prototype = storage.getPrototype(slot);
                    if (!operation.check(storage)) {
                        ok = false;
                        break;
                    }
                    if (prototype == null || prototype.getItem() == null) {
                        continue;
                    }
                    ItemKey key = ItemKey.of(prototype);
                    if (key == null) {
                        continue;
                    }
                    Long current = local.get(key);
                    local.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + count));
                }
            } catch (RuntimeException e) {
                operation.fail(storage, e);
                ok = false;
            } catch (LinkageError e) {
                operation.fail(storage, e);
                ok = false;
            }
            if (ok && operation.check(storage)) {
                for (Map.Entry<ItemKey, Long> entry : local.entrySet()) {
                    Long current = totals.get(entry.getKey());
                    totals.put(
                        entry.getKey(),
                        Long.valueOf(
                            (current == null ? 0L : current.longValue()) + entry.getValue()
                                .longValue()));
                }
            }
        }
        return totals;
    }

    private static StorageSummary summarizeResolved(List<BulkStorage> storages, Operation operation) {
        int inventoryCount = 0;
        long slotsUsed = 0L;
        long slotsTotal = 0L;
        long itemCount = 0L;
        for (BulkStorage storage : storages) {
            if (!operation.check(storage)) {
                continue;
            }
            int localInventories = 0;
            long localUsed = 0L;
            long localTotal = 0L;
            long localItems = 0L;
            boolean ok = true;
            try {
                int size = storage.getSlotCount();
                if (!operation.check(storage)) {
                    ok = false;
                }
                if (ok && size == 0) {
                    localInventories++;
                } else {
                    boolean counted = false;
                    for (int slot = 0; ok && slot < size; slot++) {
                        if (storage.isCreative(slot)) {
                            if (!operation.check(storage)) {
                                ok = false;
                            }
                            continue;
                        }
                        if (storage.isSlotHidden(slot)) {
                            continue;
                        }
                        if (!counted) {
                            localInventories++;
                            counted = true;
                        }
                        localTotal++;
                        long count = storage.getCount(slot);
                        if (!operation.check(storage)) {
                            ok = false;
                            break;
                        }
                        if (count > 0L) {
                            ItemStack prototype = storage.getPrototype(slot);
                            if (!operation.check(storage)) {
                                ok = false;
                                break;
                            }
                            if (prototype != null) {
                                localUsed++;
                                localItems += count;
                            }
                        }
                    }
                }
            } catch (RuntimeException e) {
                operation.fail(storage, e);
                ok = false;
            } catch (LinkageError e) {
                operation.fail(storage, e);
                ok = false;
            }
            if (ok && operation.check(storage)) {
                inventoryCount += localInventories;
                slotsUsed += localUsed;
                slotsTotal += localTotal;
                itemCount += localItems;
            }
        }
        return new StorageSummary(inventoryCount, slotsUsed, slotsTotal, itemCount);
    }

    private static ItemStack insertResolved(List<BulkStorage> storages, ItemStack input, boolean simulate,
        Operation operation, List<SlotChange> changes) {
        if (!isNonEmpty(input)) {
            return null;
        }
        ItemKey key = ItemKey.of(input);
        if (key == null) {
            return input.copy();
        }
        if (input.getMaxStackSize() <= 0) {
            return input.copy();
        }

        long remaining = input.stackSize;
        remaining = insertInto(storages, input, key, remaining, simulate, operation, changes);
        if (remaining <= 0L) {
            return null;
        }
        ItemStack remainder = input.copy();
        remainder.stackSize = (int) remaining;
        return remainder;
    }

    private static long insertBulkResolved(List<BulkStorage> storages, ItemStack prototype, long amount,
        boolean simulate, Operation operation) {
        if (!isNonEmpty(prototype) || amount <= 0L) {
            return 0L;
        }
        ItemKey key = ItemKey.of(prototype);
        if (key == null) {
            return 0L;
        }
        long remainder = insertInto(storages, prototype, key, amount, simulate, operation, null);
        return amount - remainder;
    }

    private static ItemStack extractResolved(List<BulkStorage> storages, ItemStack prototype, int amount,
        boolean simulate, Operation operation) {
        if (prototype == null || prototype.getItem() == null || amount <= 0) {
            return null;
        }
        int maxStackSize = prototype.getMaxStackSize();
        int wanted = Math.min(amount, maxStackSize);
        if (wanted <= 0) {
            return null;
        }
        ItemKey key = ItemKey.of(prototype);
        if (key == null) {
            return null;
        }

        long extracted = extractFrom(storages, prototype, key, wanted, simulate, operation, null);
        if (extracted <= 0L) {
            return null;
        }
        ItemStack result = prototype.copy();
        result.stackSize = (int) extracted;
        return result;
    }

    private static long insertInto(List<BulkStorage> storages, ItemStack prototype, ItemKey key, long amount,
        boolean simulate, Operation operation, List<SlotChange> changes) {
        if (amount <= 0L) {
            return amount;
        }
        long remaining = amount;
        Set<BulkStorage> changed = Collections.newSetFromMap(new IdentityHashMap<BulkStorage, Boolean>());
        List<SlotRef> pendingEmpty = new ArrayList<SlotRef>();
        List<SlotRef> pendingVoidOccupied = new ArrayList<SlotRef>();
        List<SlotRef> pendingVoidEmpty = new ArrayList<SlotRef>();

        // First pass: fill slots that already hold the item. Empty slots are saved for pass two so
        // matching stacks everywhere in the network are filled before opening new slots.
        for (int index = 0; index < storages.size() && remaining > 0L; index++) {
            BulkStorage storage = storages.get(index);
            if (!operation.check(storage)) {
                continue;
            }
            try {
                if (storage.isKeyed()) {
                    boolean contains = storage.containsKey(key);
                    if (!operation.check(storage)) {
                        continue;
                    }
                    if (contains) {
                        long accepted = storage.insertKey(key, remaining, simulate);
                        if (accepted > remaining) {
                            accepted = remaining;
                        }
                        boolean stillOk = operation.check(storage);
                        if (accepted > 0L) {
                            remaining -= accepted;
                            if (!simulate) {
                                changed.add(storage);
                            }
                        }
                        if (!stillOk) {
                            continue;
                        }
                    } else {
                        pendingEmpty.add(new SlotRef(storage, -1));
                    }
                    continue;
                }
                Iterator<Integer> iterator = storage.slotsForInsert(prototype)
                    .iterator();
                while (remaining > 0L && iterator.hasNext()) {
                    if (!operation.check(storage)) {
                        break;
                    }
                    int slot = iterator.next()
                        .intValue();
                    if (storage.isCreative(slot)) {
                        if (!operation.check(storage)) {
                            break;
                        }
                        continue;
                    }
                    boolean occupied = storage.isOccupied(slot);
                    if (!operation.check(storage)) {
                        break;
                    }
                    boolean isVoid = storage.isVoid(slot);
                    if (!operation.check(storage)) {
                        break;
                    }
                    if (isVoid) {
                        SlotRef ref = new SlotRef(storage, slot);
                        if (occupied) {
                            pendingVoidOccupied.add(ref);
                        } else {
                            pendingVoidEmpty.add(ref);
                        }
                        continue;
                    }
                    if (occupied) {
                        long accepted = storage.insert(slot, prototype, remaining, simulate);
                        if (accepted > remaining) {
                            accepted = remaining;
                        }
                        boolean stillOk = operation.check(storage);
                        if (accepted > 0L) {
                            remaining -= accepted;
                            if (!simulate) {
                                changed.add(storage);
                                if (changes != null) {
                                    changes.add(new SlotChange(storage, slot, true, accepted));
                                }
                            }
                        }
                        if (!stillOk) {
                            break;
                        }
                    } else {
                        pendingEmpty.add(new SlotRef(storage, slot));
                    }
                }
            } catch (RuntimeException e) {
                operation.fail(storage, e);
            } catch (LinkageError e) {
                operation.fail(storage, e);
            }
        }

        // Second pass: use empty slots. Void upgrades are only considered after every normal
        // storage is full, and they never accept more than their real capacity.
        remaining = insertPending(pendingEmpty, prototype, key, remaining, simulate, changed, operation, changes);
        remaining = insertPending(
            pendingVoidOccupied,
            prototype,
            key,
            remaining,
            simulate,
            changed,
            operation,
            changes);
        remaining = insertPending(pendingVoidEmpty, prototype, key, remaining, simulate, changed, operation, changes);

        if (!simulate) {
            markChanged(changed, operation);
        }
        return remaining;
    }

    private static long insertPending(List<SlotRef> slots, ItemStack prototype, ItemKey key, long remaining,
        boolean simulate, Set<BulkStorage> changed, Operation operation, List<SlotChange> changes) {
        for (SlotRef ref : slots) {
            if (remaining <= 0L) {
                break;
            }
            BulkStorage storage = ref.storage;
            if (!operation.check(storage)) {
                continue;
            }
            boolean creative = false;
            if (ref.slot >= 0) {
                try {
                    creative = storage.isCreative(ref.slot);
                } catch (RuntimeException e) {
                    operation.fail(storage, e);
                    continue;
                } catch (LinkageError e) {
                    operation.fail(storage, e);
                    continue;
                }
                if (!operation.check(storage)) {
                    continue;
                }
                if (creative) {
                    continue;
                }
            }
            long accepted;
            try {
                accepted = ref.slot < 0 ? storage.insertKey(key, remaining, simulate)
                    : storage.insert(ref.slot, prototype, remaining, simulate);
            } catch (RuntimeException e) {
                operation.fail(storage, e);
                continue;
            } catch (LinkageError e) {
                operation.fail(storage, e);
                continue;
            }
            if (accepted > remaining) {
                accepted = remaining;
            }
            boolean stillOk = operation.check(storage);
            if (accepted > 0L) {
                remaining -= accepted;
                if (!simulate) {
                    changed.add(storage);
                    if (changes != null && ref.slot >= 0) {
                        changes.add(new SlotChange(storage, ref.slot, true, accepted));
                    }
                }
            }
            if (!stillOk) {
                continue;
            }
        }
        return remaining;
    }

    private static long extractFrom(List<BulkStorage> storages, ItemStack prototype, ItemKey key, long amount,
        boolean simulate, Operation operation, List<SlotChange> changes) {
        if (key == null || amount <= 0L) {
            return 0L;
        }
        long remaining = amount;
        long extracted = 0L;
        Set<BulkStorage> changed = Collections.newSetFromMap(new IdentityHashMap<BulkStorage, Boolean>());
        for (int index = 0; index < storages.size() && remaining > 0L; index++) {
            BulkStorage storage = storages.get(index);
            if (!operation.check(storage)) {
                continue;
            }
            try {
                if (storage.isKeyed()) {
                    long taken = storage.extractKey(key, remaining, simulate);
                    if (taken > remaining) {
                        taken = remaining;
                    }
                    boolean stillOk = operation.check(storage);
                    if (taken > 0L) {
                        remaining -= taken;
                        extracted += taken;
                        if (!simulate) {
                            changed.add(storage);
                        }
                    }
                    if (!stillOk) {
                        continue;
                    }
                    continue;
                }
                ItemStack scan = prototype;
                if (scan == null) {
                    scan = key.toStack(1);
                }
                Iterator<Integer> iterator = storage.slotsForExtract(scan)
                    .iterator();
                while (remaining > 0L && iterator.hasNext()) {
                    if (!operation.check(storage)) {
                        break;
                    }
                    int slot = iterator.next()
                        .intValue();
                    if (storage.isCreative(slot)) {
                        if (!operation.check(storage)) {
                            break;
                        }
                        continue;
                    }
                    long taken = storage.extract(slot, scan, remaining, simulate);
                    if (taken > remaining) {
                        taken = remaining;
                    }
                    boolean stillOk = operation.check(storage);
                    if (taken > 0L) {
                        remaining -= taken;
                        extracted += taken;
                        if (!simulate) {
                            changed.add(storage);
                            if (changes != null) {
                                changes.add(new SlotChange(storage, slot, false, taken));
                            }
                        }
                    }
                    if (!stillOk) {
                        break;
                    }
                }
            } catch (RuntimeException e) {
                operation.fail(storage, e);
            } catch (LinkageError e) {
                operation.fail(storage, e);
            }
        }
        if (!simulate) {
            markChanged(changed, operation);
        }
        return extracted;
    }

    /**
     * Extracts only from the given candidate slots of one storage, calling that storage's own
     * extract method for each slot so its rules (sides, filters, drawers, other mods) still decide.
     */
    static SlotExtraction extractKnownSlots(BulkStorage storage, int[] slots, ItemKey key, long amount,
        boolean simulate) {
        SlotExtraction result = new SlotExtraction();
        if (storage == null || key == null || amount <= 0L || slots == null || slots.length == 0) {
            return result;
        }
        Operation operation = new Operation();
        if (!begin(storage)) {
            result.storageFailed = true;
            return result;
        }
        ItemStack scan = key.toStack(1);
        long remaining = amount;
        Set<BulkStorage> changed = simulate ? null
            : Collections.newSetFromMap(new IdentityHashMap<BulkStorage, Boolean>());
        for (int index = 0; index < slots.length && remaining > 0L; index++) {
            if (!operation.check(storage)) {
                result.storageFailed = true;
                break;
            }
            int slot = slots[index];
            result.attempted++;
            try {
                if (storage.isCreative(slot)) {
                    if (!operation.check(storage)) {
                        result.storageFailed = true;
                        break;
                    }
                    continue;
                }
                long taken = storage.extract(slot, scan, remaining, simulate);
                if (taken < 0L) {
                    taken = 0L;
                }
                if (taken > remaining) {
                    taken = remaining;
                }
                boolean stillOk = operation.check(storage);
                if (taken > 0L) {
                    remaining -= taken;
                    result.taken += taken;
                    if (!simulate) {
                        changed.add(storage);
                        result.changes.add(new SlotChange(storage, slot, false, taken));
                    }
                }
                if (!stillOk) {
                    result.storageFailed = true;
                    break;
                }
            } catch (RuntimeException e) {
                operation.fail(storage, e);
                result.storageFailed = true;
                break;
            } catch (LinkageError e) {
                operation.fail(storage, e);
                result.storageFailed = true;
                break;
            }
        }
        if (!simulate) {
            markChanged(changed, operation);
        }
        return result;
    }

    private static List<BulkStorage> resolveInventories(List<IInventory> inventories, Operation operation) {
        List<BulkStorage> result = new ArrayList<BulkStorage>();
        if (inventories == null) {
            return result;
        }
        IdentityHashMap<IInventory, Boolean> seenObjects = new IdentityHashMap<IInventory, Boolean>();
        IdentityHashMap<Object, Boolean> seenIdentities = new IdentityHashMap<Object, Boolean>();
        IdentityHashMap<ItemStack, Boolean> seenStacks = new IdentityHashMap<ItemStack, Boolean>();

        for (IInventory listed : inventories) {
            if (listed == null || seenObjects.containsKey(listed)) {
                continue;
            }
            IInventory inventory = listed;
            try {
                if (!(inventory instanceof BulkStorage) && !(inventory instanceof ISidedInventory)) {
                    IInventory shared = StorageAdapters.sharedStorage(inventory);
                    if (shared != null) {
                        inventory = shared;
                    }
                }
            } catch (RuntimeException e) {
                StorageFailures.logOnce(
                    listed.getClass()
                        .getName(),
                    e);
                seenObjects.put(listed, Boolean.TRUE);
                continue;
            } catch (LinkageError e) {
                StorageFailures.logOnce(
                    listed.getClass()
                        .getName(),
                    e);
                seenObjects.put(listed, Boolean.TRUE);
                continue;
            }
            if (seenObjects.containsKey(inventory)) {
                seenObjects.put(listed, Boolean.TRUE);
                continue;
            }

            boolean bulk = inventory instanceof BulkStorage;
            if (!bulk) {
                try {
                    int size = inventory.getSizeInventory();
                    List<ItemStack> references = new ArrayList<ItemStack>(Math.max(0, size));
                    boolean duplicate = false;
                    for (int slot = 0; slot < size; slot++) {
                        ItemStack stack = inventory.getStackInSlot(slot);
                        if (stack == null) {
                            continue;
                        }
                        if (seenStacks.containsKey(stack)) {
                            duplicate = true;
                            break;
                        }
                        references.add(stack);
                    }
                    if (duplicate) {
                        seenObjects.put(listed, Boolean.TRUE);
                        seenObjects.put(inventory, Boolean.TRUE);
                        continue;
                    }
                    for (ItemStack stack : references) {
                        seenStacks.put(stack, Boolean.TRUE);
                    }
                } catch (RuntimeException e) {
                    StorageFailures.logOnce(
                        inventory.getClass()
                            .getName(),
                        e);
                    seenObjects.put(listed, Boolean.TRUE);
                    continue;
                } catch (LinkageError e) {
                    StorageFailures.logOnce(
                        inventory.getClass()
                            .getName(),
                        e);
                    seenObjects.put(listed, Boolean.TRUE);
                    continue;
                }
            }

            BulkStorage storage = bulk ? (BulkStorage) inventory : new InventoryBulkStorage(inventory);
            Object identity;
            try {
                identity = storage.getStorageIdentity();
            } catch (RuntimeException e) {
                operation.fail(storage, e);
                seenObjects.put(listed, Boolean.TRUE);
                continue;
            } catch (LinkageError e) {
                operation.fail(storage, e);
                seenObjects.put(listed, Boolean.TRUE);
                continue;
            }
            if (identity != null && seenIdentities.containsKey(identity)) {
                seenObjects.put(listed, Boolean.TRUE);
                seenObjects.put(inventory, Boolean.TRUE);
                continue;
            }
            if (!begin(storage)) {
                seenObjects.put(listed, Boolean.TRUE);
                seenObjects.put(inventory, Boolean.TRUE);
                continue;
            }
            seenObjects.put(listed, Boolean.TRUE);
            seenObjects.put(inventory, Boolean.TRUE);
            if (identity != null) {
                seenIdentities.put(identity, Boolean.TRUE);
            }
            result.add(storage);
        }
        return result;
    }

    private static List<BulkStorage> resolveStorages(Collection<? extends BulkStorage> storages, Operation operation) {
        List<BulkStorage> result = new ArrayList<BulkStorage>();
        if (storages == null) {
            return result;
        }
        IdentityHashMap<BulkStorage, Boolean> seenObjects = new IdentityHashMap<BulkStorage, Boolean>();
        IdentityHashMap<Object, Boolean> seenIdentities = new IdentityHashMap<Object, Boolean>();
        for (BulkStorage storage : storages) {
            if (storage == null || seenObjects.containsKey(storage)) {
                continue;
            }
            Object identity;
            try {
                identity = storage.getStorageIdentity();
            } catch (RuntimeException e) {
                operation.fail(storage, e);
                seenObjects.put(storage, Boolean.TRUE);
                continue;
            } catch (LinkageError e) {
                operation.fail(storage, e);
                seenObjects.put(storage, Boolean.TRUE);
                continue;
            }
            if (identity != null && seenIdentities.containsKey(identity)) {
                seenObjects.put(storage, Boolean.TRUE);
                continue;
            }
            if (!begin(storage)) {
                seenObjects.put(storage, Boolean.TRUE);
                continue;
            }
            seenObjects.put(storage, Boolean.TRUE);
            if (identity != null) {
                seenIdentities.put(identity, Boolean.TRUE);
            }
            result.add(storage);
        }
        return result;
    }

    private static boolean begin(BulkStorage storage) {
        if (!(storage instanceof GuardedStorage)) {
            return true;
        }
        try {
            ((GuardedStorage) storage).beginOperation();
            return true;
        } catch (RuntimeException e) {
            StorageFailures.logOnce(StorageFailures.typeName(storage), e);
            return false;
        } catch (LinkageError e) {
            StorageFailures.logOnce(StorageFailures.typeName(storage), e);
            return false;
        }
    }

    private static void markChanged(Set<BulkStorage> changed, Operation operation) {
        for (BulkStorage storage : changed) {
            try {
                storage.contentChanged();
            } catch (RuntimeException e) {
                operation.fail(storage, e);
            } catch (LinkageError e) {
                operation.fail(storage, e);
            }
            if (storage instanceof GuardedStorage) {
                operation.check(storage);
            }
        }
    }

    private static boolean isNonEmpty(ItemStack stack) {
        return stack != null && stack.stackSize > 0 && stack.getItem() != null;
    }

    private static final class Operation {

        private final Set<BulkStorage> failed = Collections.newSetFromMap(new IdentityHashMap<BulkStorage, Boolean>());

        private boolean check(BulkStorage storage) {
            if (storage == null) {
                return false;
            }
            if (storage instanceof GuardedStorage) {
                Throwable error = null;
                try {
                    error = ((GuardedStorage) storage).takeFailure();
                } catch (RuntimeException e) {
                    error = e;
                } catch (LinkageError e) {
                    error = e;
                }
                if (error != null) {
                    failed.add(storage);
                    StorageFailures.logOnce(StorageFailures.typeName(storage), error);
                    return false;
                }
            }
            return !failed.contains(storage);
        }

        private void fail(BulkStorage storage, Throwable error) {
            if (storage != null) {
                failed.add(storage);
            }
            StorageFailures.logOnce(StorageFailures.typeName(storage), error);
        }
    }

    private static final class SlotRef {

        private final BulkStorage storage;
        private final int slot;

        private SlotRef(BulkStorage storage, int slot) {
            this.storage = storage;
            this.slot = slot;
        }
    }
}
