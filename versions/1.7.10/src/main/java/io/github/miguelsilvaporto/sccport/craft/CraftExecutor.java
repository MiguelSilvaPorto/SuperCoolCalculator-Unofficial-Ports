package io.github.miguelsilvaporto.sccport.craft;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.lang.Localized;
import io.github.miguelsilvaporto.sccport.storage.InventoryStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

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
            return ExecutionResult
                .failure(Localized.key(plan == null ? "scc.craft.msg.plan_missing" : "scc.craft.msg.plan_impossible"));
        }
        if (items == null) {
            return ExecutionResult.failure(Localized.key("scc.craft.msg.storage_missing"));
        }
        if (items instanceof NetworkView) {
            NetworkView view = (NetworkView) items;
            if (view.isDiscovering() && !view.readMissing()) {
                return ExecutionResult.failure(Localized.key("scc.craft.msg.network_reading"));
            }
        }
        FluidStore tank = fluids == null ? FluidStore.empty() : fluids;
        // Look before touching anything. One listing is enough for all items (#348).
        for (Map.Entry<FluidKey, Long> entry : plan.getFluidUsed()
            .entrySet()) {
            long missing = entry.getValue() - tank.drain(entry.getKey(), entry.getValue(), true);
            if (missing > 0L) {
                return ExecutionResult
                    .failure(Localized.key("scc.craft.msg.missing_fluid", entry.getKey(), Long.valueOf(missing)));
            }
        }
        Map<ItemKey, Long> available = items.list();
        boolean refreshed = false;
        for (Map.Entry<ItemKey, Long> entry : plan.getItemsTaken()
            .entrySet()) {
            Long have = available.get(entry.getKey());
            if (entry.getValue() > (have == null ? 0L : have)) {
                if (!refreshed && items instanceof NetworkView) {
                    NetworkView view = (NetworkView) items;
                    if (view.isRefreshing()) {
                        refreshed = true;
                        if (view.readMissing()) {
                            available = items.list();
                            have = available.get(entry.getKey());
                            if (entry.getValue() <= (have == null ? 0L : have)) {
                                continue;
                            }
                        }
                    }
                }
                return ExecutionResult.failure(
                    Localized.key(
                        "scc.craft.msg.missing_item_count",
                        describe(entry.getKey()),
                        entry.getValue(),
                        Long.valueOf(have == null ? 0L : have)));
            }
        }

        Map<ItemKey, Long> taken = new LinkedHashMap<ItemKey, Long>();
        Map<ItemKey, Long> added = new LinkedHashMap<ItemKey, Long>();
        Map<ItemKey, List<NetworkView.InsertPart>> addedParts = new LinkedHashMap<ItemKey, List<NetworkView.InsertPart>>();
        Map<FluidKey, Long> drained = new LinkedHashMap<FluidKey, Long>();
        String problem = null;
        try {
            problem = apply(plan, items, tank, taken, added, addedParts, drained);
        } catch (RuntimeException e) {
            problem = Localized.key("scc.craft.msg.execution_failed", e);
        }
        if (problem == null) {
            return ExecutionResult.success();
        }
        for (Map.Entry<FluidKey, Long> entry : drained.entrySet()) {
            tank.fill(entry.getKey(), entry.getValue(), false);
        }
        for (Map.Entry<ItemKey, Long> entry : added.entrySet()) {
            long left = entry.getValue();
            List<NetworkView.InsertPart> parts = addedParts.get(entry.getKey());
            if (parts != null) {
                for (NetworkView.InsertPart part : parts) {
                    if (left <= 0L) {
                        break;
                    }
                    int request = (int) Math.min(Integer.MAX_VALUE, Math.min(left, (long) part.amount()));
                    ItemStack got = part.connector()
                        .extractForRollback(entry.getKey(), request, false);
                    if (got != null && got.stackSize > 0) {
                        left -= Math.min(left, (long) got.stackSize);
                    }
                }
            }
            if (left > 0L) {
                // What another machine took out in the meantime stays made, and its ingredients stay used up.
                take(items, entry.getKey(), left);
            }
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
        Map<ItemKey, Long> added, Map<ItemKey, List<NetworkView.InsertPart>> addedParts, Map<FluidKey, Long> drained) {
        for (Map.Entry<ItemKey, Long> entry : plan.getItemsTaken()
            .entrySet()) {
            long got = take(items, entry.getKey(), entry.getValue());
            taken.put(entry.getKey(), got);
            if (got < entry.getValue()) {
                return Localized.key("scc.craft.msg.missing_item", describe(entry.getKey()));
            }
        }
        for (Map.Entry<FluidKey, Long> entry : plan.getFluidUsed()
            .entrySet()) {
            long got = tank.drain(entry.getKey(), entry.getValue(), false);
            drained.put(entry.getKey(), got);
            if (got != entry.getValue()) {
                return Localized
                    .key("scc.craft.msg.missing_fluid", entry.getKey(), Long.valueOf(entry.getValue() - got));
            }
        }
        for (Map.Entry<ItemKey, Long> entry : plan.getItemsLeft()
            .entrySet()) {
            List<NetworkView.InsertPart> parts = items instanceof NetworkView ? new ArrayList<NetworkView.InsertPart>()
                : null;
            long put = put(items, entry.getKey(), entry.getValue(), parts);
            if (put > 0L) {
                added.put(entry.getKey(), put);
                if (parts != null && !parts.isEmpty()) {
                    List<NetworkView.InsertPart> all = addedParts.get(entry.getKey());
                    if (all == null) {
                        all = new ArrayList<NetworkView.InsertPart>();
                        addedParts.put(entry.getKey(), all);
                    }
                    all.addAll(parts);
                }
            }
            if (put < entry.getValue()) {
                return Localized.key("scc.craft.msg.no_space_item", describe(entry.getKey()));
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
            ItemStack left = items instanceof NetworkView ? ((NetworkView) items).insertReadable(stack, false)
                : items.insert(stack, false);
            int moved = offered - (left == null ? 0 : left.stackSize);
            if (moved <= 0) {
                break;
            }
            done += moved;
        }
        return done;
    }

    private static long put(ItemStore items, ItemKey key, long amount, List<NetworkView.InsertPart> parts) {
        long done = 0L;
        while (done < amount) {
            ItemStack stack = key.toStack((int) Math.min(Integer.MAX_VALUE, amount - done));
            int offered = stack.stackSize;
            ItemStack left;
            if (parts != null && items instanceof NetworkView) {
                left = ((NetworkView) items).insert(stack, false, parts);
            } else {
                left = items.insert(stack, false);
            }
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
