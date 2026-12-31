package gregtech.test;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

import gregtech.test.FakeMultiTile.FakeRecipeMap;

/** Faithful-fake stand-ins for the hatchless multiblocks (GT bricked/coke and Railcraft). */
public final class FakeHatchless {

    private FakeHatchless() {}

    public static class SlotInventory extends InventoryBasic {

        public Item restrictedSlotItem;
        public int restrictedSlot = -1;

        public SlotInventory(int size) {
            super("fake_hatchless", false, size);
        }

        @Override
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            if (slot == restrictedSlot && restrictedSlotItem != null && stack != null) {
                return stack.getItem() == restrictedSlotItem;
            }
            return true;
        }

        @Override
        public void markDirty() {}

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isUseableByPlayer(EntityPlayer player) {
            return true;
        }
    }

    /** GT5U MTEBrickedBlastFurnace: remaining slots are handled in the meta tile. */
    public static final class FakeMTEBrickedBlastFurnace extends TileEntity {

        public final IInventory entity = new SlotInventory(6);
        public final FakeRecipeMap map = new FakeRecipeMap("gt.recipe.blastfurnace");
        public boolean mMachine = true;
        public boolean allowedToWork = true;
        public boolean hasMaintenanceChecks;
        public int repairStatus = 6;
        public int idealStatus = 6;
        public int mProgresstime;
        public int mMaxProgresstime;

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
    }

    /** BaseMetaTileEntity: the TileEntity in the world; its meta may be a plain object. */
    public static final class FakeBaseMetaTileEntity extends TileEntity {

        public final Object meta;

        public FakeBaseMetaTileEntity(Object meta) {
            this.meta = meta;
        }

        public Object getMetaTileEntity() {
            return meta;
        }
    }

    /** GT5U MTECokeOven meta as a plain object, as in the real tile/meta split. */
    public static final class FakeMTECokeOvenMeta {

        public final IInventory entity = new SlotInventory(2);
        public final FakeRecipeMap map = new FakeRecipeMap("gt.recipe.cokeoven");
        public boolean mMachine = true;
        public boolean allowedToWork = true;
        public int mProgresstime;
        public int mMaxProgresstime;
        public int capacity = 8000;
        public FluidStack fluid;

        public Object getRecipeMap() {
            return map;
        }

        public boolean isAllowedToWork() {
            return allowedToWork;
        }

        public FluidStack getFluid() {
            return fluid;
        }

        public int getCapacity() {
            return capacity;
        }

        public FluidStack drain(ForgeDirection from, int maxDrain, boolean doDrain) {
            if (fluid == null || maxDrain <= 0) {
                return null;
            }
            int take = Math.min(maxDrain, fluid.amount);
            if (take <= 0) {
                return null;
            }
            FluidStack out = FakeMultiTile.testFluidStack(fluid.getFluid(), take);
            if (doDrain) {
                fluid.amount -= take;
                if (fluid.amount <= 0) {
                    fluid = null;
                }
            }
            return out;
        }
    }

    /** GT5U MTECokeOven: input 0, output 1 and a creosote tank. */
    public static final class FakeMTECokeOven extends TileEntity {

        public final IInventory entity = new SlotInventory(2);
        public final FakeRecipeMap map = new FakeRecipeMap("gt.recipe.cokeoven");
        public boolean mMachine = true;
        public boolean allowedToWork = true;
        public int mProgresstime;
        public int mMaxProgresstime;
        public int capacity = 8000;
        public FluidStack fluid;

        public Object getRecipeMap() {
            return map;
        }

        public boolean isAllowedToWork() {
            return allowedToWork;
        }

        public FluidStack getFluid() {
            return fluid;
        }

        public int getCapacity() {
            return capacity;
        }

        public FluidStack drain(ForgeDirection from, int maxDrain, boolean doDrain) {
            if (fluid == null || maxDrain <= 0) {
                return null;
            }
            int take = Math.min(maxDrain, fluid.amount);
            if (take <= 0) {
                return null;
            }
            FluidStack out = FakeMultiTile.testFluidStack(fluid.getFluid(), take);
            if (doDrain) {
                fluid.amount -= take;
                if (fluid.amount <= 0) {
                    fluid = null;
                }
            }
            return out;
        }
    }

    /** Railcraft TileCokeOven: input 0, output 1 and a creosote tank. */
    public static final class FakeTileCokeOven extends TileEntity implements IFluidHandler {

        public final IInventory entity = new SlotInventory(2);
        public boolean isMaster = true;
        public boolean structureValid = true;
        public int cookTime;
        public int totalCookTime;
        public int capacity = 16000;
        public FluidStack fluid;

        public Object getMasterBlock() {
            return this;
        }

        public boolean isMaster() {
            return isMaster;
        }

        public boolean isStructureValid() {
            return structureValid;
        }

        public int getCookTime() {
            return cookTime;
        }

        public int getTotalCookTime() {
            return totalCookTime;
        }

        public FluidStack getFluid() {
            return fluid;
        }

        public int getCapacity() {
            return capacity;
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
                    fluid = FakeMultiTile.testFluidStack(resource.getFluid(), accepted);
                } else {
                    fluid.amount = have + accepted;
                }
            }
            return accepted;
        }

        @Override
        public FluidStack drain(ForgeDirection from, FluidStack resource, boolean doDrain) {
            if (fluid == null || resource == null || resource.getFluid() != fluid.getFluid()) {
                return null;
            }
            return drain(from, Math.min(resource.amount, fluid.amount), doDrain);
        }

        @Override
        public FluidStack drain(ForgeDirection from, int maxDrain, boolean doDrain) {
            if (fluid == null || maxDrain <= 0) {
                return null;
            }
            int take = Math.min(maxDrain, fluid.amount);
            if (take <= 0) {
                return null;
            }
            FluidStack out = FakeMultiTile.testFluidStack(fluid.getFluid(), take);
            if (doDrain) {
                fluid.amount -= take;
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
            FluidStack shown = fluid == null ? null : FakeMultiTile.testFluidStack(fluid.getFluid(), fluid.amount);
            return new FluidTankInfo[] { new FluidTankInfo(shown, capacity) };
        }
    }

    /** Railcraft TileBlastFurnace: input 0, fuel 1 and output 2. */
    public static final class FakeTileBlastFurnace extends TileEntity {

        public final SlotInventory entity = new SlotInventory(3);
        public boolean isMaster = true;
        public boolean structureValid = true;
        public int cookTime;
        public int totalCookTime;
        public Item fuelItem;

        public FakeTileBlastFurnace() {
            entity.restrictedSlot = 1;
            entity.restrictedSlotItem = null;
        }

        public void setFuelItem(Item item) {
            this.fuelItem = item;
            entity.restrictedSlotItem = item;
        }

        public Object getMasterBlock() {
            return this;
        }

        public boolean isMaster() {
            return isMaster;
        }

        public boolean isStructureValid() {
            return structureValid;
        }

        public int getCookTime() {
            return cookTime;
        }

        public int getTotalCookTime() {
            return totalCookTime;
        }
    }
}
