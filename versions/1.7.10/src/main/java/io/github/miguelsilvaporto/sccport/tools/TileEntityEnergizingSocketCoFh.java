/*
 * Part of Super Cool Calculator (Unofficial Port).
 * CoFH RF receiver facade of the Energizing Socket; only loaded when CoFH API is present.
 */
package io.github.miguelsilvaporto.sccport.tools;

import net.minecraftforge.common.util.ForgeDirection;

import cofh.api.energy.IEnergyReceiver;
import cpw.mods.fml.common.Optional;

/** Adds the CoFH IEnergyReceiver input to the socket tile entity. */
@Optional.Interface(iface = "cofh.api.energy.IEnergyReceiver", modid = "CoFHAPI|energy", striprefs = true)
public class TileEntityEnergizingSocketCoFh extends TileEntityEnergizingSocket implements IEnergyReceiver {

    @Override
    public int receiveEnergy(ForgeDirection from, int maxReceive, boolean simulate) {
        return receiveExternal(maxReceive, simulate);
    }

    @Override
    public int getEnergyStored(ForgeDirection from) {
        return getEnergyStoredValue();
    }

    @Override
    public int getMaxEnergyStored(ForgeDirection from) {
        return getMaxEnergyStoredValue();
    }

    @Override
    public int receiveEnergy(int maxReceive, boolean simulate) {
        return receiveExternal(maxReceive, simulate);
    }

    @Override
    public int getEnergyStored() {
        return getEnergyStoredValue();
    }

    @Override
    public int getMaxEnergyStored() {
        return getMaxEnergyStoredValue();
    }

    @Override
    public int extractEnergy(ForgeDirection from, int maxExtract, boolean simulate) {
        return 0;
    }

    @Override
    public boolean canConnectEnergy(ForgeDirection from) {
        return true;
    }
}
