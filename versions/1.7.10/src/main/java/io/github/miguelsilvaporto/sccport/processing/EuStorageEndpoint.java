/*
 * Part of Super Cool Calculator (Unofficial Port).
 * EU battery buffer / capacitor bank endpoint: a source battery that stores EU and can output at
 * most voltage*amperage per tick, used for rule 12 tests with GregTech storage blocks.
 */
package io.github.miguelsilvaporto.sccport.processing;

import io.github.miguelsilvaporto.sccport.controller.EnergyEndpoint;

/** FE view of an EU storage block (battery buffer / capacitor bank); batteries only. */
public final class EuStorageEndpoint implements EnergyEndpoint, TickAwareEndpoint {

    private final String id;
    private long storedEu;
    private final long capacityEu;
    private final long maxVoltage;
    private final long maxAmperage;
    private long extractedThisTickEu;

    public EuStorageEndpoint(String id, long storedEu, long capacityEu, long maxVoltage, long maxAmperage) {
        this.id = id == null ? "eu-storage" : id;
        this.capacityEu = Math.max(0L, capacityEu);
        this.storedEu = Math.max(0L, Math.min(this.capacityEu, storedEu));
        this.maxVoltage = Math.max(1L, maxVoltage);
        this.maxAmperage = Math.max(1L, maxAmperage);
    }

    public long storedEu() {
        return storedEu;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public Kind kind() {
        return Kind.BATTERY;
    }

    @Override
    public long stored() {
        return EuEnergyEndpoint.saturatedMultiply(storedEu, EuEnergyEndpoint.FE_PER_EU);
    }

    @Override
    public long capacity() {
        return EuEnergyEndpoint.saturatedMultiply(capacityEu, EuEnergyEndpoint.FE_PER_EU);
    }

    @Override
    public long insert(long amountFe, boolean simulate) {
        if (amountFe < EuEnergyEndpoint.FE_PER_EU) {
            return 0L;
        }
        long roomEu = Math.max(0L, capacityEu - storedEu);
        long eu = Math.min(amountFe / EuEnergyEndpoint.FE_PER_EU, roomEu);
        if (eu <= 0L) {
            return 0L;
        }
        if (!simulate) {
            storedEu += eu;
        }
        return eu * EuEnergyEndpoint.FE_PER_EU;
    }

    @Override
    public void beginTick() {
        extractedThisTickEu = 0L;
    }

    @Override
    public long extract(long amountFe, boolean simulate) {
        if (amountFe < EuEnergyEndpoint.FE_PER_EU) {
            return 0L;
        }
        long wantEu = amountFe / EuEnergyEndpoint.FE_PER_EU;
        long packetCap = saturatedMultiply(maxVoltage, maxAmperage);
        long remainingOutput = Math.max(0L, packetCap - extractedThisTickEu);
        long available = Math.min(storedEu, remainingOutput);
        long eu = Math.min(wantEu, available);
        if (eu <= 0L) {
            return 0L;
        }
        if (!simulate) {
            storedEu -= eu;
            extractedThisTickEu += eu;
        }
        return eu * EuEnergyEndpoint.FE_PER_EU;
    }

    private static long saturatedMultiply(long a, long b) {
        if (a <= 0L || b <= 0L) {
            return 0L;
        }
        if (a > Long.MAX_VALUE / b) {
            return Long.MAX_VALUE;
        }
        return a * b;
    }
}
