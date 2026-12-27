/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Supply module fuel top-up: keeps a machine's fuel slot stocked (item fuel) and tops up a fluid
 * tank that already holds fuel fluid to fuelFluidKeep, without losing or duplicating anything.
 * Adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/ProcessingCalculatorBlockEntity.java tickFuel/pushFuel.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.Collections;
import java.util.Map;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;

/** Pure fuel supply logic for the Supply Module (no world or ticking code). */
public final class ProcessingFuel {

    private ProcessingFuel() {}

    /**
     * Tops up item fuel and/or fluid fuel according to the calculator settings. Returns true when
     * anything moved. The supply module must be installed; otherwise nothing happens.
     */
    public static boolean topUp(MachineTarget target, ItemStore items, FluidStore fluids, ProcessingSettings settings) {
        if (target == null || settings == null || !settings.supplyModule()) {
            return false;
        }
        boolean changed = false;
        changed |= topUpItems(target, items, settings);
        changed |= topUpFluid(target, fluids, settings);
        return changed;
    }

    private static boolean topUpItems(MachineTarget target, ItemStore items, ProcessingSettings settings) {
        if (!settings.fuelItem() || items == null || !target.hasFuelSlot()) {
            return false;
        }
        int keep = settings.fuelKeep();
        int have = target.countFuelItems();
        if (have >= keep) {
            return false;
        }
        Map<ItemKey, Long> listing;
        try {
            listing = items.list();
        } catch (Throwable ignored) {
            listing = Collections.emptyMap();
        }
        int missing = keep - have;
        boolean changed = false;
        for (Map.Entry<ItemKey, Long> entry : listing.entrySet()) {
            if (missing <= 0) {
                break;
            }
            ItemKey key = entry.getKey();
            Long amount = entry.getValue();
            if (key == null || amount == null || amount.longValue() <= 0L || !target.acceptsFuelItem(key)) {
                continue;
            }
            int want = (int) Math.min(missing, Math.min(Integer.MAX_VALUE, amount.longValue()));
            ItemStack got;
            try {
                got = items.extract(key, want, false);
            } catch (Throwable ignored) {
                got = null;
            }
            if (got == null || got.stackSize <= 0) {
                continue;
            }
            int accepted = Math.max(0, Math.min(got.stackSize, target.insertFuelItem(key, got.stackSize)));
            if (accepted < got.stackSize) {
                ItemStack left = got.copy();
                left.stackSize = got.stackSize - accepted;
                try {
                    items.insert(left, false);
                } catch (Throwable ignored) {
                    // the network store is expected to accept its own extraction back
                }
            }
            if (accepted > 0) {
                missing -= accepted;
                changed = true;
            }
        }
        return changed;
    }

    private static boolean topUpFluid(MachineTarget target, FluidStore fluids, ProcessingSettings settings) {
        if (!settings.fuelFluid() || fluids == null) {
            return false;
        }
        int keep = settings.fuelFluidKeep();
        Map<FluidKey, Integer> tanks = target.inputFluids();
        if (tanks == null || tanks.isEmpty()) {
            return false;
        }
        for (Map.Entry<FluidKey, Integer> entry : tanks.entrySet()) {
            FluidKey key = entry.getKey();
            int have = entry.getValue() == null ? 0
                : entry.getValue()
                    .intValue();
            if (key == null || have <= 0 || have >= keep) {
                continue;
            }
            long want = keep - have;
            long drained;
            try {
                drained = Math.max(0L, Math.min(want, fluids.drain(key, want, false)));
            } catch (Throwable ignored) {
                drained = 0L;
            }
            if (drained <= 0L) {
                continue;
            }
            int offered = (int) Math.min(Integer.MAX_VALUE, drained);
            int accepted = Math.max(0, Math.min(offered, target.insertFluid(key, offered)));
            long leftover = drained - accepted;
            if (leftover > 0L) {
                try {
                    fluids.fill(key, leftover, false);
                } catch (Throwable ignored) {
                    // storage is expected to take its own fluid back
                }
            }
            if (accepted > 0) {
                return true;
            }
        }
        return false;
    }
}
