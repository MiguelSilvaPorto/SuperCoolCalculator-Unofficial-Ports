/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Safe EU feeding (rule 12): never sends more than the machine's input voltage or amperage,
 * never overfills it and never calls it at a voltage that could explode the machine.
 */
package io.github.miguelsilvaporto.sccport.processing;

import io.github.miguelsilvaporto.sccport.controller.EnergyEndpoint;

/** Feeds a GregTech EU consumer from an FE distributor budget (4 FE = 1 EU). */
public final class EuEnergyEndpoint implements EnergyEndpoint {

    public static final long FE_PER_EU = 4L;

    private final EuMachine machine;
    private final String id;
    private long lastVoltage;
    private long lastAmperage;

    public EuEnergyEndpoint(EuMachine machine, String id) {
        if (machine == null) {
            throw new IllegalArgumentException("machine");
        }
        this.machine = machine;
        this.id = id == null ? "eu:"
            + machine.getClass()
                .getName() : id;
    }

    public EuMachine machine() {
        return machine;
    }

    public long lastVoltage() {
        return lastVoltage;
    }

    public long lastAmperage() {
        return lastAmperage;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public Kind kind() {
        return Kind.MACHINE;
    }

    @Override
    public long stored() {
        return saturatedMultiply(machine.storedEu(), FE_PER_EU);
    }

    @Override
    public long capacity() {
        return saturatedMultiply(machine.capacityEu(), FE_PER_EU);
    }

    @Override
    public long insert(long amountFe, boolean simulate) {
        if (amountFe < FE_PER_EU) {
            return 0L;
        }
        long roomEu = Math.max(0L, machine.capacityEu() - machine.storedEu());
        long wantEu = amountFe / FE_PER_EU;
        long eu = Math.min(wantEu, roomEu);
        if (eu <= 0L) {
            return 0L;
        }
        long maxVoltage = Math.max(1L, machine.maxVoltage());
        long maxAmps = Math.max(1L, machine.maxAmperage());
        long voltage;
        long amperage;
        if (eu <= maxVoltage) {
            voltage = eu;
            amperage = 1L;
        } else {
            voltage = maxVoltage;
            amperage = Math.min(maxAmps, eu / voltage);
            if (amperage <= 0L) {
                return 0L;
            }
        }
        // Hard safety caps: exceeding either value makes GregTech explode the machine.
        voltage = Math.min(voltage, maxVoltage);
        amperage = Math.min(amperage, maxAmps);
        long offeredEu = Math.min(machine.capacityEu() - machine.storedEu(), voltage * amperage);
        if (offeredEu <= 0L || voltage <= 0L || amperage <= 0L) {
            return 0L;
        }
        lastVoltage = voltage;
        lastAmperage = amperage;
        if (simulate) {
            return offeredEu * FE_PER_EU;
        }
        long injected = machine.injectEu(voltage, amperage);
        if (injected < 0L) {
            injected = 0L;
        }
        if (injected > offeredEu) {
            injected = offeredEu;
        }
        return injected * FE_PER_EU;
    }

    @Override
    public long extract(long amount, boolean simulate) {
        return 0L; // a machine buffer is never drained as a battery (rule 8)
    }

    static long saturatedMultiply(long a, long b) {
        if (a <= 0L || b <= 0L) {
            return 0L;
        }
        if (a > Long.MAX_VALUE / b) {
            return Long.MAX_VALUE;
        }
        return a * b;
    }
}
