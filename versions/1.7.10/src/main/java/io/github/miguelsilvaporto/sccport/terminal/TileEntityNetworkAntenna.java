/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Tile entity of the Network Antenna adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/NetworkAntennaBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;

import cpw.mods.fml.common.Loader;
import io.github.miguelsilvaporto.sccport.diagnostics.SccLog;
import io.github.miguelsilvaporto.sccport.wireless.WirelessRange;

/** Network Antenna: wireless terminal range and upgrade state. */
public class TileEntityNetworkAntenna extends TileEntity {

    private static Class<? extends TileEntityNetworkAntenna> kind = TileEntityNetworkAntenna.class;

    private final WirelessRange range = new WirelessRange();
    private UUID placer;
    private String placerName = "";

    /** The antenna of this game, chosen once while the mod loads: with AE2 it can also join an ME network. */
    static Class<? extends TileEntityNetworkAntenna> chooseKind() {
        if (Loader.isModLoaded("appliedenergistics2")) {
            try {
                kind = Class.forName("io.github.miguelsilvaporto.sccport.terminal.Ae2AntennaTile")
                    .asSubclass(TileEntityNetworkAntenna.class);
            } catch (ClassNotFoundException | LinkageError e) {
                SccLog.warning(SccLog.Part.COMPAT, "The Network Antenna cannot join ME networks of this AE2", e);
            }
        }
        return kind;
    }

    static TileEntityNetworkAntenna create() {
        try {
            return kind.newInstance();
        } catch (InstantiationException | IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Who placed the antenna; null for one from an older version. */
    public UUID placer() {
        return placer;
    }

    String placerName() {
        return placerName;
    }

    void setPlacer(EntityPlayer player) {
        placer = player.getUniqueID();
        placerName = player.getCommandSenderName();
        markDirty();
    }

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
        if (placer != null) {
            tag.setString("placer", placer.toString());
            tag.setString("placerName", placerName);
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        range.readFromNBT(tag);
        placer = null;
        placerName = tag.getString("placerName");
        if (tag.hasKey("placer")) {
            try {
                placer = UUID.fromString(tag.getString("placer"));
            } catch (IllegalArgumentException broken) {
                placerName = "";
            }
        }
    }

    @Override
    public boolean canUpdate() {
        return false;
    }

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
