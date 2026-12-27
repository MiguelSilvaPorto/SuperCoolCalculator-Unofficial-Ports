package io.github.miguelsilvaporto.sccport.storage;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

/**
 * Storage operations on a plain list of inventories. This class is independent of the world so it
 * can be used by the network finder and by tests without a running game.
 */
public final class StorageLogic {

    private StorageLogic() {}

    public static Map<ItemKey, Long> list(List<IInventory> inventories) {
        Map<ItemKey, Long> totals = new LinkedHashMap<ItemKey, Long>();
        for (IInventory inventory : inventories) {
            if (inventory == null) {
                continue;
            }
            int size = inventory.getSizeInventory();
            for (int slot = 0; slot < size; slot++) {
                ItemStack stack = inventory.getStackInSlot(slot);
                if (!isNonEmpty(stack)) {
                    continue;
                }
                ItemKey key = ItemKey.of(stack);
                if (key == null) {
                    continue;
                }
                Long current = totals.get(key);
                long updated = (current == null ? 0L : current.longValue()) + (long) stack.stackSize;
                totals.put(key, Long.valueOf(updated));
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
        int maxStackSize = input.getMaxStackSize();
        if (maxStackSize <= 0) {
            return input.copy();
        }

        long remaining = input.stackSize;
        Set<IInventory> changed = Collections.newSetFromMap(new IdentityHashMap<IInventory, Boolean>());

        // Pass 0 fills existing matching stacks; pass 1 uses empty slots.
        for (int pass = 0; pass < 2 && remaining > 0; pass++) {
            for (IInventory inventory : inventories) {
                if (inventory == null || remaining <= 0) {
                    continue;
                }
                int size = inventory.getSizeInventory();
                int limit = Math.min(inventory.getInventoryStackLimit(), maxStackSize);
                if (limit <= 0) {
                    continue;
                }
                for (int slot = 0; slot < size && remaining > 0; slot++) {
                    ItemStack existing = inventory.getStackInSlot(slot);
                    boolean empty = !isNonEmpty(existing);
                    if (pass == 0) {
                        if (empty || !key.matches(existing)) {
                            continue;
                        }
                        int capacity = limit - existing.stackSize;
                        if (capacity <= 0) {
                            continue;
                        }
                        if (!inventory.isItemValidForSlot(slot, input.copy())) {
                            continue;
                        }
                        long moved = Math.min(remaining, (long) capacity);
                        if (!simulate) {
                            ItemStack updated = existing.copy();
                            updated.stackSize = existing.stackSize + (int) moved;
                            inventory.setInventorySlotContents(slot, updated);
                            changed.add(inventory);
                        }
                        remaining -= moved;
                    } else {
                        if (!empty) {
                            continue;
                        }
                        if (!inventory.isItemValidForSlot(slot, input.copy())) {
                            continue;
                        }
                        long moved = Math.min(remaining, (long) limit);
                        if (!simulate) {
                            ItemStack placed = input.copy();
                            placed.stackSize = (int) moved;
                            inventory.setInventorySlotContents(slot, placed);
                            changed.add(inventory);
                        }
                        remaining -= moved;
                    }
                }
            }
        }

        if (!simulate) {
            markChanged(changed);
        }
        if (remaining <= 0) {
            return null;
        }
        ItemStack remainder = input.copy();
        remainder.stackSize = (int) remaining;
        return remainder;
    }

    /**
     * Inserts up to {@code amount} items of the prototype's key in one walk over all slots. Existing
     * matching stacks are filled first, then empty slots are used, with the same stack limits,
     * slot rules, simulation, copy and mark-dirty rules as {@link #insert}. The prototype and its
     * count are not changed; {@code amount} can be larger than one stack or than
     * {@link Integer#MAX_VALUE}. Returns the number of items actually inserted.
     */
    public static long insertBulk(List<IInventory> inventories, ItemStack prototype, long amount, boolean simulate) {
        if (!isNonEmpty(prototype) || amount <= 0L || inventories == null) {
            return 0L;
        }
        ItemKey key = ItemKey.of(prototype);
        if (key == null) {
            return 0L;
        }
        int maxStackSize = prototype.getMaxStackSize();
        if (maxStackSize <= 0) {
            return 0L;
        }

        long remaining = amount;
        Set<IInventory> changed = Collections.newSetFromMap(new IdentityHashMap<IInventory, Boolean>());

        // Pass 0 fills existing matching stacks; pass 1 uses empty slots.
        for (int pass = 0; pass < 2 && remaining > 0L; pass++) {
            for (IInventory inventory : inventories) {
                if (inventory == null || remaining <= 0L) {
                    continue;
                }
                int size = inventory.getSizeInventory();
                int limit = Math.min(inventory.getInventoryStackLimit(), maxStackSize);
                if (limit <= 0) {
                    continue;
                }
                for (int slot = 0; slot < size && remaining > 0L; slot++) {
                    ItemStack existing = inventory.getStackInSlot(slot);
                    boolean empty = !isNonEmpty(existing);
                    if (pass == 0) {
                        if (empty || !key.matches(existing)) {
                            continue;
                        }
                        int capacity = limit - existing.stackSize;
                        if (capacity <= 0) {
                            continue;
                        }
                        if (!inventory.isItemValidForSlot(slot, prototype.copy())) {
                            continue;
                        }
                        long moved = Math.min(remaining, (long) capacity);
                        if (!simulate) {
                            ItemStack updated = existing.copy();
                            updated.stackSize = existing.stackSize + (int) moved;
                            inventory.setInventorySlotContents(slot, updated);
                            changed.add(inventory);
                        }
                        remaining -= moved;
                    } else {
                        if (!empty) {
                            continue;
                        }
                        if (!inventory.isItemValidForSlot(slot, prototype.copy())) {
                            continue;
                        }
                        long moved = Math.min(remaining, (long) limit);
                        if (!simulate) {
                            ItemStack placed = prototype.copy();
                            placed.stackSize = (int) moved;
                            inventory.setInventorySlotContents(slot, placed);
                            changed.add(inventory);
                        }
                        remaining -= moved;
                    }
                }
            }
        }

        if (!simulate) {
            markChanged(changed);
        }
        return amount - remaining;
    }

    /**
     * Removes up to {@code amount} items matching the prototype's key in one walk over all slots.
     * Unlike {@link #extract}, the amount is not capped to one stack, so the same slot rules can
     * move a huge order at once. Simulation, copy and mark-dirty rules match {@link #extract}.
     * Returns the number of items actually removed.
     */
    public static long extractBulk(List<IInventory> inventories, ItemStack prototype, long amount, boolean simulate) {
        if (prototype == null || prototype.getItem() == null || amount <= 0L || inventories == null) {
            return 0L;
        }
        if (prototype.getMaxStackSize() <= 0) {
            return 0L;
        }
        ItemKey key = ItemKey.of(prototype);
        if (key == null) {
            return 0L;
        }

        long remaining = amount;
        Set<IInventory> changed = Collections.newSetFromMap(new IdentityHashMap<IInventory, Boolean>());

        for (IInventory inventory : inventories) {
            if (inventory == null || remaining <= 0L) {
                continue;
            }
            int size = inventory.getSizeInventory();
            for (int slot = 0; slot < size && remaining > 0L; slot++) {
                ItemStack existing = inventory.getStackInSlot(slot);
                if (!isNonEmpty(existing) || !key.matches(existing)) {
                    continue;
                }
                long taken = Math.min(remaining, (long) existing.stackSize);
                if (!simulate) {
                    if (taken == existing.stackSize) {
                        inventory.setInventorySlotContents(slot, null);
                    } else {
                        ItemStack reduced = existing.copy();
                        reduced.stackSize = existing.stackSize - (int) taken;
                        inventory.setInventorySlotContents(slot, reduced);
                    }
                    changed.add(inventory);
                }
                remaining -= taken;
            }
        }

        if (!simulate) {
            markChanged(changed);
        }
        return amount - remaining;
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

        long remaining = wanted;
        Set<IInventory> changed = Collections.newSetFromMap(new IdentityHashMap<IInventory, Boolean>());

        for (IInventory inventory : inventories) {
            if (inventory == null || remaining <= 0) {
                continue;
            }
            int size = inventory.getSizeInventory();
            for (int slot = 0; slot < size && remaining > 0; slot++) {
                ItemStack existing = inventory.getStackInSlot(slot);
                if (!isNonEmpty(existing) || !key.matches(existing)) {
                    continue;
                }
                long taken = Math.min(remaining, (long) existing.stackSize);
                if (!simulate) {
                    if (taken == existing.stackSize) {
                        inventory.setInventorySlotContents(slot, null);
                    } else {
                        ItemStack reduced = existing.copy();
                        reduced.stackSize = existing.stackSize - (int) taken;
                        inventory.setInventorySlotContents(slot, reduced);
                    }
                    changed.add(inventory);
                }
                remaining -= taken;
            }
        }

        if (!simulate) {
            markChanged(changed);
        }
        int taken = wanted - (int) remaining;
        if (taken <= 0) {
            return null;
        }
        ItemStack result = prototype.copy();
        result.stackSize = taken;
        return result;
    }

    public static StorageSummary summarize(List<IInventory> inventories) {
        int inventoryCount = 0;
        long slotsUsed = 0L;
        long slotsTotal = 0L;
        long itemCount = 0L;
        for (IInventory inventory : inventories) {
            if (inventory == null) {
                continue;
            }
            inventoryCount++;
            int size = inventory.getSizeInventory();
            slotsTotal += size;
            for (int slot = 0; slot < size; slot++) {
                ItemStack stack = inventory.getStackInSlot(slot);
                if (!isNonEmpty(stack)) {
                    continue;
                }
                slotsUsed++;
                itemCount += stack.stackSize;
            }
        }
        return new StorageSummary(inventoryCount, slotsUsed, slotsTotal, itemCount);
    }

    private static boolean isNonEmpty(ItemStack stack) {
        return stack != null && stack.stackSize > 0 && stack.getItem() != null;
    }

    private static void markChanged(Set<IInventory> changed) {
        for (IInventory inventory : changed) {
            inventory.markDirty();
        }
    }
}
