/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Feeds a GregTech EU consumer from an FE distributor budget at GregTech's own rate (1 EU =
 * 3.6 FE in GTNH 2.9.3). Every packet has exactly the machine's input voltage and at most its
 * input amperage, the machine returns the amperes it took and only those are paid for, rounded
 * up so no power is created.
 */
package io.github.miguelsilvaporto.sccport.processing;

import io.github.miguelsilvaporto.sccport.controller.EnergyEndpoint;

/** Feeds a GregTech EU consumer from an FE distributor budget. */
public final class EuEnergyEndpoint implements EnergyEndpoint, TickAwareEndpoint {

    private final EuMachine machine;
    private final String id;
    private final long ratePer100Eu;
    private long acceptedThisTick;
    private long lastVoltage;
    private long lastAmperage;

    public EuEnergyEndpoint(EuMachine machine, String id) {
        this(machine, id, GregTechPower.euToRfPer100());
    }

    public EuEnergyEndpoint(EuMachine machine, String id, long ratePer100Eu) {
        if (machine == null) {
            throw new IllegalArgumentException("machine");
        }
        this.machine = machine;
        this.id = id == null ? "eu:" + machine.getClass()
            .getName() : id;
        this.ratePer100Eu = ratePer100Eu > 0L ? ratePer100Eu : GregTechPower.DEFAULT_EU_TO_RF_PER_100;
    }

    public EuMachine machine() {
        return machine;
    }

    public long ratePer100Eu() {
        return ratePer100Eu;
    }

    public long lastVoltage() {
        return lastVoltage;
    }

    public long lastAmperage() {
        return lastAmperage;
    }

    /** FE charged for {@code eu} EU, rounded up so the network never pays less than the rate. */
    public long feForEu(long eu) {
        return euToFeCeil(eu, ratePer100Eu);
    }

    static long euToFeCeil(long eu, long ratePer100Eu) {
        if (eu <= 0L || ratePer100Eu <= 0L) {
            return 0L;
        }
        long whole = eu / 100L;
        long rem = eu % 100L;
        long base = whole != 0L && whole > Long.MAX_VALUE / ratePer100Eu ? Long.MAX_VALUE : whole * ratePer100Eu;
        long extra = rem == 0L ? 0L : (rem * ratePer100Eu + 99L) / 100L;
        if (base > Long.MAX_VALUE - extra) {
            return Long.MAX_VALUE;
        }
        return base + extra;
    }

    static long feToEuFloor(long fe, long ratePer100Eu) {
        if (fe <= 0L || ratePer100Eu <= 0L) {
            return 0L;
        }
        long whole = fe / ratePer100Eu;
        long frac = (fe % ratePer100Eu) * 100L / ratePer100Eu;
        if (whole > Long.MAX_VALUE / 100L) {
            return Long.MAX_VALUE;
        }
        long out = whole * 100L;
        return out > Long.MAX_VALUE - frac ? Long.MAX_VALUE : out + frac;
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
    public void beginTick() {
        acceptedThisTick = 0L;
    }

    @Override
    public long stored() {
        long eu = machine.storedEu();
        if (eu <= 0L) {
            return 0L;
        }
        return safeMultiplyDivideFloor(eu, ratePer100Eu, 100L);
    }

    @Override
    public long capacity() {
        long eu = machine.capacityEu();
        if (eu <= 0L) {
            return 0L;
        }
        return euToFeCeil(eu, ratePer100Eu);
    }

    @Override
    public long insert(long amountFe, boolean simulate) {
        if (amountFe <= 0L) {
            return 0L;
        }
        long voltage = machine.maxVoltage();
        if (voltage <= 0L) {
            return 0L;
        }
        long maxAmps = machine.maxAmperage();
        long availableAmps = Math.max(0L, maxAmps - acceptedThisTick);
        if (availableAmps <= 0L) {
            return 0L;
        }
        long budgetEu = feToEuFloor(amountFe, ratePer100Eu);
        long ampsByBudget = budgetEu / voltage;
        if (ampsByBudget <= 0L) {
            return 0L;
        }
        long capacity = machine.capacityEu();
        long stored = machine.storedEu();
        long roomEu = Math.max(0L, capacity - stored);
        long ampsByRoom = roomEu / voltage;
        long amps = Math.min(Math.min(availableAmps, ampsByBudget), ampsByRoom);
        if (amps <= 0L) {
            return 0L;
        }
        long packetEu;
        if (amps > Long.MAX_VALUE / voltage) {
            return 0L;
        }
        packetEu = amps * voltage;
        long cost = euToFeCeil(packetEu, ratePer100Eu);
        if (cost <= 0L || cost > amountFe) {
            // Rounding can make the last amp cost more than the remaining budget.
            if (amps <= 1L) {
                return 0L;
            }
            amps--;
            packetEu = amps * voltage;
            cost = euToFeCeil(packetEu, ratePer100Eu);
            if (cost <= 0L || cost > amountFe) {
                return 0L;
            }
        }
        if (simulate) {
            lastVoltage = voltage;
            lastAmperage = amps;
            return cost;
        }
        long taken = machine.injectAmperes(voltage, amps);
        if (taken <= 0L) {
            return 0L;
        }
        if (taken > amps) {
            taken = amps;
        }
        acceptedThisTick += taken;
        lastVoltage = voltage;
        lastAmperage = taken;
        long spentEu;
        if (taken > Long.MAX_VALUE / voltage) {
            spentEu = Long.MAX_VALUE;
        } else {
            spentEu = taken * voltage;
        }
        long spent = euToFeCeil(spentEu, ratePer100Eu);
        return Math.min(amountFe, spent);
    }

    @Override
    public long extract(long amount, boolean simulate) {
        return 0L; // a machine buffer is never drained as a battery (rule 8)
    }

    private static long safeMultiplyDivideFloor(long value, long mul, long div) {
        if (value <= 0L || mul <= 0L || div <= 0L) {
            return 0L;
        }
        long whole = value / div;
        long rem = value % div;
        long a = whole != 0L && whole > Long.MAX_VALUE / mul ? Long.MAX_VALUE : whole * mul;
        long b = rem * mul / div;
        if (a > Long.MAX_VALUE - b) {
            return Long.MAX_VALUE;
        }
        return a + b;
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
