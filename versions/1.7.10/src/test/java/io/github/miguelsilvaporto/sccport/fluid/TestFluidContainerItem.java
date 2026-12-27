package io.github.miguelsilvaporto.sccport.fluid;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidContainerItem;

/** Test fluid container items: partial-capacity tank items, with optional lies/throwing. */
final class TestFluidContainerItem extends Item implements IFluidContainerItem {

    final Fluid fluid;
    final int capacity;
    final boolean returnsEmpty;
    boolean lieFillReturn;
    boolean lieDrainReturn;
    boolean throwOnFill;
    boolean throwOnDrain;
    long extraOnFill;
    long extraOnDrain;
    boolean mutateOnSimulate;
    int fillCalls;
    int drainCalls;
    int simulateFillCalls;
    int simulateDrainCalls;

    TestFluidContainerItem(Fluid fluid, int capacity, boolean returnsEmpty) {
        this.fluid = fluid;
        this.capacity = capacity;
        this.returnsEmpty = returnsEmpty;
        setMaxStackSize(1);
    }

    @Override
    public FluidStack getFluid(ItemStack container) {
        if (container == null || container.stackTagCompound == null
            || !container.stackTagCompound.hasKey("fluidAmount")) {
            return null;
        }
        int amount = container.stackTagCompound.getInteger("fluidAmount");
        if (amount <= 0) {
            return null;
        }
        NBTTagCompound tag = container.stackTagCompound.hasKey("fluidTag")
            ? (NBTTagCompound) container.stackTagCompound.getCompoundTag("fluidTag")
                .copy()
            : null;
        return TestFluids.stack(fluid, amount, tag);
    }

    @Override
    public int getCapacity(ItemStack container) {
        return capacity;
    }

    @Override
    public int fill(ItemStack container, FluidStack resource, boolean doFill) {
        fillCalls++;
        if (doFill) {
            simulateFillCalls++;
        }
        if (throwOnFill) {
            throw new IllegalStateException("item fill failure");
        }
        if (resource == null || resource.getFluid() != fluid || resource.amount <= 0) {
            return 0;
        }
        FluidStack current = getFluid(container);
        if (current != null && !current.isFluidEqual(resource)) {
            return 0;
        }
        int currentAmount = current == null ? 0 : current.amount;
        int normal = Math.min(resource.amount, capacity - currentAmount);
        long add = normal;
        if (doFill && extraOnFill > 0L) {
            add = Math.min(capacity - currentAmount, normal + extraOnFill);
        }
        if (doFill && add > 0) {
            NBTTagCompound tag = container.stackTagCompound == null ? new NBTTagCompound()
                : (NBTTagCompound) container.stackTagCompound.copy();
            tag.setInteger("fluidAmount", (int) (currentAmount + add));
            if (resource.tag != null) {
                tag.setTag("fluidTag", resource.tag.copy());
            } else {
                tag.removeTag("fluidTag");
            }
            container.stackTagCompound = tag;
        }
        if (lieFillReturn && !doFill) {
            return resource.amount;
        }
        if (lieFillReturn) {
            return resource.amount;
        }
        return (int) add;
    }

    @Override
    public FluidStack drain(ItemStack container, int maxDrain, boolean doDrain) {
        drainCalls++;
        if (doDrain) {
            simulateDrainCalls++;
        }
        if (throwOnDrain) {
            throw new IllegalStateException("item drain failure");
        }
        FluidStack current = getFluid(container);
        if (current == null || maxDrain <= 0) {
            return null;
        }
        int normal = Math.min(maxDrain, current.amount);
        int take = normal;
        if (doDrain && extraOnDrain > 0L) {
            take = (int) Math.min(current.amount, normal + extraOnDrain);
        }
        if (doDrain && take > 0) {
            int left = current.amount - take;
            if (left <= 0) {
                container.stackTagCompound = null;
            } else {
                NBTTagCompound tag = (NBTTagCompound) container.stackTagCompound.copy();
                tag.setInteger("fluidAmount", left);
                container.stackTagCompound = tag;
            }
        }
        FluidStack result = TestFluids.stack(fluid, take, current.tag);
        if (lieDrainReturn && doDrain) {
            result.amount = maxDrain;
        }
        return result;
    }

    @Override
    public boolean hasContainerItem(ItemStack stack) {
        return returnsEmpty;
    }

    @Override
    public ItemStack getContainerItem(ItemStack stack) {
        return returnsEmpty ? new ItemStack(this, 1) : null;
    }

    static ItemStack filled(TestFluidContainerItem item, FluidKey key, int amount) {
        ItemStack stack = new ItemStack(item, 1);
        stack.stackTagCompound = new NBTTagCompound();
        stack.stackTagCompound.setInteger("fluidAmount", amount);
        if (key != null && key.getTag() != null) {
            stack.stackTagCompound.setTag("fluidTag", key.getTag());
        }
        return stack;
    }
}
