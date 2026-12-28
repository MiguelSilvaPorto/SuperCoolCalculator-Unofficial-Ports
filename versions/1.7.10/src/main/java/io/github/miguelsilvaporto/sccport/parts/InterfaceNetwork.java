/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Network inventory list and step glue adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/NetworkView.java, network/SubnetPort.java and InterfaceBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.block.ConnectorInventory;
import io.github.miguelsilvaporto.sccport.iface.InterfaceEngine;
import io.github.miguelsilvaporto.sccport.iface.InterfaceStepResult;
import io.github.miguelsilvaporto.sccport.storage.ConnectorRef;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.storage.StorageAccess;

/** Pure glue between a live {@link NetworkView} and the {@link InterfaceEngine}. */
public final class InterfaceNetwork {

    /** Last built inventory list per view; wrappers keep reading the live connector states. */
    private static final WeakHashMap<NetworkView, List<IInventory>> INVENTORIES = new WeakHashMap<NetworkView, List<IInventory>>();

    private InterfaceNetwork() {}

    /** Network storages in store priority order, each storage once, subnet views included. */
    public static List<IInventory> inventories(NetworkView view) {
        if (view == null) {
            return Collections.emptyList();
        }
        synchronized (INVENTORIES) {
            List<IInventory> cached = INVENTORIES.get(view);
            if (cached != null) {
                return cached;
            }
        }
        List<IInventory> result = new ArrayList<IInventory>();
        Set<StorageAccess.StorageKey> seen = new HashSet<StorageAccess.StorageKey>();
        for (ConnectorRef connector : view.storages()) {
            if (connector == null || !connector.alive()) {
                continue;
            }
            StorageAccess.Storage storage;
            try {
                storage = connector.storage();
            } catch (Throwable ignored) {
                storage = null;
            }
            if (storage == null || storage.bulk() == null) {
                continue;
            }
            StorageAccess.StorageKey key = storage.key();
            if (key != null && !seen.add(key)) {
                continue;
            }
            result.add(new ConnectorInventory(connector));
        }
        List<IInventory> unmodifiable = Collections.unmodifiableList(result);
        synchronized (INVENTORIES) {
            List<IInventory> existing = INVENTORIES.get(view);
            if (existing != null) {
                return existing;
            }
            INVENTORIES.put(view, unmodifiable);
        }
        return unmodifiable;
    }

    /** One balance pass over the live network; false when there is no network at all. */
    public static InterfaceStepResult step(InterfaceEngine engine, NetworkView view) {
        if (engine == null || view == null) {
            return null;
        }
        if (view.storages()
            .isEmpty()) {
            return engine.step(Collections.<IInventory>emptyList());
        }
        List<IInventory> list = inventories(view);
        engine.setNetwork(list);
        return engine.step(list);
    }

    /**
     * Inserts an outside stack straight into the live network. Returns null when everything fit,
     * otherwise the remainder. Simulation and real scans use the same inventory list.
     */
    private static boolean ready(NetworkView view) {
        if (view == null) {
            return false;
        }
        view.keepFresh(view);
        return !view.isDiscovering() || view.readMissing();
    }

    public static ItemStack insert(InterfaceEngine engine, NetworkView view, ItemStack stack, boolean simulate) {
        if (engine == null || stack == null || stack.stackSize <= 0) {
            return stack == null ? null : stack.copy();
        }
        if (view == null || view.storages()
            .isEmpty() || !ready(view)) {
            return stack.copy();
        }
        List<IInventory> list = inventories(view);
        engine.setNetwork(list);
        return engine.insertExternal(list, stack, simulate);
    }

    /**
     * Takes everything out of the nine buffer slots, puts as much as fits back into the live
     * network and returns what did not fit (for dropping at the block). Never creates or deletes.
     */
    public static List<ItemStack> emptyInto(InterfaceEngine engine, NetworkView view) {
        List<ItemStack> leftovers = new ArrayList<ItemStack>();
        if (engine == null) {
            return leftovers;
        }
        List<ItemStack> drained = engine.emptyBuffer();
        boolean canStore = view != null && !view.storages()
            .isEmpty() && ready(view);
        for (ItemStack stack : drained) {
            if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
                continue;
            }
            ItemStack remainder = stack;
            if (canStore) {
                try {
                    remainder = view.insert(stack.copy(), false);
                } catch (Throwable ignored) {
                    remainder = stack.copy();
                }
            }
            if (remainder != null && remainder.stackSize > 0) {
                leftovers.add(remainder.copy());
            }
        }
        return leftovers;
    }

    /** Gives one stack back to the network or returns it when it did not fit. */
    public static ItemStack giveBackOne(NetworkView view, ItemStack stack) {
        if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            return null;
        }
        if (view == null || view.storages()
            .isEmpty() || !ready(view)) {
            return stack.copy();
        }
        try {
            ItemStack remainder = view.insert(stack.copy(), false);
            return remainder == null || remainder.stackSize <= 0 ? null : remainder.copy();
        } catch (Throwable ignored) {
            return stack.copy();
        }
    }
}
