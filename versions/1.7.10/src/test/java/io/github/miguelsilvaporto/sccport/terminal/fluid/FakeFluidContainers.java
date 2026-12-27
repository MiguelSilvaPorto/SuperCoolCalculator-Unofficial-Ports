package io.github.miguelsilvaporto.sccport.terminal.fluid;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** In-memory FluidContainerAccess: fixed bucket/cell pairs and NBT tank items with a capacity. */
final class FakeFluidContainers implements FluidContainerAccess {

    private final List<FixedContainer> fixed = new ArrayList<FixedContainer>();
    private final List<TerminalFluidKey> tankFluids;
    private final Map<Item, Integer> capacities = new IdentityHashMap<Item, Integer>();
    boolean throwFixed;
    long lieFillDelta;
    long lieDrainDelta;
    boolean throwFill;
    boolean throwDrain;

    FakeFluidContainers(List<TerminalFluidKey> tankFluids) {
        this.tankFluids = tankFluids;
    }

    FakeFluidContainers addFixed(TerminalFluidKey key, long amount, ItemStack filled, ItemStack empty) {
        fixed.add(new FixedContainer(key, amount, filled, empty));
        return this;
    }

    FakeFluidContainers tank(Item item, int capacity) {
        capacities.put(item, Integer.valueOf(capacity));
        return this;
    }

    boolean isTank(Item item) {
        return capacities.containsKey(item);
    }

    int capacityOf(Item item) {
        Integer capacity = capacities.get(item);
        return capacity == null ? 0 : capacity.intValue();
    }

    /** Builds an empty tank stack (no fluid NBT). */
    ItemStack emptyTank(Item item, int count) {
        return new ItemStack(item, count);
    }

    /** Builds a tank stack already holding an amount of a key known to the container fixture. */
    ItemStack tankWith(Item item, TerminalFluidKey key, int amount, int count) {
        ItemStack stack = new ItemStack(item, count);
        stack.stackTagCompound = tankTag(tankFluids.indexOf(key), amount);
        return stack;
    }

    long fluidAmountIn(ItemStack stack) {
        ItemFluid fluid = fluidOf(stack);
        return fluid == null ? 0L : fluid.getAmount();
    }

    @Override
    public List<FixedContainer> fixedContainers(TerminalFluidKey fluid) {
        if (throwFixed) {
            throw new IllegalStateException("fixedContainers throws");
        }
        List<FixedContainer> result = new ArrayList<FixedContainer>();
        for (FixedContainer container : fixed) {
            if (container.getFluid()
                .equals(fluid)) {
                result.add(container);
            }
        }
        return result;
    }

