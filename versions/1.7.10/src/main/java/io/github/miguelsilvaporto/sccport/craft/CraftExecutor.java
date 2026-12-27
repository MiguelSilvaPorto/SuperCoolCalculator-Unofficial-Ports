package io.github.miguelsilvaporto.sccport.craft;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.InventoryStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;

/**
 * Applies a plan to a network and its fluids, all or nothing. It only trusts what really moved. When
 * something is missing or does not fit, everything goes back; what the storage does not take back (a
 * connector may only allow taking) is handed to the caller in {@link ExecutionResult#getHomeless()}.
 */
public final class CraftExecutor {

    private CraftExecutor() {}

    public static ExecutionResult execute(CraftPlan plan, List<IInventory> inventories) {
        return execute(plan, inventories, FluidStore.empty());
    }

    public static ExecutionResult execute(CraftPlan plan, List<IInventory> inventories, FluidStore fluids) {
        return execute(plan, inventories == null ? null : new InventoryStore(inventories), fluids);
    }

    public static ExecutionResult execute(CraftPlan plan, ItemStore items, FluidStore fluids) {
        if (plan == null || !plan.isPossible()) {
            return ExecutionResult.failure(plan == null ? "plan is missing" : "plan is not possible");
        }
        if (items == null) {
            return ExecutionResult.failure("storage is missing");
        }
        FluidStore tank = fluids == null ? FluidStore.empty() : fluids;
        // Look before touching anything. One listing is enough for all items (#348).
        for (Map.Entry<FluidKey, Long> entry : plan.getFluidUsed()
            .entrySet()) {
            long missing = entry.getValue() - tank.drain(entry.getKey(), entry.getValue(), true);
            if (missing > 0L) {
                return ExecutionResult.failure("missing fluid " + entry.getKey() + ": " + missing + " mB short");
            }
        }
        Map<ItemKey, Long> available = items.list();
        for (Map.Entry<ItemKey, Long> entry : plan.getItemsTaken()
            .entrySet()) {
            Long have = available.get(entry.getKey());
            if (entry.getValue() > (have == null ? 0L : have)) {
                return ExecutionResult.failure(
                    "missing item " + describe(
                        entry.getKey()) + ": need " + entry.getValue() + ", have " + (have == null ? 0L : have));
            }
        }

        Map<ItemKey, Long> taken = new LinkedHashMap<ItemKey, Long>();
        Map<ItemKey, Long> added = new LinkedHashMap<ItemKey, Long>();
        Map<FluidKey, Long> drained = new LinkedHashMap<FluidKey, Long>();
        String problem = null;
        try {
            problem = apply(plan, items, tank, taken, added, drained);
        } catch (RuntimeException e) {
            problem = "execution failed: " + e;
        }
        if (problem == null) {
            return ExecutionResult.success();
        }
        for (Map.Entry<FluidKey, Long> entry : drained.entrySet()) {
            tank.fill(entry.getKey(), entry.getValue(), false);
        }
        for (Map.Entry<ItemKey, Long> entry : added.entrySet()) {
            // What another machine took out in the meantime stays made, and its ingredients stay used up.
            take(items, entry.getKey(), entry.getValue());
        }
        Map<ItemKey, Long> homeless = new LinkedHashMap<ItemKey, Long>();
        for (Map.Entry<ItemKey, Long> entry : taken.entrySet()) {
            long left = entry.getValue() - put(items, entry.getKey(), entry.getValue());
            if (left > 0L) {
                homeless.put(entry.getKey(), left);
            }
        }
        return ExecutionResult.failure(problem, homeless);
    }

    /** Returns what went wrong, or null. The maps say what really happened up to then. */
    private static String apply(CraftPlan plan, ItemStore items, FluidStore tank, Map<ItemKey, Long> taken,
        Map<ItemKey, Long> added, Map<FluidKey, Long> drained) {
        for (Map.Entry<ItemKey, Long> entry : plan.getItemsTaken()
            .entrySet()) {
            long got = take(items, entry.getKey(), entry.getValue());
            taken.put(entry.getKey(), got);
            if (got < entry.getValue()) {
                return "missing item " + describe(entry.getKey());
            }
        }
        for (Map.Entry<FluidKey, Long> entry : plan.getFluidUsed()
            .entrySet()) {
            long got = tank.drain(entry.getKey(), entry.getValue(), false);
            drained.put(entry.getKey(), got);
            if (got != entry.getValue()) {
                return "missing fluid " + entry.getKey() + ": " + (entry.getValue() - got) + " mB short";
            }
        }
        for (Map.Entry<ItemKey, Long> entry : plan.getItemsLeft()
            .entrySet()) {
            long put = put(items, entry.getKey(), entry.getValue());
            added.put(entry.getKey(), put);
            if (put < entry.getValue()) {
                return "no space for item " + describe(entry.getKey());
            }
        }
        return null;
    }

    private static long take(ItemStore items, ItemKey key, long amount) {
        long done = 0L;
        while (done < amount) {
            ItemStack got = items.extract(key, (int) Math.min(Integer.MAX_VALUE, amount - done), false);
            if (got == null || got.stackSize <= 0) {
                break;
            }
            done += got.stackSize;
        }
        return done;
    }

    private static long put(ItemStore items, ItemKey key, long amount) {
        long done = 0L;
        while (done < amount) {
            ItemStack stack = key.toStack((int) Math.min(Integer.MAX_VALUE, amount - done));
            int offered = stack.stackSize;
            ItemStack left = items.insert(stack, false);
            int moved = offered - (left == null ? 0 : left.stackSize);
            if (moved <= 0) {
                break;
            }
            done += moved;
        }
        return done;
    }

    private static String describe(ItemKey key) {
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
}
