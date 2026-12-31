/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Supply module fuel top-up: keeps a machine's fuel slot stocked (item fuel) and tops up a fluid
 * tank that already holds fuel fluid to fuelFluidKeep, without losing or duplicating anything.
 * Adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/ProcessingCalculatorBlockEntity.java tickFuel/pushFuel.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.Map;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Pure fuel supply logic for the Supply Module (no world or ticking code). */
public final class ProcessingFuel {

    private ProcessingFuel() {}

    /**
     * Tops up item fuel and/or fluid fuel according to the calculator settings. Returns true when
     * anything moved. The supply module must be installed; otherwise nothing happens.
     */
    public static boolean topUp(MachineTarget target, ItemStore items, FluidStore fluids, ProcessingSettings settings) {
        return topUp(target, items, fluids, 0L, settings, null);
    }

    public static boolean topUp(MachineTarget target, ItemStore items, FluidStore fluids, long networkEnergy,
        ProcessingSettings settings) {
        return topUp(target, items, fluids, networkEnergy, settings, null);
    }

    public static boolean topUp(MachineTarget target, ItemStore items, FluidStore fluids, long networkEnergy,
        ProcessingSettings settings, SccTier tier) {
        if (target == null || settings == null || !settings.supplyModule()) {
            return false;
        }
        boolean changed = false;
        changed |= topUpItems(target, items, settings);
        changed |= topUpFluid(target, fluids, settings);
        if (settings.fuelEnergy()) {
            long accepted = pushEnergy(target, networkEnergy, settings, tier);
            if (accepted > 0L) {
                changed = true;
            }
        }
        return changed;
    }

    private static boolean topUpItems(MachineTarget target, ItemStore items, ProcessingSettings settings) {
        if (!settings.fuelItem() || items == null || !target.hasFuelSlot()) {
            return false;
        }
        ItemKey chosen = settings.fuelItemKey();
        if (chosen == null) {
            // No fuel chosen: take nothing, never guess.
            return false;
        }
        int keep = settings.fuelKeep();
        int have = target.countFuelItems();
        if (have >= keep) {
            return false;
        }
        long available;
        try {
            available = items.count(chosen);
        } catch (Throwable ignored) {
            available = 0L;
        }
        if (available <= 0L) {
            return false;
        }
        if (!target.acceptsFuelItem(chosen)) {
            return false;
        }
        int missing = keep - have;
        int want = (int) Math.min(missing, Math.min(Integer.MAX_VALUE, available));
        if (want <= 0) {
            return false;
        }
        ItemStack got;
        try {
            got = items.extract(chosen, want, false);
        } catch (Throwable ignored) {
            got = null;
        }
        if (got == null || got.stackSize <= 0) {
            return false;
        }
        int accepted = Math.max(0, Math.min(got.stackSize, target.insertFuelItem(chosen, got.stackSize)));
        if (accepted < got.stackSize) {
            ItemStack left = got.copy();
            left.stackSize = got.stackSize - accepted;
            try {
                items.insert(left, false);
            } catch (Throwable ignored) {
                // the network store is expected to accept its own extraction back
            }
        }
        return accepted > 0;
    }

    private static boolean topUpFluid(MachineTarget target, FluidStore fluids, ProcessingSettings settings) {
        if (!settings.fuelFluid() || fluids == null) {
            return false;
        }
        int keep = settings.fuelFluidKeep();
        FluidKey chosen = settings.fuelFluidKey();
        Map<FluidKey, Integer> tanks = target.inputFluids();
        if (tanks == null || tanks.isEmpty()) {
            // With a chosen fluid, an empty tank may still be filled.
            if (chosen == null) {
                return false;
            }
        }
        // Determine which fluid to top up.
        FluidKey keyToUse = chosen;
        if (keyToUse == null) {
            // Legacy behaviour: only tanks that already hold a fluid.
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
                return topUpOneFluid(target, fluids, key, have, keep);
            }
            return false;
        }
        // If machine exposes tanks, find a matching/empty tank.
        if (tanks != null && !tanks.isEmpty()) {
            for (Map.Entry<FluidKey, Integer> entry : tanks.entrySet()) {
                FluidKey key = entry.getKey();
                int have = entry.getValue() == null ? 0
                    : entry.getValue()
                        .intValue();
                if (key == null) {
                    continue;
                }
                if (!key.equals(keyToUse)) {
                    continue;
                }
                if (have >= keep) {
                    continue;
                }
                return topUpOneFluid(target, fluids, keyToUse, have, keep);
            }
        }
        // Empty tank with chosen fluid: fill it.
        int have = target.countFluid(keyToUse);
        if (have >= keep) {
            return false;
        }
        return topUpOneFluid(target, fluids, keyToUse, have, keep);
    }

    private static boolean topUpOneFluid(MachineTarget target, FluidStore fluids, FluidKey key, int have, int keep) {
        long want = Math.max(0L, keep - have);
        if (want <= 0L) {
            return false;
        }
        long drained;
        try {
            drained = Math.max(0L, Math.min(want, fluids.drain(key, want, false)));
        } catch (Throwable ignored) {
            drained = 0L;
        }
        if (drained <= 0L) {
            return false;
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
        return accepted > 0;
    }

    public static long pushEnergy(MachineTarget target, long networkEnergy, ProcessingSettings settings, SccTier tier) {
        return pushEnergy(target, networkEnergy, settings, tier, null);
    }

    public static long pushEnergy(MachineTarget target, long networkEnergy, ProcessingSettings settings, SccTier tier,
        Object ignored) {
        if (target == null || settings == null || !settings.supplyModule() || !settings.fuelEnergy()) {
            return 0L;
        }
        if (!target.acceptsEnergy()) {
            return 0L;
        }
        long rate = tier == null ? 1000L : Math.max(1L, tier.energyPerTick());
        long amount = Math.min(Math.max(0L, networkEnergy), rate);
        long stored = target.energyStored();
        long capacity = target.energyCapacity();
        long room = capacity > stored ? capacity - stored : 0L;
        amount = Math.min(amount, room);
        if (amount <= 0L) {
            return 0L;
        }
        return target.insertEnergy(amount);
    }

    public static long topUpEnergy(MachineTarget target, long networkEnergy, ProcessingSettings settings,
        SccTier tier) {
        return pushEnergy(target, networkEnergy, settings, tier);
    }

    public static long supplyEnergy(MachineTarget target, long networkEnergy, ProcessingSettings settings,
        SccTier tier) {
        return pushEnergy(target, networkEnergy, settings, tier);
    }

    // Legacy entry point kept for callers that pass an energy store as Object.
    public static long pushEnergy(MachineTarget target, Object energyStore, ProcessingSettings settings, SccTier tier) {
        long available = 0L;
        if (energyStore instanceof Number) {
            available = ((Number) energyStore).longValue();
        }
        return pushEnergy(target, available, settings, tier);
    }
}
