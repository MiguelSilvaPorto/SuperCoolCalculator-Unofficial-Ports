/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Compact, world-free machine recipe model for the pack readers. One object represents one
 * original recipe even when it has several guaranteed outputs; output targets are lightweight
 * views over this model and never copies of its inputs or alternatives.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.LinkedHashSet;
import java.util.Set;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Compact immutable machine recipe model shared by every output target of the recipe. */
public final class MachineRecipe {

    /** One item input slot, optionally accepting several alternative item stacks with own counts. */
    public static final class ItemInput {

        private final ItemKey[] items;
        private final int[] counts;
        private final boolean tool;
        private final int slot;

        public ItemInput(ItemKey[] items, int[] counts, boolean tool, int slot) {
            if (items == null || items.length == 0 || counts == null || counts.length != items.length) {
                throw new IllegalArgumentException("item input choices");
            }
            this.items = items;
            this.counts = counts;
            this.tool = tool;
            this.slot = slot;
        }

        public int choiceCount() {
            return items.length;
        }

        public ItemKey item(int choice) {
            return items[choice];
        }

        public int count(int choice) {
            return counts[choice];
        }

        public ItemKey[] items() {
            return items.clone();
        }

        public int[] counts() {
            return counts.clone();
        }

        public boolean tool() {
            return tool;
        }

        /** Input slot of machines that distinguish slots, or -1 when any input slot works. */
        public int slot() {
            return slot;
        }

        public boolean alternatives() {
            return items.length > 1;
        }
    }

    /** One fluid input slot, optionally accepting several alternative fluids with own amounts. */
    public static final class FluidInput {

        private final FluidKey[] fluids;
        private final int[] amounts;
        private final int slot;

        public FluidInput(FluidKey[] fluids, int[] amounts, int slot) {
            if (fluids == null || fluids.length == 0 || amounts == null || amounts.length != fluids.length) {
                throw new IllegalArgumentException("fluid input choices");
            }
            this.fluids = fluids;
            this.amounts = amounts;
            this.slot = slot;
        }

        public int choiceCount() {
            return fluids.length;
        }

        public FluidKey fluid(int choice) {
            return fluids[choice];
        }

        public int amount(int choice) {
            return amounts[choice];
        }

        public FluidKey[] fluids() {
            return fluids.clone();
        }

        public int[] amounts() {
            return amounts.clone();
        }

        public int slot() {
            return slot;
        }

        public boolean alternatives() {
            return fluids.length > 1;
        }
    }

    /** One item output with its chance in ten-thousandths (10000 = guaranteed). */
    public static final class ItemOutput {

        private final ItemKey item;
        private final int count;
        private final int chance;

        public ItemOutput(ItemKey item, int count, int chance) {
            if (item == null || count <= 0 || chance <= 0 || chance > 10000) {
                throw new IllegalArgumentException("item output");
            }
            this.item = item;
            this.count = count;
            this.chance = chance;
        }

        public ItemKey item() {
            return item;
        }

        public int count() {
            return count;
        }

        public int chance() {
            return chance;
        }

        public boolean guaranteed() {
            return chance >= 10000;
        }
    }

    /** One fluid output with its chance in ten-thousandths (10000 = guaranteed). */
    public static final class FluidOutput {

        private final FluidKey fluid;
        private final int amount;
        private final int chance;

        public FluidOutput(FluidKey fluid, int amount, int chance) {
            if (fluid == null || amount <= 0 || chance <= 0 || chance > 10000) {
                throw new IllegalArgumentException("fluid output");
            }
            this.fluid = fluid;
            this.amount = amount;
            this.chance = chance;
        }

        public FluidKey fluid() {
            return fluid;
        }

        public int amount() {
            return amount;
        }

        public int chance() {
            return chance;
        }

        public boolean guaranteed() {
            return chance >= 10000;
        }
    }

    private static final ItemInput[] NO_ITEM_INPUTS = new ItemInput[0];
    private static final FluidInput[] NO_FLUID_INPUTS = new FluidInput[0];
    private static final ItemOutput[] NO_ITEM_OUTPUTS = new ItemOutput[0];
    private static final FluidOutput[] NO_FLUID_OUTPUTS = new FluidOutput[0];

    private final String machineType;
    private final String mapName;
    private final int ordinal;
    private final ItemInput[] itemInputs;
    private final FluidInput[] fluidInputs;
    private final ItemOutput[] itemOutputs;
    private final FluidOutput[] fluidOutputs;
    private final boolean hidden;
    private final int duration;
    private final int euT;
    private final int specialValue;
    private final ItemKey specialItem;

    public MachineRecipe(String machineType, String mapName, int ordinal, ItemInput[] itemInputs,
        FluidInput[] fluidInputs, ItemOutput[] itemOutputs, FluidOutput[] fluidOutputs, boolean hidden, int duration,
        int euT, int specialValue) {
        this(
            machineType,
            mapName,
            ordinal,
            itemInputs,
            fluidInputs,
            itemOutputs,
            fluidOutputs,
            hidden,
            duration,
            euT,
            specialValue,
            null);
    }

