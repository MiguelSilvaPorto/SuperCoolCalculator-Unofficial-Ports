/*
 * Logic and values ported from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), pushOut/orderMissing
 * in TransferCalculatorBlockEntity; see licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.transfer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Finds positive item export rules whose item the network does not hold (nor any matching loose
 * variant) and asks the order tracker to craft the missing amount. Called on the server thread
 * after a work pass when {@code craftExports} is on.
 */
public final class TransferOrderTrigger {

    private static final int SLOTS = FilterList.SLOTS;

    private TransferOrderTrigger() {}

    private static final class Candidate {

        final int slot;
        final ItemKey key;
        final int amount;

        Candidate(int slot, ItemKey key, int amount) {
            this.slot = slot;
            this.key = key;
            this.amount = amount;
        }
    }

    /**
     * Checks every export slot (starting at {@code startSlot}) for missing stock and requests an
     * order for each one that has room in the container. Returns true when at least one new order
     * was submitted.
     */
    public static boolean requestMissing(TransferOrders orders, TransferOrders.Backend backend,
        TransferSettings settings, int batch, IInventory container, int touchedFace, int startSlot) {
        if (orders == null || backend == null || settings == null || container == null) {
            return false;
        }
        if (!settings.craftExports()) {
            return false;
        }
        TransferMode effective = settings.sides()
            .effectiveMode(settings.mode(), SideModes.ITEMS, touchedFace);
        if (effective == null || !effective.exports()) {
            return false;
        }
        FilterList export = settings.exportList();
        if (!export.hasPositive()) {
            return false;
        }
        int maxPerOrder = Math.min(Math.max(1, batch), TransferOrders.MAX_ORDER);
        long now = backend.now();
        List<Candidate> candidates = new ArrayList<Candidate>();
        int start = Math.floorMod(startSlot, SLOTS);
        for (int i = 0; i < SLOTS; i++) {
            int slot = (start + i) % SLOTS;
            ItemStack icon = export.getFilter(slot);
            if (icon == null || icon.getItem() == null
                || export.isDenied(slot)
                || export.isFluid(slot)
                || export.getTag(slot) != null) {
                continue;
            }
            ItemKey key = ItemKey.of(icon);
            if (key == null || orders.busy(key, now)) {
                continue;
            }
            int limit = maxPerOrder;
            int keep = export.getKeep(slot);
            if (keep > 0) {
                long present = TransferEngine.countInContainer(container, key);
                long room = keep - present;
                if (room <= 0L) {
                    continue;
                }
                limit = (int) Math.min(limit, room);
            }
            if (limit <= 0) {
                continue;
            }
            int fits = TransferEngine.roomInContainer(
                container,
                touchedFace,
                icon,
                limit,
                !settings.sides()
                    .manual(SideModes.ITEMS));
            if (fits > 0) {
                candidates.add(new Candidate(slot, key, fits));
            }
        }
        if (candidates.isEmpty()) {
            return false;
        }
        Map<ItemKey, Long> stock;
        try {
            stock = backend.stockSnapshot();
        } catch (Throwable ignored) {
            return false;
        }
        if (stock == null) {
            stock = java.util.Collections.emptyMap();
        }
        boolean requested = false;
        boolean quiet = settings.quiet();
        for (Candidate candidate : candidates) {
            boolean present = false;
            for (Map.Entry<ItemKey, Long> entry : stock.entrySet()) {
                ItemKey stockKey = entry.getKey();
                Long amount = entry.getValue();
                if (stockKey == null || amount == null || amount.longValue() <= 0L) {
                    continue;
                }
                if (export.matchesSlot(candidate.slot, stockKey.toStack(1))) {
                    present = true;
                    break;
                }
            }
            if (present) {
                continue;
            }
            if (orders.request(candidate.key, candidate.amount, quiet, backend)) {
                requested = true;
            }
        }
        return requested;
    }

    /** Convenience overload starting at slot 0. */
    public static boolean requestMissing(TransferOrders orders, TransferOrders.Backend backend,
        TransferSettings settings, int batch, IInventory container, int touchedFace) {
        return requestMissing(orders, backend, settings, batch, container, touchedFace, 0);
    }
}
