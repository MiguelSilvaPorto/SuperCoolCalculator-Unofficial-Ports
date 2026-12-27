package io.github.miguelsilvaporto.sccport.fluid;

import java.lang.reflect.Field;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import cpw.mods.fml.common.registry.RegistryDelegate;
import sun.misc.Unsafe;

/** Builds FluidStacks without starting the game's fluid registry, for plain unit tests. */
final class TestFluids {

    private static final Unsafe UNSAFE;
    private static final long FLUID_OFFSET;
    private static final long AMOUNT_OFFSET;
    private static final long TAG_OFFSET;
    private static final long DELEGATE_OFFSET;

    static final FluidStackFactory FACTORY = new FluidStackFactory() {

        @Override
        public FluidStack create(FluidKey fluid, int amount) {
            return stack(fluid.getFluid(), amount, fluid.getTag());
        }
    };

    static {
        try {
            Field unsafeField = Unsafe.class.getDeclaredField("theUnsafe");
            unsafeField.setAccessible(true);
            UNSAFE = (Unsafe) unsafeField.get(null);
            FLUID_OFFSET = offset("fluid");
            AMOUNT_OFFSET = offset("amount");
            TAG_OFFSET = offset("tag");
            DELEGATE_OFFSET = offset("fluidDelegate");
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private TestFluids() {}

    private static long offset(String name) throws NoSuchFieldException {
        Field field = FluidStack.class.getDeclaredField(name);
        field.setAccessible(true);
        return UNSAFE.objectFieldOffset(field);
    }

    static FluidStack stack(final Fluid fluid, int amount, NBTTagCompound tag) {
        try {
            FluidStack stack = (FluidStack) UNSAFE.allocateInstance(FluidStack.class);
            UNSAFE.putObject(stack, FLUID_OFFSET, fluid);
            UNSAFE.putInt(stack, AMOUNT_OFFSET, amount);
            UNSAFE.putObject(stack, TAG_OFFSET, tag == null ? null : tag.copy());
            UNSAFE.putObject(stack, DELEGATE_OFFSET, new RegistryDelegate<Fluid>() {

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
            });
            return stack;
        } catch (Exception e) {
            throw new IllegalStateException("cannot create test fluid stack", e);
        }
    }

    static FluidStack stack(FluidKey key, int amount) {
        return stack(key.getFluid(), amount, key.getTag());
    }

    static NBTTagCompound tag(String key, int value) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger(key, value);
        return tag;
    }
}
