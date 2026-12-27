package io.github.miguelsilvaporto.sccport.terminal.fluid;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidContainerRegistry;
import net.minecraftforge.fluids.FluidContainerRegistry.FluidContainerData;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidContainerItem;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** The real 1.7.10 container lookup: FluidContainerRegistry first, IFluidContainerItem as well. */
public final class ForgeFluidContainerAccess implements FluidContainerAccess {

    public static final ForgeFluidContainerAccess INSTANCE = new ForgeFluidContainerAccess();

    private ForgeFluidContainerAccess() {}

    @Override
    public List<FixedContainer> fixedContainers(TerminalFluidKey fluid) {
        List<FixedContainer> result = new ArrayList<FixedContainer>();
        if (fluid == null) {
            return result;
        }
        try {
            FluidContainerData[] all = FluidContainerRegistry.getRegisteredFluidContainerData();
            if (all == null) {
                return result;
            }
            List<FixedContainer> buckets = new ArrayList<FixedContainer>();
            List<FixedContainer> others = new ArrayList<FixedContainer>();
            for (FluidContainerData data : all) {
                FixedContainer candidate = fixedOf(data, fluid);
                if (candidate == null) {
                    continue;
                }
                if (data.emptyContainer.getItem() == FluidContainerRegistry.EMPTY_BUCKET.getItem()) {
                    buckets.add(candidate);
                } else {
                    others.add(candidate);
                }
            }
            // Vanilla bucket first, so water and lava keep using their buckets when a bottle or
            // another container is registered for the same fluid.
            result.addAll(buckets);
            result.addAll(others);
        } catch (RuntimeException e) {
            return result;
        } catch (LinkageError e) {
            return result;
        }
        return result;
    }

    private static FixedContainer fixedOf(FluidContainerData data, TerminalFluidKey fluid) {
        try {
            if (data == null || data.fluid == null || data.filledContainer == null || data.emptyContainer == null) {
                return null;
            }
            if (!fluid.matches(data.fluid)) {
                return null;
            }
            if (data.filledContainer.getItem() == null || data.emptyContainer.getItem() == null) {
                return null;
            }
            if (data.fluid.amount <= 0) {
                return null;
            }
            // A two-argument registration has no real empty container; reject anything that does
            // not round-trip back to the same filled item.
            ItemStack filledAgain = FluidContainerRegistry
                .fillFluidContainer(data.fluid.copy(), data.emptyContainer.copy());
            if (filledAgain == null || !sameItem(ItemKey.of(data.filledContainer), filledAgain)) {
                return null;
            }
            FluidStack fluidInItem = FluidContainerRegistry.getFluidForFilledItem(data.filledContainer.copy());
            if (fluidInItem == null || !fluid.matches(fluidInItem)) {
                return null;
            }
            ItemStack filled = data.filledContainer.copy();
            filled.stackSize = 1;
            ItemStack empty = data.emptyContainer.copy();
            empty.stackSize = 1;
            return new FixedContainer(fluid, data.fluid.amount, filled, empty);
        } catch (RuntimeException e) {
            return null;
        } catch (LinkageError e) {
            return null;
        }
    }

    private static boolean sameItem(ItemKey expected, ItemStack actual) {
        if (expected == null) {
            return false;
        }
        ItemKey key = ItemKey.of(actual);
        return expected.equals(key);
    }

    @Override
    public ItemFluid fluidOf(ItemStack stack) {
        ItemStack unit = unit(stack);
        if (unit == null) {
            return null;
        }
        try {
            if (unit.getItem() instanceof IFluidContainerItem) {
                FluidStack content = ((IFluidContainerItem) unit.getItem()).getFluid(unit);
                if (content != null && content.getFluid() != null && content.amount > 0) {
                    return new ItemFluid(TerminalFluidKey.of(content), content.amount);
                }
            }
            FluidStack registered = FluidContainerRegistry.getFluidForFilledItem(unit);
            if (registered != null && registered.getFluid() != null && registered.amount > 0) {
                return new ItemFluid(TerminalFluidKey.of(registered), registered.amount);
            }
        } catch (RuntimeException e) {
            return null;
        } catch (LinkageError e) {
            return null;
        }
        return null;
    }

    @Override
    public boolean isFluidContainer(ItemStack stack) {
        ItemStack unit = unit(stack);
        if (unit == null) {
            return false;
        }
        try {
            if (unit.getItem() instanceof IFluidContainerItem) {
                return true;
            }
            return FluidContainerRegistry.isContainer(unit);
        } catch (RuntimeException e) {
            return false;
        } catch (LinkageError e) {
            return false;
        }
    }

    @Override
    public FillResult fill(ItemStack stack, TerminalFluidKey fluid, long maxAmount, boolean simulate) {
        ItemStack unit = unit(stack);
        if (unit == null || fluid == null || maxAmount <= 0L) {
            return new FillResult(0L, unit);
        }
        try {
            if (unit.getItem() instanceof IFluidContainerItem) {
                return fillItem(unit, fluid, maxAmount);
            }
            List<FixedContainer> fixed = fixedContainers(fluid);
            ItemKey unitKey = ItemKey.of(unit);
            if (unitKey == null) {
                return new FillResult(0L, unit);
            }
            for (FixedContainer container : fixed) {
                ItemKey emptyKey = ItemKey.of(container.getEmpty());
                if (emptyKey == null || !emptyKey.equals(unitKey)) {
                    continue;
                }
                if (maxAmount < container.getAmount()) {
                    return new FillResult(0L, unit);
                }
                return new FillResult(container.getAmount(), container.getFilled());
            }
        } catch (RuntimeException e) {
            return new FillResult(0L, unit);
        } catch (LinkageError e) {
            return new FillResult(0L, unit);
        }
        return new FillResult(0L, unit);
    }

