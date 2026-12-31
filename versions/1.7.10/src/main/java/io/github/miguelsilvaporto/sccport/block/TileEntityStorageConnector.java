package io.github.miguelsilvaporto.sccport.block;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.settings.BlockSettingsHost;
import io.github.miguelsilvaporto.sccport.storage.ConnectorRef;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.StorageWorld;

/**
 * Tile entity of a standalone Storage Connector block (a panel with no cable behind it yet).
 * Adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), StorageConnectorBlockEntity.
 */
public class TileEntityStorageConnector extends TileEntity implements BlockSettingsHost {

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

    @Override
    public NBTTagCompound captureSettings() {
        NBTTagCompound tag = new NBTTagCompound();
        state.save(tag);
        tag.removeTag("facing");
        return tag.hasNoTags() ? null : tag;
    }

    @Override
    public void applySettings(NBTTagCompound tag) {
        int facing = state.facing();
        state.load(tag == null ? new NBTTagCompound() : tag);
        state.setFacing(facing);
        markChanged();
    }

    @Override
    public void writeSettingsToItem(net.minecraft.item.ItemStack stack) {
        NBTTagCompound tag = captureSettings();
        stack.setTagCompound(tag == null ? null : (NBTTagCompound) tag.copy());
    }

    @Override
    public NBTTagCompound settingsFromItem(net.minecraft.item.ItemStack stack) {
        if (stack == null || !stack.hasTagCompound()) {
            return null;
        }
        NBTTagCompound root = (NBTTagCompound) stack.getTagCompound()
            .copy();
        root.removeTag("display");
        return root.hasNoTags() ? null : root;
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

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
