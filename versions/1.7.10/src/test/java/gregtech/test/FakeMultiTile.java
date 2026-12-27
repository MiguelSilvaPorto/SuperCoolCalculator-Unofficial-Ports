package gregtech.test;

import java.util.ArrayList;

import net.minecraft.inventory.InventoryBasic;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

/** Test stand-in for a GregTech multiblock controller, input/output buses and hatches. */
public class FakeMultiTile extends TileEntity {

    public FakeRecipeMap map = new FakeRecipeMap();
    public FakeMultiMeta meta = new FakeMultiMeta();

    public Object getMetaTileEntity() {
        return meta;
    }

    public static final class FakeRecipeMap {

        public final String unlocalizedName = "gt.recipe.chemical_reactor";
    }

    public static final class FakeMultiMeta extends InventoryBasic {

        public final ArrayList<Object> mInputBusses = new ArrayList<Object>();
        public final ArrayList<Object> mOutputBusses = new ArrayList<Object>();
        public final ArrayList<Object> mInputHatches = new ArrayList<Object>();
        public final ArrayList<Object> mOutputHatches = new ArrayList<Object>();
        public final ArrayList<Object> mEnergyHatches = new ArrayList<Object>();
        public boolean mMachine = true;
        public int mProgresstime;
        public int mMaxProgresstime;
        public boolean hasMaintenanceChecks;
        public int repairStatus = 6;
        public int idealStatus = 6;
        public boolean allowedToWork = true;
        public long storedEu = 12345L;
        private final FakeRecipeMap map;

        public FakeMultiMeta() {
            super("fake_multi", false, 2);
            map = new FakeRecipeMap();
        }

        public Object getRecipeMap() {
            return map;
        }

        public boolean isAllowedToWork() {
            return allowedToWork;
        }

        public int getRepairStatus() {
            return repairStatus;
        }

        public int getIdealStatus() {
            return idealStatus;
        }

        public int getControllerSlotIndex() {
            return 1;
        }
    }

    public static class FakeBus extends InventoryBasic {

        private final int normalSlots;
        private final boolean selectableCircuit;

        public FakeBus(int normalSlots) {
            this(normalSlots, true);
        }

        public FakeBus(int normalSlots, boolean selectableCircuit) {
            super("fake_bus", false, normalSlots + 1);
            this.normalSlots = normalSlots;
            this.selectableCircuit = selectableCircuit;
        }

        public int getCircuitSlot() {
            return normalSlots;
        }

        public boolean allowSelectCircuit() {
            return selectableCircuit;
        }

        public int normalSlots() {
            return normalSlots;
        }
    }

    public static final class FakeHatch extends InventoryBasic implements IFluidHandler {

        public final int capacity;
        public FluidStack fluid;

        public FakeHatch(int capacity) {
            super("fake_hatch", false, 1);
            this.capacity = capacity;
        }

        public void setTankFluid(Fluid fluid, int amount) {
            this.fluid = amount <= 0 ? null : testFluidStack(fluid, amount);
        }

        @Override
        public int fill(ForgeDirection from, FluidStack resource, boolean doFill) {
            if (resource == null || resource.getFluid() == null || resource.amount <= 0) {
                return 0;
            }
            if (fluid != null && fluid.getFluid() != resource.getFluid()) {
                return 0;
            }
            int have = fluid == null ? 0 : fluid.amount;
            int accepted = Math.min(resource.amount, Math.max(0, capacity - have));
            if (doFill && accepted > 0) {
                if (fluid == null) {
                    fluid = testFluidStack(resource.getFluid(), accepted);
                } else {
                    fluid.amount = have + accepted;
                }
            }
            return accepted;
        }

        @Override
        public FluidStack drain(ForgeDirection from, FluidStack resource, boolean doDrain) {
            if (fluid == null || resource == null || fluid.getFluid() != resource.getFluid()) {
                return null;
            }
            return drain(from, Math.min(resource.amount, fluid.amount), doDrain);
        }

        @Override
        public FluidStack drain(ForgeDirection from, int maxDrain, boolean doDrain) {
            if (fluid == null || maxDrain <= 0) {
                return null;
            }
            int taken = Math.min(maxDrain, fluid.amount);
            if (taken <= 0) {
                return null;
            }
            FluidStack out = testFluidStack(fluid.getFluid(), taken);
            if (doDrain) {
                fluid.amount -= taken;
                if (fluid.amount <= 0) {
                    fluid = null;
                }
            }
            return out;
        }

        @Override
        public boolean canFill(ForgeDirection from, Fluid fluid) {
            return true;
        }

        @Override
        public boolean canDrain(ForgeDirection from, Fluid fluid) {
            return true;
        }

        @Override
        public FluidTankInfo[] getTankInfo(ForgeDirection from) {
            FluidStack shown = fluid == null ? null : testFluidStack(fluid.getFluid(), fluid.amount);
            return new FluidTankInfo[] { new FluidTankInfo(shown, capacity) };
        }
    }

    public static FluidStack testFluidStack(Fluid fluid, int amount) {
        try {
            java.lang.reflect.Field unsafeField = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            unsafeField.setAccessible(true);
            sun.misc.Unsafe unsafe = (sun.misc.Unsafe) unsafeField.get(null);
            FluidStack stack = (FluidStack) unsafe.allocateInstance(FluidStack.class);
            java.lang.reflect.Field fluidField = FluidStack.class.getDeclaredField("fluid");
            fluidField.setAccessible(true);
            unsafe.putObject(stack, unsafe.objectFieldOffset(fluidField), fluid);
            java.lang.reflect.Field amountField = FluidStack.class.getDeclaredField("amount");
            amountField.setAccessible(true);
            unsafe.putInt(stack, unsafe.objectFieldOffset(amountField), amount);
            java.lang.reflect.Field delegateField = FluidStack.class.getDeclaredField("fluidDelegate");
            delegateField.setAccessible(true);
            unsafe.putObject(
                stack,
                unsafe.objectFieldOffset(delegateField),
                new cpw.mods.fml.common.registry.RegistryDelegate<Fluid>() {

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
            throw new IllegalStateException(e);
        }
    }
}
