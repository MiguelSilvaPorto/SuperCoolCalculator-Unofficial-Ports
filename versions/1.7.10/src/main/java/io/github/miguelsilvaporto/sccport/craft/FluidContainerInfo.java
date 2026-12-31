package io.github.miguelsilvaporto.sccport.craft;

import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidContainerRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidContainerItem;

/** Fluid and empty container represented by one filled container template stack. */
final class FluidContainerInfo {

    private final FluidKey fluid;
    private final long amount;
    private final ItemStack emptyContainer;
    private final boolean recipeReturnsEmpty;

    private FluidContainerInfo(FluidKey fluid, long amount, ItemStack emptyContainer, boolean recipeReturnsEmpty) {
        this.fluid = fluid;
        this.amount = amount;
        this.emptyContainer = emptyContainer == null ? null : ToolLogic.copySingle(emptyContainer);
        this.recipeReturnsEmpty = recipeReturnsEmpty;
    }

    static FluidContainerInfo of(ItemStack template) {
        if (!ToolLogic.isValid(template)) {
            return null;
        }
        ItemStack probe = ToolLogic.copySingle(template);
        FluidKey fluid = null;
        long amount = 0L;
        ItemStack empty = null;

        FluidStack registered = null;
        if (registryReady()) {
            try {
                registered = FluidContainerRegistry.getFluidForFilledItem(probe);
            } catch (RuntimeException e) {
                registered = null;
            } catch (LinkageError e) {
                registered = null;
            }
        }
        if (ToolLogic.isValidFluid(registered)) {
            fluid = FluidKey.of(registered);
            amount = registered.amount;
            try {
                ItemStack drained = FluidContainerRegistry.drainFluidContainer(probe);
                if (ToolLogic.isValid(drained)) {
                    ItemStack candidateEmpty = ToolLogic.copySingle(drained);
                    // Registrations without an empty container use the bucket as a sentinel; reject
                    // it unless the registry can really fill it back into this container.
                    ItemStack refilled = FluidContainerRegistry.fillFluidContainer(registered, candidateEmpty);
                    if (ToolLogic.isValid(refilled) && refilled.getItem() == probe.getItem()
                        && refilled.getItemDamage() == probe.getItemDamage()) {
                        empty = candidateEmpty;
                    }
                }
            } catch (RuntimeException e) {
                empty = null;
            } catch (LinkageError e) {
                empty = null;
            }
        } else if (probe.getItem() instanceof IFluidContainerItem) {
            IFluidContainerItem container = (IFluidContainerItem) probe.getItem();
            FluidStack stack = container.getFluid(probe.copy());
            if (ToolLogic.isValidFluid(stack)) {
                fluid = FluidKey.of(stack);
                amount = stack.amount;
                ItemStack emptyProbe = ToolLogic.copySingle(probe);
                FluidStack drained = container.drain(emptyProbe, Integer.MAX_VALUE, true);
                if (drained != null && drained.amount > 0) {
                    FluidStack left = container.getFluid(emptyProbe);
                    if (left == null || left.amount <= 0) {
                        empty = ToolLogic.copySingle(emptyProbe);
                    }
                }
            }
        }

        if (fluid == null || amount <= 0L) {
            return null;
        }
        ItemStack remainder = ToolLogic.containerItem(probe);
        if (remainder != null && !ToolLogic.sameStack(empty, remainder)) {
            // A container callback may name a separate empty item (a cell returns Empty Cell,
            // a bucket returns Bucket) even when the fluid interface drains in place or cannot
            // change the item; that callback result is the real empty container.
            empty = remainder;
        }
        boolean returnsEmpty = empty != null && remainder != null && ToolLogic.sameStack(empty, remainder);
        return new FluidContainerInfo(fluid, amount, empty, returnsEmpty);
    }

    private static boolean registryReady() {
        try {
            return Blocks.water != null;
        } catch (RuntimeException e) {
            return false;
        } catch (LinkageError e) {
            return false;
        }
    }

    FluidKey getFluid() {
        return fluid;
    }

    long getAmount() {
        return amount;
    }

    ItemStack getEmptyContainer() {
        return emptyContainer == null ? null : emptyContainer.copy();
    }

    boolean recipeReturnsEmpty() {
        return recipeReturnsEmpty;
    }
}
