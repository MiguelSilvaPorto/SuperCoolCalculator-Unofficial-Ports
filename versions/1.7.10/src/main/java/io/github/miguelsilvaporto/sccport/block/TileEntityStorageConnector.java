package io.github.miguelsilvaporto.sccport.block;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.storage.ConnectorRef;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.StorageWorld;

/**
 * Tile entity of a standalone Storage Connector block (a panel with no cable behind it yet).
 * Adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), StorageConnectorBlockEntity.
 */
public class TileEntityStorageConnector extends TileEntity {

    private final ConnectorState state = new ConnectorState();

    public TileEntityStorageConnector() {}

    public TileEntityStorageConnector(int facing) {
        state.setFacing(facing);
    }

    public ConnectorState state() {
        return state;
    }

    public int facing() {
        return state.facing();
    }

    public void setFacing(int facing) {
        state.setFacing(facing);
    }

    public ConnectorRef connectorRef(StorageWorld world, int x, int y, int z) {
        return new ConnectorRef(world, x, y, z, -1, state, new ConnectorRef.Lifecycle() {

            @Override
            public boolean alive() {
                return !isInvalid();
            }

            @Override
            public void changed() {
                markChanged();
            }
        });
    }

    public void markChanged() {
        markDirty();
        if (worldObj != null) {
            if (!worldObj.isRemote) {
                worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
                NetworkCache.invalidate(worldObj);
            } else {
                worldObj.markBlockRangeForRenderUpdate(
                    xCoord - 1,
                    yCoord - 1,
                    zCoord - 1,
                    xCoord + 1,
                    yCoord + 1,
                    zCoord + 1);
            }
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        readState(tag);
    }

    public void readState(NBTTagCompound tag) {
        NBTTagCompound stateTag = tag.getCompoundTag("Connector");
        state.load(stateTag);
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        writeState(tag);
    }

    public void writeState(NBTTagCompound tag) {
        NBTTagCompound stateTag = new NBTTagCompound();
        state.save(stateTag);
        tag.setTag("Connector", stateTag);
    }

    @Override
    public net.minecraft.network.Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        writeState(tag);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity pkt) {
        readState(pkt.func_148857_g());
        if (worldObj != null && worldObj.isRemote) {
            worldObj
                .markBlockRangeForRenderUpdate(xCoord - 1, yCoord - 1, zCoord - 1, xCoord + 1, yCoord + 1, zCoord + 1);
        }
    }

    @Override
    public void validate() {
        super.validate();
        if (worldObj != null && !worldObj.isRemote && worldObj.blockExists(xCoord, yCoord, zCoord)) {
            if (worldObj.getBlock(xCoord, yCoord, zCoord) == SccPort.storageConnector) {
                int meta = worldObj.getBlockMetadata(xCoord, yCoord, zCoord);
                if (meta >= 0 && meta <= 5 && worldObj.getBlock(xCoord, yCoord, zCoord) == SccPort.storageConnector) {
                    state.setFacing(meta);
                }
            }
            NetworkCache.invalidateChunk(worldObj, xCoord >> 4, zCoord >> 4);
        }
    }

    @Override
    public void invalidate() {
        super.invalidate();
        if (worldObj != null && !worldObj.isRemote) {
            NetworkCache.invalidateChunk(worldObj, xCoord >> 4, zCoord >> 4);
        }
    }

    @Override
    public void onChunkUnload() {
        super.onChunkUnload();
        if (worldObj != null && !worldObj.isRemote) {
            NetworkCache.invalidateChunk(worldObj, xCoord >> 4, zCoord >> 4);
        }
    }

    @Override
    public boolean canUpdate() {
        return false;
    }
}
