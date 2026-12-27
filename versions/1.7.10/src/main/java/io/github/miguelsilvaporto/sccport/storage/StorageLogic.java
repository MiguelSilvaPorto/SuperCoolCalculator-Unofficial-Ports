package io.github.miguelsilvaporto.sccport.storage;

import java.util.ArrayList;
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
 * Storage operations on a plain list of inventories. This class is independent of the world so it
 * can be used by the network finder and by tests without a running game.
 */
public final class StorageLogic {

    private StorageLogic() {}

    public static Map<ItemKey, Long> list(List<IInventory> inventories) {
        Map<ItemKey, Long> totals = new LinkedHashMap<ItemKey, Long>();
        for (BulkStorage storage : resolve(inventories)) {
            int size = storage.getSlotCount();
            for (int slot = 0; slot < size; slot++) {
                if (storage.isCreative(slot)) {
                    continue;
                }
                long count = storage.getCount(slot);
                if (count <= 0) {
                    continue;
                }
                ItemStack prototype = storage.getPrototype(slot);
                if (prototype == null || prototype.getItem() == null) {
                    continue;
                }
                ItemKey key = ItemKey.of(prototype);
                if (key == null) {
                    continue;
                }
                Long current = totals.get(key);
                totals.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + count));
            }
        }
        return totals;
    }

    public static ItemStack insert(List<IInventory> inventories, ItemStack input, boolean simulate) {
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
        remaining = insertInto(resolve(inventories), input, remaining, simulate);
        if (remaining <= 0L) {
            return null;
        }
        ItemStack remainder = input.copy();
        remainder.stackSize = (int) remaining;
        return remainder;
    }

    /** Inserts up to {@code amount} and returns the accepted amount. */
    public static long insertBulk(List<IInventory> inventories, ItemStack prototype, long amount, boolean simulate) {
        if (!isNonEmpty(prototype) || amount <= 0L) {
            return 0L;
        }
        ItemKey key = ItemKey.of(prototype);
        if (key == null) {
            return 0L;
        }
        long remainder = insertInto(resolve(inventories), prototype, amount, simulate);
        return amount - remainder;
    }

    public static ItemStack extract(List<IInventory> inventories, ItemStack prototype, int amount, boolean simulate) {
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

        long extracted = extractFrom(resolve(inventories), prototype, wanted, simulate);
        if (extracted <= 0L) {
            return null;
        }
        ItemStack result = prototype.copy();
        result.stackSize = (int) extracted;
        return result;
    }

    /** Extracts up to {@code amount} and returns the extracted amount. */
    public static long extractBulk(List<IInventory> inventories, ItemStack prototype, long amount, boolean simulate) {
        if (prototype == null || prototype.getItem() == null || amount <= 0L) {
            return 0L;
        }
        ItemKey key = ItemKey.of(prototype);
        if (key == null) {
            return 0L;
        }
        return extractFrom(resolve(inventories), prototype, amount, simulate);
    }

    public static StorageSummary summarize(List<IInventory> inventories) {
        int inventoryCount = 0;
        long slotsUsed = 0L;
        long slotsTotal = 0L;
        long itemCount = 0L;
        for (BulkStorage storage : resolve(inventories)) {
            int size = storage.getSlotCount();
            if (size == 0) {
                inventoryCount++;
                continue;
            }
            boolean counted = false;
            for (int slot = 0; slot < size; slot++) {
                if (storage.isCreative(slot)) {
                    continue;
                }
                if (!counted) {
                    inventoryCount++;
                    counted = true;
                }
                slotsTotal++;
                long count = storage.getCount(slot);
                if (count > 0 && storage.getPrototype(slot) != null) {
                    slotsUsed++;
                    itemCount += count;
                }
            }
        }
        return new StorageSummary(inventoryCount, slotsUsed, slotsTotal, itemCount);
    }

    private static long insertInto(List<BulkStorage> storages, ItemStack prototype, long amount, boolean simulate) {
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
            Iterator<Integer> iterator = storage.slotsForInsert(prototype)
                .iterator();
            while (remaining > 0L && iterator.hasNext()) {
                int slot = iterator.next()
                    .intValue();
                if (storage.isCreative(slot)) {
                    continue;
                }
                boolean occupied = storage.isOccupied(slot);
                boolean isVoid = storage.isVoid(slot);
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
                    if (accepted > 0L) {
                        remaining -= accepted;
                        if (!simulate) {
                            changed.add(storage);
                        }
                    }
                } else {
                    pendingEmpty.add(new SlotRef(storage, slot));
                }
            }
        }

        // Second pass: use empty slots. Void upgrades are only considered after every normal
        // storage is full, and they never accept more than their real capacity.
        remaining = insertPending(pendingEmpty, prototype, remaining, simulate, changed);
        remaining = insertPending(pendingVoidOccupied, prototype, remaining, simulate, changed);
        remaining = insertPending(pendingVoidEmpty, prototype, remaining, simulate, changed);

        if (!simulate) {
            markChanged(changed);
        }
        return remaining;
    }

    private static long insertPending(List<SlotRef> slots, ItemStack prototype, long remaining, boolean simulate,
        Set<BulkStorage> changed) {
        for (SlotRef ref : slots) {
            if (remaining <= 0L) {
                break;
            }
            if (ref.storage.isCreative(ref.slot)) {
                continue;
            }
            long accepted = ref.storage.insert(ref.slot, prototype, remaining, simulate);
            if (accepted > 0L) {
                remaining -= accepted;
                if (!simulate) {
                    changed.add(ref.storage);
                }
            }
        }
        return remaining;
    }

    private static long extractFrom(List<BulkStorage> storages, ItemStack prototype, long amount, boolean simulate) {
        if (amount <= 0L) {
            return 0L;
        }
        long remaining = amount;
        long extracted = 0L;
        Set<BulkStorage> changed = Collections.newSetFromMap(new IdentityHashMap<BulkStorage, Boolean>());
        for (int index = 0; index < storages.size() && remaining > 0L; index++) {
            BulkStorage storage = storages.get(index);
            Iterator<Integer> iterator = storage.slotsForExtract(prototype)
                .iterator();
            while (remaining > 0L && iterator.hasNext()) {
                int slot = iterator.next()
                    .intValue();
                if (storage.isCreative(slot)) {
                    continue;
                }
                long taken = storage.extract(slot, prototype, remaining, simulate);
                if (taken > 0L) {
                    remaining -= taken;
                    extracted += taken;
                    if (!simulate) {
                        changed.add(storage);
                    }
                }
            }
        }
        if (!simulate) {
            markChanged(changed);
        }
        return extracted;
    }

    private static List<BulkStorage> resolve(List<IInventory> inventories) {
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
            if (!(inventory instanceof BulkStorage) && !(inventory instanceof ISidedInventory)) {
                IInventory shared = StorageAdapters.sharedStorage(inventory);
                if (shared != null) {
                    inventory = shared;
                }
            }
            if (seenObjects.containsKey(inventory)) {
                seenObjects.put(listed, Boolean.TRUE);
                continue;
            }

            boolean bulk = inventory instanceof BulkStorage;
            BulkStorage storage = bulk ? (BulkStorage) inventory : new InventoryBulkStorage(inventory);
            Object identity = storage.getStorageIdentity();
            if (identity != null && seenIdentities.containsKey(identity)) {
                seenObjects.put(listed, Boolean.TRUE);
                seenObjects.put(inventory, Boolean.TRUE);
                continue;
            }

            if (!bulk) {
                int size = inventory.getSizeInventory();
                List<ItemStack> references = new ArrayList<ItemStack>(size);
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

    private static void markChanged(Set<BulkStorage> changed) {
        for (BulkStorage storage : changed) {
            storage.markDirty();
        }
    }

    private static boolean isNonEmpty(ItemStack stack) {
        return stack != null && stack.stackSize > 0 && stack.getItem() != null;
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
