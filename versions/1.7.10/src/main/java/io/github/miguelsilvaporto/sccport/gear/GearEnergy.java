package io.github.miguelsilvaporto.sccport.gear;

import net.minecraft.item.ItemStack;

/**
 * Soft RF bridge adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * GearEnergy.java. The CoFH API is not on the 1.7.10 class path here, so the
 * same methods are exposed directly (1 FE = 1 RF). A later integration can make
 * the powered items implement cofh.api.energy.IEnergyContainerItem and forward
 * to these methods.
 */
public final class GearEnergy {

    private final ItemStack stack;

    public GearEnergy(ItemStack stack) {
        this.stack = stack;
    }

    public static int perCall(ItemStack stack) {
        return StellarGear.CHARGE_RATE[StellarGear.tier(stack)] * 10;
    }

    public static int wirelessPerPass(ItemStack stack) {
        return StellarGear.CHARGE_RATE[StellarGear.tier(stack)] * 5 / 4;
    }

    public static int getEnergyStored(ItemStack stack) {
        return StellarGear.energy(stack);
    }

    public static int getMaxEnergyStored(ItemStack stack) {
        return StellarGear.capacity(stack);
    }

    public static int receiveEnergy(ItemStack stack, int maxReceive, boolean simulate) {
        if (stack == null || stack.stackSize != 1) {
            return 0;
        }
        int stored = StellarGear.energy(stack);
        int room = StellarGear.capacity(stack) - stored;
        int accepted = Math.max(0, Math.min(room, Math.min(maxReceive, perCall(stack))));
        if (!simulate && accepted > 0) {
            StellarGear.setEnergy(stack, stored + accepted);
        }
        return accepted;
    }

    public static int extractEnergy(ItemStack stack, int maxExtract, boolean simulate) {
        return 0;
    }

    public static boolean canExtract(ItemStack stack) {
        return false;
    }

    public static boolean canReceive(ItemStack stack) {
        return true;
    }

    public int receiveEnergy(int maxReceive, boolean simulate) {
        return receiveEnergy(stack, maxReceive, simulate);
    }

    public int extractEnergy(int maxExtract, boolean simulate) {
        return extractEnergy(stack, maxExtract, simulate);
    }

    public int getEnergyStored() {
        return getEnergyStored(stack);
    }

    public int getMaxEnergyStored() {
        return getMaxEnergyStored(stack);
    }

    public boolean canExtract() {
        return canExtract(stack);
    }

    public boolean canReceive() {
        return canReceive(stack);
    }
}
