package io.github.miguelsilvaporto.sccport.craft;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;

/** Applies a plan to a list of inventories and a fluid store, all or nothing. */
public final class CraftExecutor {

    private CraftExecutor() {}

    public static ExecutionResult execute(CraftPlan plan, List<IInventory> inventories) {
        return execute(plan, inventories, FluidStore.empty());
    }

    public static ExecutionResult execute(CraftPlan plan, List<IInventory> inventories, FluidStore fluidStore) {
        if (plan == null) {
            return ExecutionResult.failure("plan is missing");
        }
        if (!plan.isPossible()) {
            return ExecutionResult.failure("plan is not possible");
        }
        if (inventories == null) {
            return ExecutionResult.failure("inventory list is missing");
        }
        FluidStore store = fluidStore == null ? FluidStore.empty() : fluidStore;

        List<IInventory> snapshots = new ArrayList<IInventory>(inventories.size());
        for (IInventory inventory : inventories) {
            snapshots.add(inventory == null ? null : new SnapshotInventory(inventory));
        }

        // Fluid simulation.
        for (Map.Entry<FluidKey, Long> entry : plan.getFluidUsed()
            .entrySet()) {
            long required = entry.getValue()
                .longValue();
            if (required <= 0L) {
                continue;
            }
            long simulated = store.drain(entry.getKey(), required, true);
            if (simulated < required) {
                return ExecutionResult
                    .failure("missing fluid " + entry.getKey() + ": " + (required - simulated) + " mB short");
            }
        }

        // Item simulation: first take inputs, then insert outputs, checking both availability and space.
        // Count the snapshot once instead of rescanning the whole storage for every item key (#348).
        Map<ItemKey, Long> available = StorageLogic.list(snapshots);
        for (Map.Entry<ItemKey, Long> entry : plan.getItemsTaken()
            .entrySet()) {
            long required = entry.getValue()
                .longValue();
            if (required <= 0L) {
                continue;
            }
            Long present = available.get(entry.getKey());
            if (present == null || present.longValue() < required) {
                long have = present == null ? 0L : present.longValue();
                return ExecutionResult
                    .failure("missing item " + describe(entry.getKey()) + ": need " + required + ", have " + have);
            }
            if (!extractAll(snapshots, entry.getKey(), required)) {
                return ExecutionResult.failure("missing item " + describe(entry.getKey()));
            }
        }
        for (Map.Entry<ItemKey, Long> entry : plan.getItemsLeft()
            .entrySet()) {
            long amount = entry.getValue()
                .longValue();
            if (amount <= 0L) {
                continue;
            }
            if (!insertAll(snapshots, entry.getKey(), amount)) {
                return ExecutionResult.failure("no space for item " + describe(entry.getKey()));
            }
        }

        // Commit: keep enough information to roll back if an inventory misbehaves mid-commit.
        List<ItemStack[]> original = new ArrayList<ItemStack[]>(inventories.size());
        for (IInventory inventory : inventories) {
            original.add(inventory == null ? null : snapshotStacks(inventory));
        }
        List<FluidDrain> drained = new ArrayList<FluidDrain>();
        try {
            for (Map.Entry<FluidKey, Long> entry : plan.getFluidUsed()
                .entrySet()) {
                long required = entry.getValue()
                    .longValue();
                if (required <= 0L) {
                    continue;
                }
                long actual = store.drain(entry.getKey(), required, false);
                if (actual > 0L) {
                    drained.add(new FluidDrain(entry.getKey(), actual));
                }
                if (actual != required) {
                    restoreFluids(store, drained);
                    long missing = required - actual;
                    return ExecutionResult.failure("missing fluid " + entry.getKey() + ": " + missing + " mB short");
                }
            }
            for (Map.Entry<ItemKey, Long> entry : plan.getItemsTaken()
                .entrySet()) {
                long required = entry.getValue()
                    .longValue();
                if (required <= 0L) {
                    continue;
                }
                if (!extractAll(inventories, entry.getKey(), required)) {
                    restoreInventories(inventories, original);
                    restoreFluids(store, drained);
                    return ExecutionResult.failure("missing item " + describe(entry.getKey()));
                }
            }
            for (Map.Entry<ItemKey, Long> entry : plan.getItemsLeft()
                .entrySet()) {
                long amount = entry.getValue()
                    .longValue();
                if (amount <= 0L) {
                    continue;
                }
                if (!insertAll(inventories, entry.getKey(), amount)) {
                    restoreInventories(inventories, original);
                    restoreFluids(store, drained);
                    return ExecutionResult.failure("no space for item " + describe(entry.getKey()));
                }
            }
            return ExecutionResult.success();
        } catch (RuntimeException e) {
            restoreInventories(inventories, original);
            restoreFluids(store, drained);
            return ExecutionResult.failure("execution failed: " + e.getMessage());
        }
    }

