package io.github.miguelsilvaporto.sccport.vault;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import cpw.mods.fml.common.registry.RegistryDelegate;
import io.github.miguelsilvaporto.sccport.fluid.FluidKey;
import io.github.miguelsilvaporto.sccport.fluid.FluidStackFactory;
import sun.misc.Unsafe;

/** Builds FluidStacks for vault tests without starting the game's fluid registry. */
final class VaultTestFluids {

    static final Fluid WATER = new Fluid("vault_water");
    static final Fluid LAVA = new Fluid("vault_lava");

    private static final Map<String, Fluid> BY_NAME = new HashMap<String, Fluid>();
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

        @Override
        public FluidStack load(NBTTagCompound row) {
            Fluid fluid = BY_NAME.get(row.getString("FluidName"));
            if (fluid == null) {
                return null;
            }
            NBTTagCompound tag = row.hasKey("Tag", 10) ? row.getCompoundTag("Tag") : null;
            return stack(fluid, row.getInteger("Amount"), tag);
        }
    };

    static {
        BY_NAME.put(WATER.getName(), WATER);
        BY_NAME.put(LAVA.getName(), LAVA);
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

    private VaultTestFluids() {}

    private static long offset(String name) throws NoSuchFieldException {
        Field field = FluidStack.class.getDeclaredField(name);
        field.setAccessible(true);
        return UNSAFE.objectFieldOffset(field);
    }

    static FluidStack stack(Fluid fluid, int amount, NBTTagCompound tag) {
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

    static FluidKey key(Fluid fluid, int tag) {
        if (tag < 0) {
            return FluidKey.of(fluid, null);
        }
        NBTTagCompound tagCompound = new NBTTagCompound();
        tagCompound.setInteger("v", tag);
        return FluidKey.of(fluid, tagCompound);
    }
}
