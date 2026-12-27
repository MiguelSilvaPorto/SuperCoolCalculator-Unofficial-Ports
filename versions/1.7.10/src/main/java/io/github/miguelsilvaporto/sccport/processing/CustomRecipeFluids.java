/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Resolves the fluid shown by an item stack for the custom-recipe editor (report 276).
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidContainerRegistry;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidContainerItem;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;

/** One place that turns buckets, fluid tanks and GregTech fluid display stacks into a fluid. */
public final class CustomRecipeFluids {

    /** Amount shown by a GregTech fluid display without an explicit amount tag. */
    public static final int DEFAULT_DISPLAY_AMOUNT = 1000;

    private CustomRecipeFluids() {}

    /** A split of recipe display stacks into ordinary items and their represented fluids. */
    public static final class Split {

        public final List<ItemStack> items;
        public final List<FluidStack> fluids;

        Split(List<ItemStack> items, List<FluidStack> fluids) {
            this.items = items;
            this.fluids = fluids;
        }
    }

    /** Returns the fluid represented by {@code stack}, or null when it is just an item. */
    public static FluidStack resolve(ItemStack stack) {
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return null;
        }
        ItemStack single = stack.copy();
        single.stackSize = 1;

        if (registryReady()) {
            try {
                FluidStack registered = FluidContainerRegistry.getFluidForFilledItem(single.copy());
                if (isValid(registered)) {
                    return copyFluid(registered);
                }
            } catch (Throwable ignored) {
                // half-loaded fluid registry in unit tests or early loading
            }
        }

        if (single.getItem() instanceof IFluidContainerItem) {
            try {
                FluidStack contained = ((IFluidContainerItem) single.getItem()).getFluid(single.copy());
                if (isValid(contained)) {
                    return copyFluid(contained);
                }
            } catch (Throwable ignored) {
                // a broken container item is just an item
            }
        }

        if (isFluidDisplay(single)) {
            return resolveDisplay(single);
        }
        return null;
    }

    /**
     * Splits the icons that stand for a fluid away from the items. A bucket, cell or tank stays an item: a
     * recipe that shows it needs it itself.
     */
    public static Split split(List<ItemStack> stacks) {
        List<ItemStack> items = new ArrayList<ItemStack>();
        List<FluidStack> fluids = new ArrayList<FluidStack>();
        if (stacks != null) {
            for (ItemStack stack : stacks) {
                if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
                    continue;
                }
                FluidStack fluid = isFluidDisplay(stack) ? resolveDisplay(stack) : null;
                if (isValid(fluid)) {
                    fluids.add(copyFluid(fluid));
                } else {
                    items.add(stack.copy());
                }
            }
        }
        return new Split(items, fluids);
    }

    private static boolean registryReady() {
        try {
            return Blocks.water != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isValid(FluidStack stack) {
        return stack != null && stack.getFluid() != null && stack.amount > 0;
    }

    private static FluidStack copyFluid(FluidStack stack) {
        FluidStack built = FluidStacks.create(FluidKey.of(stack), stack.amount);
        if (built != null) {
            return built;
        }
        return stack.copy();
    }

    private static boolean isFluidDisplay(ItemStack stack) {
        try {
            for (Class<?> type = stack.getItem()
                .getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
                if ("gregtech.common.items.ItemFluidDisplay".equals(type.getName())) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
            // an unusual item class is not a fluid display
        }
        return false;
    }

    private static FluidStack resolveDisplay(ItemStack stack) {
        try {
            Class<?> utility = Class.forName("gregtech.api.util.GTUtility");
            FluidStack viaUtility = invokeFluid(utility, "getFluidFromContainerOrFluidDisplay", stack.copy());
            if (viaUtility == null) {
                viaUtility = invokeFluid(utility, "getFluidFromDisplayStack", stack.copy());
            }
            if (viaUtility != null && viaUtility.getFluid() != null) {
                if (viaUtility.amount <= 0) {
                    viaUtility.amount = DEFAULT_DISPLAY_AMOUNT;
                }
                return copyFluid(viaUtility);
            }
        } catch (Throwable ignored) {
            // GTUtility absent or a different GT version
        }
        try {
            Fluid fluid = FluidRegistry.getFluid(stack.getItemDamage());
            if (fluid == null) {
                return null;
            }
            long amount = DEFAULT_DISPLAY_AMOUNT;
            NBTTagCompound tag = stack.getTagCompound();
            if (tag != null && tag.hasKey("mFluidDisplayAmount")) {
                long tagged = tag.getLong("mFluidDisplayAmount");
                if (tagged > 0L) {
                    amount = tagged;
                }
            }
            int clamped = (int) Math.min(Integer.MAX_VALUE, amount);
            FluidStack built = FluidStacks.create(FluidKey.of(fluid, null), clamped);
            if (built != null) {
                return built;
            }
            return new FluidStack(fluid, clamped);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static FluidStack invokeFluid(Class<?> type, String name, ItemStack stack) {
        try {
            Method method = type.getMethod(name, ItemStack.class);
            Object result = method.invoke(null, stack);
            return result instanceof FluidStack ? (FluidStack) result : null;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