    private static void restoreFluids(FluidStore store, List<FluidDrain> drained) {
        for (FluidDrain drain : drained) {
            store.fill(drain.fluid, drain.amount, false);
        }
    }

    private static void restoreInventories(List<IInventory> inventories, List<ItemStack[]> original) {
        for (int i = 0; i < inventories.size(); i++) {
            IInventory inventory = inventories.get(i);
            ItemStack[] stacks = original.get(i);
            if (inventory == null || stacks == null) {
                continue;
            }
            for (int slot = 0; slot < stacks.length && slot < inventory.getSizeInventory(); slot++) {
                inventory.setInventorySlotContents(slot, stacks[slot] == null ? null : stacks[slot].copy());
            }
            inventory.markDirty();
        }
    }

    private static ItemStack[] snapshotStacks(IInventory inventory) {
        int size = inventory.getSizeInventory();
        ItemStack[] copy = new ItemStack[size];
        for (int slot = 0; slot < size; slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            copy[slot] = stack == null ? null : stack.copy();
        }
        return copy;
    }

    private static boolean extractAll(List<IInventory> inventories, ItemKey key, long amount) {
        long remaining = amount;
        while (remaining > 0L) {
            ItemStack prototype = key.toStack(1);
            int maxStack = prototype.getMaxStackSize();
            if (maxStack <= 0) {
                return false;
            }
            int wanted = (int) Math.min(remaining, (long) maxStack);
            prototype.stackSize = wanted;
            ItemStack extracted = StorageLogic.extract(inventories, prototype, wanted, false);
            long taken = extracted == null ? 0L : extracted.stackSize;
            if (taken <= 0L) {
                return false;
            }
            remaining -= taken;
            if (taken < wanted) {
                return false;
            }
        }
        return true;
    }

    private static boolean insertAll(List<IInventory> inventories, ItemKey key, long amount) {
        long remaining = amount;
        while (remaining > 0L) {
            ItemStack prototype = key.toStack(1);
            int maxStack = prototype.getMaxStackSize();
            if (maxStack <= 0) {
                return false;
            }
            int chunk = (int) Math.min(remaining, 1000000L);
            prototype.stackSize = chunk;
            ItemStack leftover = StorageLogic.insert(inventories, prototype, false);
            long inserted = chunk - (leftover == null ? 0L : leftover.stackSize);
            if (inserted <= 0L || inserted < chunk) {
                return false;
            }
            remaining -= inserted;
        }
        return true;
    }

    private static String describe(ItemKey key) {
        if (key == null) {
            return "null";
        }
        String name;
        try {
            name = key.getItem()
                .getUnlocalizedName();
        } catch (RuntimeException e) {
            name = key.getItem()
                .getClass()
                .getName();
        }
        String damage = key.getDamage() == 0 ? "" : ":" + key.getDamage();
        return key.getTag() == null ? name + damage : name + damage + key.getTag();
    }

    private static final class FluidDrain {

        final FluidKey fluid;
        final long amount;

        FluidDrain(FluidKey fluid, long amount) {
            this.fluid = fluid;
            this.amount = amount;
        }
    }

    private static final class SnapshotInventory implements IInventory {

        private final IInventory source;
        private final ItemStack[] slots;

        SnapshotInventory(IInventory source) {
            this.source = source;
            int size = source.getSizeInventory();
            this.slots = new ItemStack[size];
            for (int slot = 0; slot < size; slot++) {
                ItemStack stack = source.getStackInSlot(slot);
                this.slots[slot] = stack == null ? null : stack.copy();
            }
        }

        @Override
        public int getSizeInventory() {
            return slots.length;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return slots[slot];
        }

        @Override
        public ItemStack decrStackSize(int index, int count) {
            ItemStack stack = slots[index];
            if (stack == null) {
                return null;
            }
            ItemStack result;
            if (stack.stackSize <= count) {
                result = stack;
                slots[index] = null;
            } else {
                result = stack.splitStack(count);
                if (stack.stackSize <= 0) {
                    slots[index] = null;
                }
            }
            return result;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int index) {
            ItemStack stack = slots[index];
            slots[index] = null;
            return stack;
        }

        @Override
        public void setInventorySlotContents(int index, ItemStack stack) {
            slots[index] = stack;
        }

        @Override
        public String getInventoryName() {
            return source.getInventoryName();
        }

        @Override
        public boolean hasCustomInventoryName() {
            return source.hasCustomInventoryName();
        }

        @Override
        public int getInventoryStackLimit() {
            return source.getInventoryStackLimit();
        }

        @Override
        public void markDirty() {}

        @Override
        public boolean isUseableByPlayer(EntityPlayer player) {
            return true;
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int index, ItemStack stack) {
            return source.isItemValidForSlot(index, stack);
        }
    }
}
