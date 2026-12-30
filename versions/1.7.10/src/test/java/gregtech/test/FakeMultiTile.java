package gregtech.test;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.inventory.InventoryBasic;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Test stand-in for a GregTech multiblock controller, input/output buses and hatches. */
public class FakeMultiTile extends TileEntity {

    public FakeRecipeMap map = new FakeRecipeMap();
    public FakeMultiMeta meta = new FakeMultiMeta();
    public int metaProbes;

    public Object getMetaTileEntity() {
        metaProbes++;
        return meta;
    }

    /** Tile entity wrapper around one hatch/bus meta, for controller-or-hatch resolution tests. */
    public static final class FakePartTile extends TileEntity {

        public Object meta;
        public int metaProbes;

        public FakePartTile(Object meta) {
            this.meta = meta;
        }

        public Object getMetaTileEntity() {
            metaProbes++;
            return meta;
        }
    }

    public static final class FakeRecipeMap {

        public final String unlocalizedName;

        public FakeRecipeMap() {
            this("gt.recipe.chemical_reactor");
        }

        public FakeRecipeMap(String unlocalizedName) {
            this.unlocalizedName = unlocalizedName;
        }
    }

    public static class FakeMultiMeta extends InventoryBasic {

        /** Tile entity in the world, as getBaseMetaTileEntity() of GregTech. */
        public Object tile;
        public boolean inputSeparation;
        public final ArrayList<Object> mInputBusses = new ArrayList<Object>();
        public final ArrayList<Object> mOutputBusses = new ArrayList<Object>();
        public final ArrayList<Object> mInputHatches = new ArrayList<Object>();
        public final ArrayList<Object> mOutputHatches = new ArrayList<Object>();
        public final ArrayList<Object> mEnergyHatches = new ArrayList<Object>();
        public final ArrayList<Object> mExoticEnergyHatches = new ArrayList<Object>();
        public final ArrayList<Object> mMaintenanceHatches = new ArrayList<Object>();
        public final ArrayList<Object> mDataAccessHatches = new ArrayList<Object>();
        public final ArrayList<Object> mDualInputHatches = new ArrayList<Object>();
        public final List<Object> availableRecipeMaps = new ArrayList<Object>();
        public boolean mMachine = true;
        public int mUpdate;
        public boolean mStructureChanged;
        public int mProgresstime;
        public int mMaxProgresstime;
        public boolean hasMaintenanceChecks;
        public int repairStatus = 6;
        public int idealStatus = 6;
        public boolean allowedToWork = true;
        public long storedEu = 12345L;
        public int machineMode;
        public boolean supportsMachineModeSwitch;
        public int parallel = 1;
        public int heatingCapacity = Integer.MIN_VALUE;
        public Object cleanroomReference;
        public int maxInputVoltage;
        public int maxInputEu;
        public int maxInputAmps = 2;
        private final FakeRecipeMap map;

        public FakeMultiMeta() {
            super("fake_multi", false, 2);
            map = new FakeRecipeMap();
            availableRecipeMaps.add(map);
        }

        public boolean isInputSeparationEnabled() {
            return inputSeparation;
        }

        public int getMachineMode() {
            return machineMode;
        }

        public void setMachineMode(int mode) {
            if (supportsMachineModeSwitch && mode >= 0 && mode < availableRecipeMaps.size()) {
                machineMode = mode;
            }
        }

        public boolean supportsMachineModeSwitch() {
            return supportsMachineModeSwitch;
        }

        public String getMachineModeName(int mode) {
            return "mode-" + mode;
        }

        public List<Object> getAvailableRecipeMaps() {
            return availableRecipeMaps;
        }

        public int getTrueParallel() {
            return parallel;
        }

        public int getHeatingCapacity() {
            return heatingCapacity;
        }

        public int getMaxInputVoltage() {
            return maxInputVoltage;
        }

        public int getMaxInputEu() {
            return maxInputEu;
        }

        public int getMaxInputAmps() {
            return maxInputAmps;
        }

