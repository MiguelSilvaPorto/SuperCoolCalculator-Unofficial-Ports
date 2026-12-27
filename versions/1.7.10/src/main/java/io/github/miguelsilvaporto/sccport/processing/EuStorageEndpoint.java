/*
 * Part of Super Cool Calculator (Unofficial Port).
 * EU battery buffer / capacitor bank endpoint: a source battery that stores EU and can output at
 * most voltage*amperage per tick; batteries only. FE values follow GregTech's EU/RF rate.
 */
package io.github.miguelsilvaporto.sccport.processing;

import io.github.miguelsilvaporto.sccport.controller.EnergyEndpoint;

/** FE view of an EU storage block (battery buffer / capacitor bank); batteries only. */
public final class EuStorageEndpoint implements EnergyEndpoint, TickAwareEndpoint {

    private final String id;
    private final long capacityEu;
    private final long maxVoltage;
    private final long maxAmperage;
    private final long ratePer100Eu;
    private long storedEu;
    private long extractedThisTickEu;

    public EuStorageEndpoint(String id, long storedEu, long capacityEu, long maxVoltage, long maxAmperage) {
        this(id, storedEu, capacityEu, maxVoltage, maxAmperage, GregTechPower.euToRfPer100());
    }

    public EuStorageEndpoint(String id, long storedEu, long capacityEu, long maxVoltage, long maxAmperage,
        long ratePer100Eu) {
        this.id = id == null ? "eu-storage" : id;
        this.capacityEu = Math.max(0L, capacityEu);
        this.storedEu = Math.max(0L, Math.min(this.capacityEu, storedEu));
        this.maxVoltage = Math.max(1L, maxVoltage);
        this.maxAmperage = Math.max(1L, maxAmperage);
        this.ratePer100Eu = ratePer100Eu > 0L ? ratePer100Eu : GregTechPower.DEFAULT_EU_TO_RF_PER_100;
    }

    public long storedEu() {
        return storedEu;
    }

    public long ratePer100Eu() {
        return ratePer100Eu;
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
        return EuEnergyEndpoint.euToFeCeil(storedEu, ratePer100Eu);
    }

    @Override
    public long capacity() {
        return EuEnergyEndpoint.euToFeCeil(capacityEu, ratePer100Eu);
    }

    @Override
    public long insert(long amountFe, boolean simulate) {
        if (amountFe <= 0L) {
            return 0L;
        }
        long budgetEu = EuEnergyEndpoint.feToEuFloor(amountFe, ratePer100Eu);
        long roomEu = Math.max(0L, capacityEu - storedEu);
        long eu = Math.min(budgetEu, roomEu);
        if (eu <= 0L) {
            return 0L;
        }
        long cost = EuEnergyEndpoint.euToFeCeil(eu, ratePer100Eu);
        if (cost > amountFe) {
            eu--;
            if (eu <= 0L) {
                return 0L;
            }
            cost = EuEnergyEndpoint.euToFeCeil(eu, ratePer100Eu);
            if (cost > amountFe) {
                return 0L;
            }
        }
        if (!simulate) {
            storedEu += eu;
            // Power returned because the target refused it must not use up this tick's output
            // amperage, or a failed try would starve later targets that could take the power.
            extractedThisTickEu = Math.max(0L, extractedThisTickEu - eu);
        }
        return cost;
    }

    @Override
    public void beginTick() {
        extractedThisTickEu = 0L;
    }

    @Override
    public long extract(long amountFe, boolean simulate) {
        if (amountFe <= 0L) {
            return 0L;
        }
        long budgetEu = EuEnergyEndpoint.feToEuFloor(amountFe, ratePer100Eu);
        if (budgetEu <= 0L) {
            return 0L;
        }
        long packetCap = EuEnergyEndpoint.saturatedMultiply(maxVoltage, maxAmperage);
        long remainingOutput = Math.max(0L, packetCap - extractedThisTickEu);
        long available = Math.min(storedEu, remainingOutput);
        long eu = Math.min(budgetEu, available);
        if (eu <= 0L) {
            return 0L;
        }
        long cost = EuEnergyEndpoint.euToFeCeil(eu, ratePer100Eu);
        if (cost > amountFe) {
            eu--;
            if (eu <= 0L) {
                return 0L;
            }
            cost = EuEnergyEndpoint.euToFeCeil(eu, ratePer100Eu);
            if (cost > amountFe) {
                return 0L;
            }
        }
        if (!simulate) {
            storedEu -= eu;
            extractedThisTickEu += eu;
        }
        return cost;
    }
}
