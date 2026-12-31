/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Costs of a plan: machines on the network (count, voltage, power), calculation crafters
 * (speed per tier, capacity, busy work) and the crafting table fallback.
 */
package io.github.miguelsilvaporto.sccport.craft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Immutable snapshot of what can run a recipe right now. Every existing planner overload uses
 * {@link #DEFAULT}, which keeps the old behaviour (a machine type present in the recipe source is
 * assumed available as one powered LV machine) so callers that have no live network still work.
 */
public final class PlanEnvironment {

    /** Work of one table/crafter craft when no crafter profile is given, in ticks. */
    public static final int DEFAULT_TABLE_TICKS = 40;

    /** Voltage of a GregTech LV machine. */
    public static final long DEFAULT_VOLTAGE = 32L;

    /** Duration assumed for a machine recipe without timing information. */
    public static final int DEFAULT_MACHINE_TICKS = 200;

    /** GregTech voltage tiers, from ULV to MAX. */
    private static final long[] VOLTAGES = new long[] { 8L, 32L, 128L, 512L, 2048L, 8192L, 32768L, 131072L, 524288L,
        2097152L, 8388608L, 33554432L, 134217728L, 536870912L, 2147483648L, 8589934592L };

    /** One machine block standing on the network. */
    public static final class MachineUnit {

        private final String machineType;
        private final long voltage;
        private final boolean powered;
        private final boolean busy;

        public MachineUnit(String machineType, long voltage, boolean powered, boolean busy) {
            if (machineType == null || machineType.trim()
                .isEmpty()) {
                throw new IllegalArgumentException("machine type");
            }
            this.machineType = machineType.trim();
            this.voltage = Math.max(1L, voltage);
            this.powered = powered;
            this.busy = busy;
        }

        public String getMachineType() {
            return machineType;
        }

        public long getVoltage() {
            return voltage;
        }

        public boolean isPowered() {
            return powered;
        }

        public boolean isBusy() {
            return busy;
        }
    }

    /** One calculation crafter core: speed of its tier, parallel lanes and queued work. */
    public static final class Crafter {

        private final int ticksPerCraft;
        private final int capacity;
        private final long busyCrafts;

        public Crafter(int ticksPerCraft, int capacity, long busyCrafts) {
            this.ticksPerCraft = Math.max(1, ticksPerCraft);
            this.capacity = Math.max(1, capacity);
            this.busyCrafts = Math.max(0L, busyCrafts);
        }

        public int getTicksPerCraft() {
            return ticksPerCraft;
        }

        public int getCapacity() {
            return capacity;
        }

        /** Work already queued on this crafter, in crafts. */
        public long getBusyCrafts() {
            return busyCrafts;
        }
    }

    /** Time and energy of one run of a machine recipe on the available machines. */
    public static final class MachineTiming {

        private final double ticksPerRun;
        private final double energyPerRun;
        private final int machines;

        private MachineTiming(double ticksPerRun, double energyPerRun, int machines) {
            this.ticksPerRun = ticksPerRun;
            this.energyPerRun = energyPerRun;
            this.machines = machines;
        }

        /** Average wall-clock ticks for one run using the available machines in parallel. */
        public double getTicksPerRun() {
            return ticksPerRun;
        }

        /** EU consumed by one run (including overclocking). */
        public double getEnergyPerRun() {
            return energyPerRun;
        }

        /** Number of powered machines that can run the recipe. */
        public int getMachines() {
            return machines;
        }
    }

    public static final PlanEnvironment DEFAULT = new PlanEnvironment(
        false,
        Collections.emptyMap(),
        Collections.<Crafter>emptyList(),
        DEFAULT_TABLE_TICKS);

    private final boolean restrictMachines;
    private final Map<String, List<MachineUnit>> machines;
    private final List<Crafter> crafters;
    private final int tableTicksPerCraft;

