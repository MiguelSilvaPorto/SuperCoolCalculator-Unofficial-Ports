/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Tile entity of the Network Antenna adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/NetworkAntennaBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;

import io.github.miguelsilvaporto.sccport.wireless.WirelessRange;

/** Network Antenna: wireless terminal range and upgrade state. */
public class TileEntityNetworkAntenna extends TileEntity {

    private final WirelessRange range = new WirelessRange();

    public WirelessRange rangeState() {
        return range;
    }

    public int range() {
        return range.range();
    }

    public int powerCostHundredths() {
        return range.powerCostHundredths();
    }

    public boolean reaches(int targetDim, double targetX, double targetY, double targetZ) {
        int sourceDim = worldObj == null ? 0 : worldObj.provider.dimensionId;
        return range
            .reaches(sourceDim, xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D, targetDim, targetX, targetY, targetZ);
    }

    public void markRangeChanged() {
        markDirty();
        if (worldObj != null && !worldObj.isRemote) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    @Override
    public Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("range", range.rangeUpgrades());
        tag.setBoolean("infinite", range.infinite());
        tag.setBoolean("dimensional", range.dimensional());
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
        if (packet == null || packet.func_148857_g() == null) {
            return;
        }
        NBTTagCompound tag = packet.func_148857_g();
        range.readFromNBT(tag);
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        range.writeToNBT(tag);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        range.readFromNBT(tag);
    }

    @Override
    public boolean canUpdate() {
        return false;
    }
}
