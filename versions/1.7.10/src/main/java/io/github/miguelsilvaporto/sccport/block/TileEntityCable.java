package io.github.miguelsilvaporto.sccport.block;

import java.util.Arrays;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.storage.ConnectorRef;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.StorageWorld;

/**
 * Tile entity of a Network Cable. One tile entity holds the cable flag and up to six Storage
 * Connector parts, one per side, as in the original's cable bus. Adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), CableBusBlockEntity.java.
 */
public class TileEntityCable extends TileEntity {

    private boolean hasCable = true;
    private final ConnectorState[] parts = new ConnectorState[6];

    public TileEntityCable() {}

    public TileEntityCable(boolean hasCable) {
        this.hasCable = hasCable;
    }

    public boolean hasCable() {
        return hasCable;
    }

    public void setHasCable(boolean value) {
        hasCable = value;
    }

    public ConnectorState getPart(int side) {
        return side >= 0 && side < 6 ? parts[side] : null;
    }

    public ConnectorState addPart(int side, ConnectorState state) {
        if (side < 0 || side >= 6 || state == null || parts[side] != null) {
            return null;
        }
        state.setFacing(side);
        parts[side] = state;
        return state;
    }

    public ConnectorState removePart(int side) {
        if (side < 0 || side >= 6) {
            return null;
        }
        ConnectorState removed = parts[side];
        parts[side] = null;
        return removed;
    }

    public int partCount() {
        int count = 0;
        for (ConnectorState part : parts) {
            if (part != null) {
                count++;
            }
        }
        return count;
    }

    public ConnectorState[] parts() {
        return parts.clone();
    }

    public int[] partSides() {
        int count = partCount();
        int[] result = new int[count];
        int index = 0;
        for (int side = 0; side < 6; side++) {
            if (parts[side] != null) {
                result[index++] = side;
            }
        }
        return result;
    }

    public ConnectorRef connectorRef(final StorageWorld world, int x, int y, int z, final int side) {
        final ConnectorState state = getPart(side);
        if (state == null) {
            return null;
        }
        return new ConnectorRef(world, x, y, z, side, state, new ConnectorRef.Lifecycle() {

            @Override
            public boolean alive() {
                return !isInvalid() && getPart(side) == state;
            }

            @Override
            public void changed() {
                markPartChanged();
            }
        });
    }

    public void markPartChanged() {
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
        hasCable = tag.getBoolean("Cable");
        Arrays.fill(parts, null);
        NBTTagList list = tag.getTagList("Parts", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound partTag = list.getCompoundTagAt(i);
            int side = partTag.getInteger("Side");
            NBTTagCompound stateTag = partTag.getCompoundTag("State");
            if (side < 0 || side >= 6 || stateTag == null || stateTag.hasNoTags() && !partTag.hasKey("State")) {
                continue;
            }
            ConnectorState state = new ConnectorState();
            state.load(stateTag);
            if (!stateTag.hasKey("facing")) {
                state.setFacing(side);
            }
            parts[side] = state;
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        writeState(tag);
    }

    public void writeState(NBTTagCompound tag) {
        tag.setBoolean("Cable", hasCable);
        NBTTagList list = new NBTTagList();
        for (int side = 0; side < 6; side++) {
            ConnectorState state = parts[side];
            if (state == null) {
                continue;
            }
            NBTTagCompound partTag = new NBTTagCompound();
            partTag.setInteger("Side", side);
            NBTTagCompound stateTag = new NBTTagCompound();
            state.save(stateTag);
            partTag.setTag("State", stateTag);
            list.appendTag(partTag);
        }
        tag.setTag("Parts", list);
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
            PlacementGuess.confirm(worldObj, xCoord, yCoord, zCoord);
            worldObj
                .markBlockRangeForRenderUpdate(xCoord - 1, yCoord - 1, zCoord - 1, xCoord + 1, yCoord + 1, zCoord + 1);
        }
    }

    @Override
    public void validate() {
        super.validate();
        if (worldObj != null && !worldObj.isRemote && worldObj.blockExists(xCoord, yCoord, zCoord)) {
            if (worldObj.getBlock(xCoord, yCoord, zCoord) == SccPort.cable) {
                hasCable = BlockCable.hasCable(worldObj.getBlockMetadata(xCoord, yCoord, zCoord));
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