        /** As in GregTech, the map read now is the one of the present mode. */
        public Object getRecipeMap() {
            return machineMode < availableRecipeMaps.size() ? availableRecipeMaps.get(machineMode) : map;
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

    /** MTESteamMultiBlockBase: the buses and the steam hatches are in lists of its own. */
    public static final class FakeSteamMeta extends FakeMultiMeta {

        public final ArrayList<Object> mSteamInputs = new ArrayList<Object>();
        public final ArrayList<Object> mSteamOutputs = new ArrayList<Object>();
        public final ArrayList<Object> mSteamInputFluids = new ArrayList<Object>();
        public int steam = 1000;

        public int getTotalSteamStored() {
            return steam;
        }

        public int getTierRecipes() {
            return 1;
        }
    }

    public static class FakeBus extends InventoryBasic {

        public final ArrayList<Object> watchers = new ArrayList<Object>();
        public Object tile;
        public ItemKey blockedKey;
        /** Takes items but never gives them back, to test a failed taking back. */
        public boolean keepsItems;
        /** Lets everything pass and stores nothing. */
        public boolean ignoresWrites;
        public boolean failWrites;
        public net.minecraft.item.ItemStack filterStack;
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

        public net.minecraft.item.ItemStack getFilter() {
            return filterStack;
        }

        public boolean allowPutStack(Object base, int slot, ForgeDirection side, net.minecraft.item.ItemStack stack) {
            if (failWrites || blockedKey == null || stack == null) {
                return !failWrites;
            }
            return !blockedKey.matches(stack);
        }

        @Override
        public void setInventorySlotContents(int index, net.minecraft.item.ItemStack stack) {
            if (failWrites || ignoresWrites || keepsItems && stack == null) {
                return;
            }
            super.setInventorySlotContents(index, stack);
        }
    }

    /** MTEHatchInputBusCompressed: no usable normal slots while idle. */
    public static final class FakeHatchInputBusCompressed extends FakeBus {

        public FakeHatchInputBusCompressed(int normalSlots) {
            super(normalSlots);
        }
    }

    public static final class FakeHatch extends InventoryBasic implements IFluidHandler {

        public final ArrayList<Object> watchers = new ArrayList<Object>();
        public Object tile;
        public final int capacity;
        public FluidStack fluid;
        public FluidKey lockedFluid;
        public boolean failRealFill;
        public boolean canStore = true;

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
            if (lockedFluid != null && (resource.getFluid() != lockedFluid.getFluid())) {
                return 0;
            }
            if (doFill && failRealFill) {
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

        public boolean canStoreFluid(FluidStack stack) {
            if (!canStore || stack == null || stack.getFluid() == null) {
                return false;
            }
            if (lockedFluid != null && stack.getFluid() != lockedFluid.getFluid()) {
                return false;
            }
            return fluid == null || fluid.getFluid() == stack.getFluid();
        }

        public FluidStack getFilter() {
            return lockedFluid == null ? null : testFluidStack(lockedFluid.getFluid(), 1);
        }

        @Override
        public FluidTankInfo[] getTankInfo(ForgeDirection from) {
            FluidStack shown = fluid == null ? null : testFluidStack(fluid.getFluid(), fluid.amount);
            return new FluidTankInfo[] { new FluidTankInfo(shown, capacity) };
        }
    }

    private static final sun.misc.Unsafe UNSAFE;
    private static final long FLUID_OFFSET;
    private static final long AMOUNT_OFFSET;
    private static final long DELEGATE_OFFSET;
    private static final java.util.Map<Fluid, cpw.mods.fml.common.registry.RegistryDelegate<Fluid>> DELEGATES = new java.util.WeakHashMap<Fluid, cpw.mods.fml.common.registry.RegistryDelegate<Fluid>>();

    static {
        try {
            java.lang.reflect.Field unsafeField = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            unsafeField.setAccessible(true);
            UNSAFE = (sun.misc.Unsafe) unsafeField.get(null);
            FLUID_OFFSET = fieldOffset("fluid");
            AMOUNT_OFFSET = fieldOffset("amount");
            DELEGATE_OFFSET = fieldOffset("fluidDelegate");
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static long fieldOffset(String name) throws Exception {
        java.lang.reflect.Field field = FluidStack.class.getDeclaredField(name);
        field.setAccessible(true);
        return UNSAFE.objectFieldOffset(field);
    }

    private static volatile Fluid lastDelegateFluid;
    private static volatile cpw.mods.fml.common.registry.RegistryDelegate<Fluid> lastDelegate;

    private static cpw.mods.fml.common.registry.RegistryDelegate<Fluid> delegateFor(final Fluid fluid) {
        if (fluid == lastDelegateFluid) {
            cpw.mods.fml.common.registry.RegistryDelegate<Fluid> cached = lastDelegate;
            if (cached != null) {
                return cached;
            }
        }
        synchronized (DELEGATES) {
            cpw.mods.fml.common.registry.RegistryDelegate<Fluid> delegate = DELEGATES.get(fluid);
            if (delegate == null) {
                delegate = new cpw.mods.fml.common.registry.RegistryDelegate<Fluid>() {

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
                DELEGATES.put(fluid, delegate);
            }
            lastDelegateFluid = fluid;
            lastDelegate = delegate;
            return delegate;
        }
    }

    public static FluidStack testFluidStack(Fluid fluid, int amount) {
        try {
            FluidStack stack = (FluidStack) UNSAFE.allocateInstance(FluidStack.class);
            UNSAFE.putObject(stack, FLUID_OFFSET, fluid);
            UNSAFE.putInt(stack, AMOUNT_OFFSET, amount);
            UNSAFE.putObject(stack, DELEGATE_OFFSET, delegateFor(fluid));
            return stack;
        } catch (InstantiationException e) {
            throw new IllegalStateException(e);
        }
    }
}