    private PlanEnvironment(boolean restrictMachines, Map<String, List<MachineUnit>> machines, List<Crafter> crafters,
        int tableTicksPerCraft) {
        this.restrictMachines = restrictMachines;
        Map<String, List<MachineUnit>> copy = new LinkedHashMap<String, List<MachineUnit>>();
        if (machines != null) {
            for (Map.Entry<String, List<MachineUnit>> entry : machines.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null
                    || entry.getValue()
                        .isEmpty()) {
                    continue;
                }
                copy.put(entry.getKey(), Collections.unmodifiableList(new ArrayList<MachineUnit>(entry.getValue())));
            }
        }
        this.machines = Collections.unmodifiableMap(copy);
        List<Crafter> crafterCopy = new ArrayList<Crafter>();
        if (crafters != null) {
            for (Crafter crafter : crafters) {
                if (crafter != null) {
                    crafterCopy.add(crafter);
                }
            }
        }
        this.crafters = Collections.unmodifiableList(crafterCopy);
        this.tableTicksPerCraft = Math.max(1, tableTicksPerCraft);
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Builder for tests and for the server snapshot. */
    public static final class Builder {

        private boolean restrictMachines;
        private final Map<String, List<MachineUnit>> machines = new LinkedHashMap<String, List<MachineUnit>>();
        private final List<Crafter> crafters = new ArrayList<Crafter>();
        private int tableTicksPerCraft = DEFAULT_TABLE_TICKS;

        private Builder() {}

        /** Only machine types added here exist; anything else is unavailable. */
        public Builder onlyGivenMachines() {
            restrictMachines = true;
            return this;
        }

        /** Explicitly no machine on the network. */
        public Builder noMachines() {
            restrictMachines = true;
            machines.clear();
            return this;
        }

        /** Adds {@code count} identical PCs of one machine type. */
        public Builder machine(String machineType, int count, long voltage, boolean powered) {
            return machine(machineType, count, voltage, powered, false);
        }

        /** Adds {@code count} machines, optionally already busy with another job. */
        public Builder machine(String machineType, int count, long voltage, boolean powered, boolean busy) {
            if (machineType == null || machineType.trim()
                .isEmpty() || count <= 0) {
                return this;
            }
            restrictMachines = true;
            String type = machineType.trim();
            List<MachineUnit> list = machines.get(type);
            if (list == null) {
                list = new ArrayList<MachineUnit>();
                machines.put(type, list);
            }
            for (int i = 0; i < count; i++) {
                list.add(new MachineUnit(type, voltage, powered, busy));
            }
            return this;
        }

        /** Adds one calculation crafter: ticks per craft, parallel lanes, queued crafts. */
        public Builder crafter(int ticksPerCraft, int capacity, long busyCrafts) {
            crafters.add(new Crafter(ticksPerCraft, capacity, busyCrafts));
            return this;
        }

        /** Speed of the table/crafter fallback when no crafter profile was added. */
        public Builder tableTicksPerCraft(int ticks) {
            this.tableTicksPerCraft = Math.max(1, ticks);
            return this;
        }

        public PlanEnvironment build() {
            Map<String, List<MachineUnit>> copy = new LinkedHashMap<String, List<MachineUnit>>();
            for (Map.Entry<String, List<MachineUnit>> entry : machines.entrySet()) {
                copy.put(entry.getKey(), new ArrayList<MachineUnit>(entry.getValue()));
            }
            return new PlanEnvironment(restrictMachines, copy, new ArrayList<Crafter>(crafters), tableTicksPerCraft);
        }
    }

    /** True when at least one machine (as far as the environment knows) can run the recipe. */
    public boolean canRunMachine(String machineType) {
        if (!restrictMachines) {
            return true;
        }
        if (machineType == null || machineType.isEmpty()) {
            return false;
        }
        if (TaughtRecipeNames.ANY_MACHINE.equals(machineType)) {
            for (List<MachineUnit> units : machines.values()) {
                for (MachineUnit unit : units) {
                    if (unit.powered) {
                        return true;
                    }
                }
            }
            return false;
        }
        List<MachineUnit> units = machines.get(machineType);
        if (units == null) {
            return false;
        }
        for (MachineUnit unit : units) {
            if (unit.powered) {
                return true;
            }
        }
        return false;
    }