    @Override
    public ItemFluid fluidOf(ItemStack stack) {
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return null;
        }
        Integer capacity = capacities.get(stack.getItem());
        if (capacity != null) {
            NBTTagCompound tag = stack.stackTagCompound;
            if (tag == null || !tag.hasKey("fid")) {
                return null;
            }
            int index = tag.getInteger("fid");
            int amount = tag.getInteger("amount");
            if (index < 0 || index >= tankFluids.size() || amount <= 0) {
                return null;
            }
            return new ItemFluid(tankFluids.get(index), amount);
        }
        ItemKey unit = unitKey(stack);
        for (FixedContainer container : fixed) {
            ItemKey filled = ItemKey.of(container.getFilled());
            if (filled != null && filled.equals(unit)) {
                return new ItemFluid(container.getFluid(), container.getAmount());
            }
        }
        return null;
    }

    @Override
    public boolean isFluidContainer(ItemStack stack) {
        ItemStack unit = unit(stack);
        if (unit == null) {
            return false;
        }
        if (capacities.containsKey(unit.getItem())) {
            return true;
        }
        ItemKey key = unitKey(unit);
        for (FixedContainer container : fixed) {
            ItemKey empty = ItemKey.of(container.getEmpty());
            ItemKey filled = ItemKey.of(container.getFilled());
            if ((empty != null && empty.equals(key)) || (filled != null && filled.equals(key))) {
                return true;
            }
        }
        return false;
    }

    @Override
    public FillResult fill(ItemStack stack, TerminalFluidKey fluid, long maxAmount, boolean simulate) {
        if (throwFill) {
            throw new IllegalStateException("fill throws");
        }
        ItemStack unit = unit(stack);
        if (unit == null || fluid == null || maxAmount <= 0L) {
            return new FillResult(0L, unit);
        }
        Integer capacity = capacities.get(unit.getItem());
        if (capacity != null) {
            ItemFluid current = fluidOf(unit);
            if (current != null && !current.getKey()
                .equals(fluid)) {
                return new FillResult(0L, unit);
            }
            int have = current == null ? 0 : (int) current.getAmount();
            int space = capacity.intValue() - have;
            int request = (int) Math.min(Math.min(maxAmount, space), Integer.MAX_VALUE);
            if (request <= 0) {
                return new FillResult(0L, unit);
            }
            int index = tankFluids.indexOf(fluid);
            if (index < 0) {
                return new FillResult(0L, unit);
            }
            ItemStack result = unit.copy();
            result.stackTagCompound = tankTag(index, have + request);
            long moved = request;
            if (!simulate && lieFillDelta != 0L) {
                moved += lieFillDelta;
            }
            return new FillResult(Math.max(0L, moved), result);
        }
        ItemKey unitKey = unitKey(unit);
        for (FixedContainer container : fixed) {
            if (!container.getFluid()
                .equals(fluid)) {
                continue;
            }
            ItemKey empty = ItemKey.of(container.getEmpty());
            if (empty != null && empty.equals(unitKey) && maxAmount >= container.getAmount()) {
                long moved = container.getAmount();
                if (!simulate && lieFillDelta != 0L) {
                    moved += lieFillDelta;
                }
                return new FillResult(Math.max(0L, moved), container.getFilled());
            }
        }
        return new FillResult(0L, unit);
    }

    @Override
    public DrainResult drain(ItemStack stack, long maxAmount, boolean simulate) {
        if (throwDrain) {
            throw new IllegalStateException("drain throws");
        }
        ItemStack unit = unit(stack);
        if (unit == null || maxAmount <= 0L) {
            return new DrainResult(0L, null, unit);
        }
        Integer capacity = capacities.get(unit.getItem());
        if (capacity != null) {
            ItemFluid current = fluidOf(unit);
            if (current == null) {
                return new DrainResult(0L, null, unit);
            }
            int move = (int) Math.min(Math.min(current.getAmount(), maxAmount), Integer.MAX_VALUE);
            if (move <= 0) {
                return new DrainResult(0L, null, unit);
            }
            ItemStack result = unit.copy();
            int left = (int) current.getAmount() - move;
            result.stackTagCompound = left <= 0 ? null : tankTag(tankFluids.indexOf(current.getKey()), left);
            long moved = move;
            if (!simulate && lieDrainDelta != 0L) {
                moved += lieDrainDelta;
            }
            return new DrainResult(Math.max(0L, moved), current.getKey(), result);
        }
        ItemKey unitKey = unitKey(unit);
        for (FixedContainer container : fixed) {
            ItemKey filled = ItemKey.of(container.getFilled());
            if (filled == null || !filled.equals(unitKey)) {
                continue;
            }
            if (maxAmount < container.getAmount()) {
                return new DrainResult(0L, null, unit);
            }
            long moved = container.getAmount();
            if (!simulate && lieDrainDelta != 0L) {
                moved += lieDrainDelta;
            }
            return new DrainResult(Math.max(0L, moved), container.getFluid(), container.getEmpty());
        }
        return new DrainResult(0L, null, unit);
    }

    private static NBTTagCompound tankTag(int index, int amount) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("fid", index);
        tag.setInteger("amount", amount);
        return tag;
    }

    private static ItemStack unit(ItemStack stack) {
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return null;
        }
        ItemStack copy = stack.copy();
        copy.stackSize = 1;
        return copy;
    }

    private static ItemKey unitKey(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return null;
        }
        ItemStack unit = stack.copy();
        unit.stackSize = 1;
        return ItemKey.of(unit);
    }
}