    private static FillResult fillItem(ItemStack unit, TerminalFluidKey fluid, long maxAmount) {
        IFluidContainerItem item = (IFluidContainerItem) unit.getItem();
        try {
            ItemFluid before = itemFluid(item, unit);
            if (before != null && !before.getKey()
                .equals(fluid)) {
                return new FillResult(0L, unit);
            }
            int capacity = item.getCapacity(unit);
            long existing = before == null ? 0L : before.getAmount();
            long space = Math.max(0L, (long) capacity - existing);
            long request = Math.min(maxAmount, space);
            if (request <= 0L) {
                return new FillResult(0L, unit);
            }
            request = Math.min(request, Integer.MAX_VALUE);
            ItemStack work = unit.copy();
            work.stackSize = 1;
            FluidStack offered = fluid.getFluid() == null ? null : createStack(fluid, (int) request);
            if (offered == null) {
                return new FillResult(0L, unit);
            }
            item.fill(work, offered, true);
            ItemFluid after = itemFluid(item, work);
            long moved = movedFill(before, after, fluid);
            if (moved <= 0L) {
                return new FillResult(0L, unit);
            }
            moved = Math.min(moved, request);
            // Work is always a copy; the caller replaces the item only after all storage steps
            // succeeded, so a failed step cannot leave the item half-changed. Simulation and real
            // execution therefore observe the same item behavior.
            return new FillResult(moved, work);
        } catch (RuntimeException e) {
            return new FillResult(0L, unit);
        } catch (LinkageError e) {
            return new FillResult(0L, unit);
        }
    }

    @Override
    public DrainResult drain(ItemStack stack, long maxAmount, boolean simulate) {
        ItemStack unit = unit(stack);
        if (unit == null || maxAmount <= 0L) {
            return new DrainResult(0L, null, unit);
        }
        try {
            if (unit.getItem() instanceof IFluidContainerItem) {
                return drainItem(unit, maxAmount);
            }
            FluidStack before = FluidContainerRegistry.getFluidForFilledItem(unit);
            if (before == null || before.getFluid() == null || before.amount <= 0) {
                return new DrainResult(0L, null, unit);
            }
            TerminalFluidKey key = TerminalFluidKey.of(before);
            if (key == null || maxAmount < before.amount) {
                return new DrainResult(0L, null, unit);
            }
            ItemStack empty = FluidContainerRegistry.drainFluidContainer(unit.copy());
            if (empty == null || empty.getItem() == null) {
                return new DrainResult(0L, null, unit);
            }
            empty.stackSize = 1;
            // The legacy registry cannot carry NBT variants and may return a null-container
            // sentinel; require that filling the empty container gives the same filled item back.
            ItemStack refilled = FluidContainerRegistry.fillFluidContainer(before.copy(), empty.copy());
            if (refilled == null || !sameItem(ItemKey.of(unit), refilled)) {
                return new DrainResult(0L, null, unit);
            }
            return new DrainResult(before.amount, key, empty);
        } catch (RuntimeException e) {
            return new DrainResult(0L, null, unit);
        } catch (LinkageError e) {
            return new DrainResult(0L, null, unit);
        }
    }

    private static DrainResult drainItem(ItemStack unit, long maxAmount) {
        IFluidContainerItem item = (IFluidContainerItem) unit.getItem();
        try {
            ItemFluid before = itemFluid(item, unit);
            if (before == null || before.getAmount() <= 0L) {
                return new DrainResult(0L, null, unit);
            }
            long request = Math.min(before.getAmount(), maxAmount);
            request = Math.min(request, Integer.MAX_VALUE);
            if (request <= 0L) {
                return new DrainResult(0L, null, unit);
            }
            ItemStack work = unit.copy();
            work.stackSize = 1;
            item.drain(work, (int) request, true);
            ItemFluid after = itemFluid(item, work);
            long moved = movedDrain(before, after);
            if (moved <= 0L) {
                return new DrainResult(0L, null, unit);
            }
            return new DrainResult(Math.min(moved, request), before.getKey(), work);
        } catch (RuntimeException e) {
            return new DrainResult(0L, null, unit);
        } catch (LinkageError e) {
            return new DrainResult(0L, null, unit);
        }
    }

    private static FluidStack createStack(TerminalFluidKey key, int amount) {
        try {
            return new FluidStack(key.getFluid(), amount, key.getTag());
        } catch (RuntimeException e) {
            return null;
        } catch (LinkageError e) {
            return null;
        }
    }

    private static ItemFluid itemFluid(IFluidContainerItem item, ItemStack stack) {
        FluidStack content = item.getFluid(stack);
        if (content == null || content.getFluid() == null || content.amount <= 0) {
            return null;
        }
        return new ItemFluid(TerminalFluidKey.of(content), content.amount);
    }

    private static long movedFill(ItemFluid before, ItemFluid after, TerminalFluidKey fluid) {
        if (after == null || !after.getKey()
            .equals(fluid)) {
            return 0L;
        }
        long beforeAmount = before == null ? 0L : before.getAmount();
        return Math.max(0L, after.getAmount() - beforeAmount);
    }

    private static long movedDrain(ItemFluid before, ItemFluid after) {
        if (before == null) {
            return 0L;
        }
        if (after == null) {
            return before.getAmount();
        }
        if (!before.getKey()
            .equals(after.getKey())) {
            return 0L;
        }
        return Math.max(0L, before.getAmount() - after.getAmount());
    }

    private static ItemStack unit(ItemStack stack) {
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return null;
        }
        ItemStack copy = stack.copy();
        copy.stackSize = 1;
        return copy;
    }
}