    /** Highest voltage of a machine of this type that can work now, or 0 when there is none. */
    public long highestVoltage(String machineType) {
        if (!restrictMachines) {
            return Long.MAX_VALUE;
        }
        long highest = 0L;
        for (Map.Entry<String, List<MachineUnit>> entry : machines.entrySet()) {
            if (!TaughtRecipeNames.ANY_MACHINE.equals(machineType) && !entry.getKey()
                .equals(machineType)) {
                continue;
            }
            for (MachineUnit unit : entry.getValue()) {
                if (unit.powered && !unit.busy) {
                    highest = Math.max(highest, unit.voltage);
                }
            }
        }
        return highest;
    }

    /**
     * Time and energy of one recipe run on the machines available for {@code machineType}, or
     * null when no powered machine can reach the recipe voltage. Recipe duration is divided by
     * 2 and EU/t multiplied by 4 for each voltage tier overclock above the recipe's EU/t.
     */
    public MachineTiming machineTiming(String machineType, int durationTicks, long euPerTick) {
        if (machineType == null || machineType.isEmpty()) {
            return null;
        }
        List<MachineUnit> units;
        if (!restrictMachines) {
            // Nothing is known about the network: assume a machine that can run the recipe.
            long voltage = Math.max(DEFAULT_VOLTAGE, voltageFor(euPerTick));
            units = Collections.singletonList(new MachineUnit(machineType, voltage, true, false));
        } else if (TaughtRecipeNames.ANY_MACHINE.equals(machineType)) {
            units = new ArrayList<MachineUnit>();
            for (List<MachineUnit> list : machines.values()) {
                units.addAll(list);
            }
        } else {
            units = machines.get(machineType);
        }
        if (units == null || units.isEmpty()) {
            return null;
        }
        long duration = durationTicks > 0 ? durationTicks : DEFAULT_MACHINE_TICKS;
        long recipeEu = Math.max(0L, euPerTick);
        double totalRate = 0.0D;
        double euSum = 0.0D;
        int count = 0;
        for (MachineUnit unit : units) {
            if (!unit.powered || unit.busy) {
                continue;
            }
            long voltage = unit.voltage;
            if (recipeEu > 0L && voltage < recipeEu) {
                continue;
            }
            long runEu = recipeEu;
            long runTicks = duration;
            if (runEu > 0L) {
                while (runEu <= Long.MAX_VALUE / 4L && runEu * 4L <= voltage) {
                    runEu *= 4L;
                    runTicks = Math.max(1L, runTicks / 2L);
                }
            }
            totalRate += 1.0D / (double) runTicks;
            euSum += (double) runEu;
            count++;
        }
        if (count == 0 || totalRate <= 0.0D) {
            return null;
        }
        return new MachineTiming(1.0D / totalRate, euSum / totalRate, count);
    }

    /**
     * Ticks for {@code crafts} table recipes: total work over all crafters divided by their
     * combined throughput. Busy crafts already queued count as work before ours.
     */
    public double tableTicks(long crafts) {
        if (crafts <= 0L) {
            return 0.0D;
        }
        double throughput = 0.0D;
        double busyWork = 0.0D;
        if (crafters.isEmpty()) {
            throughput = 1.0D / (double) tableTicksPerCraft;
        } else {
            for (Crafter crafter : crafters) {
                throughput += (double) crafter.capacity / (double) crafter.ticksPerCraft;
                busyWork += (double) crafter.busyCrafts;
            }
        }
        if (throughput <= 0.0D) {
            return Double.MAX_VALUE / 4.0D;
        }
        return ((double) crafts + busyWork) / throughput;
    }

    public int getTableTicksPerCraft() {
        return tableTicksPerCraft;
    }

    public List<Crafter> getCrafters() {
        return crafters;
    }

    public List<MachineUnit> getMachineUnits(String machineType) {
        List<MachineUnit> units = machines.get(machineType);
        return units == null ? Collections.<MachineUnit>emptyList() : Collections.unmodifiableList(units);
    }

    /** GregTech voltage tier for a raw EU/t value (the smallest tier at least that large). */
    public static long voltageFor(long euPerTick) {
        long value = Math.max(1L, euPerTick);
        for (long voltage : VOLTAGES) {
            if (value <= voltage) {
                return voltage;
            }
        }
        return value;
    }

    /** Small name holder so the craft package does not depend on the processing package. */
    private static final class TaughtRecipeNames {

        static final String ANY_MACHINE = "*";
    }
}
