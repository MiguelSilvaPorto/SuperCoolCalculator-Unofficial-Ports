/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Planetarium tile entity adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/PlanetariumBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.settings.BlockSettingsHost;

/** Owner, projection toggle, redstone shutoff and the sky projection flag. */
public class TileEntityPlanetarium extends TileEntity implements BlockSettingsHost {

    private UUID owner;
    private String ownerName = "";
    private boolean projection = true;
    private boolean powered;
    private int checkTick;

    public void setOwner(UUID id, String name) {
        owner = id;
        ownerName = name == null ? "" : name;
        sync();
    }

    public UUID owner() {
        return owner;
    }

    public String ownerName() {
        return ownerName == null ? "" : ownerName;
    }

    public String ownerText() {
        return ownerName == null || ownerName.isEmpty() ? CosmosText.tr("scc.gui.chrono.owner.unknown", "unknown")
            : ownerName;
    }

    public boolean projection() {
        return projection;
    }

    public void setProjection(boolean value) {
        projection = value;
        sync();
    }

    public boolean powered() {
        return powered;
    }

    /** Projection only shows without a redstone signal. */
    public boolean projecting() {
        return projection && !powered;
    }

    public boolean mayUse(EntityPlayer player) {
        if (player == null) {
            return false;
        }
        if (owner == null || owner.equals(player.getUniqueID())) {
            return true;
        }
        try {
            return player.canCommandSenderUseCommand(2, "scc");
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void sync() {
        markDirty();
        if (worldObj != null && !worldObj.isRemote && worldObj.blockExists(xCoord, yCoord, zCoord)) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    @Override
    public boolean canUpdate() {
        return true;
    }

    @Override
    public void updateEntity() {
        if (worldObj == null || worldObj.isRemote || !worldObj.blockExists(xCoord, yCoord, zCoord)) {
            return;
        }
        if (++checkTick < 10) {
            return;
        }
        checkTick = 0;
        boolean now = worldObj.isBlockIndirectlyGettingPowered(xCoord, yCoord, zCoord);
        if (now != powered) {
            powered = now;
            sync();
        }
    }

    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        if (projecting()) {
            return AxisAlignedBB.getBoundingBox(
                xCoord - 12.5D,
                yCoord - 0.5D,
                zCoord - 12.5D,
                xCoord + 13.5D,
                yCoord + 14.5D,
                zCoord + 13.5D);
        }
        return AxisAlignedBB
            .getBoundingBox(xCoord - 0.25D, yCoord, zCoord - 0.25D, xCoord + 1.25D, yCoord + 1.25D, zCoord + 1.25D);
    }

    @Override
    public NBTTagCompound captureSettings() {
        if (projection) {
            return new NBTTagCompound();
        }
        NBTTagCompound tag = new NBTTagCompound();
        tag.setBoolean("projection", false);
        return tag;
    }

    @Override
    public void applySettings(NBTTagCompound settings) {
        projection = settings == null || !settings.hasKey("projection") || settings.getBoolean("projection");
        markDirty();
        if (worldObj != null && !worldObj.isRemote && worldObj.blockExists(xCoord, yCoord, zCoord)) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        if (owner != null) {
            tag.setString("PlanetOwner", owner.toString());
        }
        tag.setString("PlanetOwnerName", ownerName == null ? "" : ownerName);
        tag.setBoolean("PlanetProjection", projection);
        tag.setBoolean("PlanetPowered", powered);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        try {
            String id = tag.getString("PlanetOwner");
            owner = id == null || id.isEmpty() ? null : UUID.fromString(id);
        } catch (Throwable ignored) {
            owner = null;
        }
        ownerName = tag.getString("PlanetOwnerName");
        projection = !tag.hasKey("PlanetProjection") || tag.getBoolean("PlanetProjection");
        powered = tag.getBoolean("PlanetPowered");
    }

    @Override
    public Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        writeToNBT(tag);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
        if (packet != null && packet.func_148857_g() != null) {
            readFromNBT(packet.func_148857_g());
        }
    }

    /** Keeps a world-only helper for tests and the block. */
    static boolean projected(World world, int x, int y, int z) {
        if (world == null || !world.blockExists(x, y, z)) {
            return false;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        return tile instanceof TileEntityPlanetarium && ((TileEntityPlanetarium) tile).projecting();
    }

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