    public MachineRecipe(String machineType, String mapName, int ordinal, ItemInput[] itemInputs,
        FluidInput[] fluidInputs, ItemOutput[] itemOutputs, FluidOutput[] fluidOutputs, boolean hidden, int duration,
        int euT, int specialValue, ItemKey specialItem) {
        if (machineType == null || machineType.isEmpty()) {
            throw new IllegalArgumentException("machine type");
        }
        this.machineType = machineType;
        this.mapName = mapName == null ? "" : mapName;
        this.ordinal = ordinal;
        this.itemInputs = itemInputs == null || itemInputs.length == 0 ? NO_ITEM_INPUTS : itemInputs;
        this.fluidInputs = fluidInputs == null || fluidInputs.length == 0 ? NO_FLUID_INPUTS : fluidInputs;
        this.itemOutputs = itemOutputs == null || itemOutputs.length == 0 ? NO_ITEM_OUTPUTS : itemOutputs;
        this.fluidOutputs = fluidOutputs == null || fluidOutputs.length == 0 ? NO_FLUID_OUTPUTS : fluidOutputs;
        this.hidden = hidden;
        this.duration = duration;
        this.euT = euT;
        this.specialValue = specialValue;
        this.specialItem = specialItem;
    }

    public String machineType() {
        return machineType;
    }

    public String mapName() {
        return mapName;
    }

    /** Position in the source list; identifies a view without keeping a string per recipe. */
    public int ordinal() {
        return ordinal;
    }

    public ItemInput[] itemInputs() {
        return itemInputs.clone();
    }

    public int itemInputCount() {
        return itemInputs.length;
    }

    public ItemInput itemInput(int index) {
        return itemInputs[index];
    }

    public FluidInput[] fluidInputs() {
        return fluidInputs.clone();
    }

    public int fluidInputCount() {
        return fluidInputs.length;
    }

    public FluidInput fluidInput(int index) {
        return fluidInputs[index];
    }

    public ItemOutput[] itemOutputs() {
        return itemOutputs.clone();
    }

    public int itemOutputCount() {
        return itemOutputs.length;
    }

    public ItemOutput itemOutput(int index) {
        return itemOutputs[index];
    }

    public FluidOutput[] fluidOutputs() {
        return fluidOutputs.clone();
    }

    public int fluidOutputCount() {
        return fluidOutputs.length;
    }

    public FluidOutput fluidOutput(int index) {
        return fluidOutputs[index];
    }

    public boolean hidden() {
        return hidden;
    }

    public int duration() {
        return duration;
    }

    public int euT() {
        return euT;
    }

    public int specialValue() {
        return specialValue;
    }

    /** Item the machine's special slot must hold (mould, lens, data item), or null. */
    public ItemKey specialItem() {
        return specialItem;
    }

    /** Distinct item keys of guaranteed outputs; each one is a planner target. */
    public Set<ItemKey> guaranteedItemOutputs() {
        Set<ItemKey> result = new LinkedHashSet<ItemKey>();
        for (ItemOutput output : itemOutputs) {
            if (output.guaranteed()) {
                result.add(output.item());
            }
        }
        return result;
    }

    /** Guaranteed amount of one item target, summing repeated output slots of the same item. */
    public int guaranteedOutputCount(ItemKey key) {
        if (key == null) {
            return 0;
        }
        long total = 0L;
        for (ItemOutput output : itemOutputs) {
            if (output.guaranteed() && key.equals(output.item())) {
                total += output.count();
            }
        }
        return total <= 0L ? 0 : total > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) total;
    }

    public boolean hasGuaranteedItemOutput() {
        for (ItemOutput output : itemOutputs) {
            if (output.guaranteed()) {
                return true;
            }
        }
        return false;
    }

    public boolean hasAnyFluidOutput() {
        return fluidOutputs.length > 0;
    }

    public boolean hasGuaranteedFluidOutput() {
        for (FluidOutput output : fluidOutputs) {
            if (output.guaranteed()) {
                return true;
            }
        }
        return false;
    }

    public boolean hasChanceItemOutput() {
        for (ItemOutput output : itemOutputs) {
            if (!output.guaranteed()) {
                return true;
            }
        }
        return false;
    }

    public boolean hasChanceFluidOutput() {
        for (FluidOutput output : fluidOutputs) {
            if (!output.guaranteed()) {
                return true;
            }
        }
        return false;
    }

    /** True when at least one item or fluid input slot has more than one alternative. */
    public boolean hasAlternatives() {
        for (ItemInput input : itemInputs) {
            if (input.alternatives()) {
                return true;
            }
        }
        for (FluidInput input : fluidInputs) {
            if (input.alternatives()) {
                return true;
            }
        }
        return false;
    }

    /** Number of concrete input variants generated for this model (capped by caller when materializing). */
    public long variantCount() {
        long count = 1L;
        for (ItemInput input : itemInputs) {
            count = safeMultiply(count, input.choiceCount());
        }
        for (FluidInput input : fluidInputs) {
            count = safeMultiply(count, input.choiceCount());
        }
        return count;
    }

    private static long safeMultiply(long left, long right) {
        if (left <= 0L || right <= 0L) {
            return 1L;
        }
        if (left > Long.MAX_VALUE / right) {
            return Long.MAX_VALUE;
        }
        return left * right;
    }
}
