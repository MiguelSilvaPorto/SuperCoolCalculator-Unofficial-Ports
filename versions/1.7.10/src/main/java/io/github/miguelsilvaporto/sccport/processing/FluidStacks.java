/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Builds Forge FluidStacks for units outside a running game, where fake fluids are not in
 * Forge's fluid registry and the public FluidStack constructor refuses them.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import cpw.mods.fml.common.registry.RegistryDelegate;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;

final class FluidStacks {

    private FluidStacks() {}

    static FluidStack create(FluidKey key, long amount) {
        if (key == null || key.getFluid() == null || amount <= 0L) {
            return null;
        }
        try {
            return key.toFluidStack(amount);
        } catch (Throwable ignored) {
            // unregistered test fluid: build the stack below
        }
        int clamped = amount > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) amount;
        try {
            Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
            Field theUnsafe = unsafeClass.getDeclaredField("theUnsafe");
            theUnsafe.setAccessible(true);
            Object unsafe = theUnsafe.get(null);
            Method allocate = unsafeClass.getMethod("allocateInstance", Class.class);
            Method offset = unsafeClass.getMethod("objectFieldOffset", Field.class);
            Method putObject = unsafeClass.getMethod("putObject", Object.class, Long.TYPE, Object.class);
            Method putInt = unsafeClass.getMethod("putInt", Object.class, Long.TYPE, Integer.TYPE);
            FluidStack stack = (FluidStack) allocate.invoke(unsafe, FluidStack.class);
            Field fluidField = FluidStack.class.getDeclaredField("fluid");
            fluidField.setAccessible(true);
            putObject.invoke(unsafe, stack, offset.invoke(unsafe, fluidField), key.getFluid());
            Field amountField = FluidStack.class.getDeclaredField("amount");
            amountField.setAccessible(true);
            putInt.invoke(unsafe, stack, offset.invoke(unsafe, amountField), Integer.valueOf(clamped));
            NBTTagCompound tag = key.getTag();
            if (tag != null) {
                Field tagField = FluidStack.class.getDeclaredField("tag");
                tagField.setAccessible(true);
                putObject.invoke(unsafe, stack, offset.invoke(unsafe, tagField), tag);
            }
            Field delegateField = FluidStack.class.getDeclaredField("fluidDelegate");
            delegateField.setAccessible(true);
            final Fluid fluid = key.getFluid();
            RegistryDelegate<Fluid> delegate = new RegistryDelegate<Fluid>() {

                @Override
                public Fluid get() {
                    return fluid;
                }

                @Override
                public String name() {
                    return fluid.getName();
                }

                @Override
                public Class<Fluid> type() {
                    return Fluid.class;
                }
            };
            putObject.invoke(unsafe, stack, offset.invoke(unsafe, delegateField), delegate);
            return stack;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
