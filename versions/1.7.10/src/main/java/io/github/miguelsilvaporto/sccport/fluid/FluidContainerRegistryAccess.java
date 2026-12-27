package io.github.miguelsilvaporto.sccport.fluid;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidContainerRegistry;
import net.minecraftforge.fluids.FluidStack;

/** Thin seam around Forge 1.7.10's legacy {@link FluidContainerRegistry}. */
interface FluidContainerRegistryAccess {

    boolean isEmptyContainer(ItemStack stack);

    int getContainerCapacity(FluidStack fluid, ItemStack container);

    ItemStack fillFluidContainer(FluidStack fluid, ItemStack container);

    ItemStack drainFluidContainer(ItemStack container);

    FluidStack getFluidForFilledItem(ItemStack container);
}

final class ForgeFluidContainerRegistry implements FluidContainerRegistryAccess {

    static final ForgeFluidContainerRegistry INSTANCE = new ForgeFluidContainerRegistry();

    private ForgeFluidContainerRegistry() {}

    @Override
    public boolean isEmptyContainer(ItemStack stack) {
        return FluidContainerRegistry.isEmptyContainer(stack);
    }

    @Override
    public int getContainerCapacity(FluidStack fluid, ItemStack container) {
        return FluidContainerRegistry.getContainerCapacity(fluid, container);
    }

    @Override
    public ItemStack fillFluidContainer(FluidStack fluid, ItemStack container) {
        return FluidContainerRegistry.fillFluidContainer(fluid, container);
    }

    @Override
    public ItemStack drainFluidContainer(ItemStack container) {
        return FluidContainerRegistry.drainFluidContainer(container);
    }

    @Override
    public FluidStack getFluidForFilledItem(ItemStack container) {
        return FluidContainerRegistry.getFluidForFilledItem(container);
    }
}
