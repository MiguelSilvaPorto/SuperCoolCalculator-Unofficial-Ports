/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Supply Module, following Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/ProcessingCalculatorBlockEntity.java (tickFuel, tickFluidFuel, tickEnergyFuel).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.controller.EnergyEndpoint;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;

/** Keeps a machine supplied with the fuel its player chose, and with energy. No world in here. */
public final class ProcessingFuel {

    private ProcessingFuel() {}

    /** Tops up the chosen fuel. Without a choice nothing is taken: anything that burns could be meant. */
    public static boolean topUp(MachineTarget target, ItemStore items, FluidStore fluids, ProcessingSettings settings) {
        if (target == null || settings == null || !settings.supplyModule()) {
            return false;
        }
        if (settings.fuelItem() != null) {
            return items != null
                && topUpItem(target, items, settings.fuelItem(), settings.fuelKeep(), Long.MAX_VALUE) > 0;
        }
        return settings.fuelFluid() != null && fluids != null
            && topUpFluid(target, fluids, settings.fuelFluid(), settings.fuelFluidKeep()) > 0;
    }

    /** How many more the machine should hold; 0 when it has enough or takes no such fuel. */
    public static int missing(MachineTarget target, ItemKey fuel, int keep) {
        if (target == null || fuel == null || !target.hasFuelSlot() || !target.acceptsFuelItem(fuel)) {
            return 0;
        }
        return Math.max(
            0,
            Math.min(
                keep,
                fuel.toStack(1)
                    .getMaxStackSize())
                - target.countFuelItems());
    }

    /** Moves fuel into the machine, never more than {@code free}; returns how many arrived. */
    static int topUpItem(MachineTarget target, ItemStore items, ItemKey fuel, int keep, long free) {
        ItemStack empty = target.takeEmptyFuel(fuel);
        if (empty != null) {
            giveBack(target, items, empty);
        }
        int want = (int) Math.min(missing(target, fuel, keep), Math.min(free, items.count(fuel)));
        ItemStack got = want <= 0 ? null : items.extract(fuel, want, false);
        if (got == null || got.stackSize <= 0) {
            return 0;
        }
        int accepted = Math.max(0, Math.min(got.stackSize, target.insertFuelItem(fuel, got.stackSize)));
        if (accepted < got.stackSize) {
            ItemStack left = got.copy();
            left.stackSize -= accepted;
            giveBack(target, items, left);
        }
        return accepted;
    }

    private static void giveBack(MachineTarget target, ItemStore items, ItemStack stack) {
        ItemStack rest = items.insert(stack, false);
        if (rest != null && rest.stackSize > 0) {
            target.dropFuel(rest);
        }
    }

    static int topUpFluid(MachineTarget target, FluidStore fluids, FluidKey fuel, int keep) {
        int missing = keep - target.countFluid(fuel);
        long got = missing <= 0 ? 0L : fluids.drain(fuel, missing, false);
        if (got <= 0L) {
            return 0;
        }
        int accepted = Math.max(0, Math.min((int) got, target.insertFluid(fuel, (int) got)));
        if (accepted < got) {
            fluids.fill(fuel, got - accepted, false);
        }
        return accepted;
    }

    /**
     * Moves energy from the network into the machine, at most {@code most} per call; returns what arrived. The network
     * pays exactly that: what the machine does not take goes back.
     */
    public static long topUpEnergy(EnergyEndpoint machine, EnergyEndpoint network, long most) {
        long want = machine == null || network == null || most <= 0L ? 0L : machine.insert(most, true);
        want = want <= 0L ? 0L : Math.min(want, network.extract(want, true));
        // A GregTech machine takes whole packets, so less energy can mean none at all.
        want = want <= 0L ? 0L : machine.insert(want, true);
        long drawn = want <= 0L ? 0L : network.extract(want, false);
        if (drawn <= 0L) {
            return 0L;
        }
        long accepted = Math.max(0L, Math.min(drawn, machine.insert(drawn, false)));
        if (accepted < drawn) {
            network.insert(drawn - accepted, false);
        }
        return accepted;
    }
}
