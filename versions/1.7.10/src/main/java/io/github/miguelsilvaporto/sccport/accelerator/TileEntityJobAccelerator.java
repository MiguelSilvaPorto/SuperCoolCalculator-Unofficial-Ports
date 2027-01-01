/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Job Accelerator tile entity, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/JobAcceleratorBlockEntity.java (20-tick check while any job runs, 25-tick glow) and
 * network/NetworkBlockEntity.java (setWorking/tickGlow/applyGlow).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.accelerator;

import net.minecraft.block.Block;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;

import io.github.miguelsilvaporto.sccport.facade.FacadeBlocks;
import io.github.miguelsilvaporto.sccport.facade.FacadeHost;
import io.github.miguelsilvaporto.sccport.facade.FacadeLight;
import io.github.miguelsilvaporto.sccport.facade.FacadePositions;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** The Job Accelerator has no contents and no settings; it only glows while jobs run. */
public class TileEntityJobAccelerator extends TileEntity implements FacadeHost {

    /** Original {@code NetworkBlockEntity.GLOW_TICKS}. */
    private static final int GLOW_TICKS = 25;

    private transient int glow;
    private String facadeName = "";
    private int facadeMeta;

    @Override
    public boolean hasFacade() {
        return facadeName != null && !facadeName.isEmpty();
    }

    @Override
    public Block facadeBlock() {
        return hasFacade() ? FacadeBlocks.blockFromName(facadeName) : null;
    }

    @Override
    public int facadeMeta() {
        return facadeMeta;
    }

    @Override
    public boolean setFacade(Block block, int meta) {
        String name = block == null ? null : FacadeBlocks.nameOf(block);
        if (name == null || name.isEmpty() || !FacadeBlocks.canCover(block, meta)) {
            return false;
        }
        if (name.equals(facadeName) && facadeMeta == meta) {
            return true;
        }
        facadeName = name;
        facadeMeta = Math.max(0, meta);
        FacadePositions.set(xCoord, yCoord, zCoord, true);
        refreshFacadeLight();
        markDirty();
        syncToClient();
        return true;
    }

    @Override
    public void clearFacade() {
        if (hasFacade()) {
            facadeName = "";
            facadeMeta = 0;
            FacadePositions.set(xCoord, yCoord, zCoord, false);
            refreshFacadeLight();
            markDirty();
            syncToClient();
        }
    }

    private void refreshFacadeLight() {
        if (worldObj != null && !worldObj.isRemote) {
            FacadeLight.refresh(worldObj, xCoord, yCoord, zCoord);
        }
    }

    private void syncToClient() {
        if (worldObj != null && !worldObj.isRemote) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        if (hasFacade()) {
            tag.setString("FacadeBlock", facadeName);
            tag.setInteger("FacadeMeta", facadeMeta);
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        facadeName = tag.getString("FacadeBlock");
        facadeMeta = Math.max(0, tag.getInteger("FacadeMeta"));
        FacadePositions.set(xCoord, yCoord, zCoord, hasFacade());
    }

    @Override
    public net.minecraft.network.Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        if (hasFacade()) {
            tag.setString("FacadeBlock", facadeName);
            tag.setInteger("FacadeMeta", facadeMeta);
        }
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
        if (packet == null) {
            return;
        }
        NBTTagCompound tag = packet.func_148857_g();
        facadeName = tag.getString("FacadeBlock");
        facadeMeta = Math.max(0, tag.getInteger("FacadeMeta"));
        FacadePositions.set(xCoord, yCoord, zCoord, hasFacade());
        if (worldObj != null && worldObj.isRemote) {
            FacadeLight.refresh(worldObj, xCoord, yCoord, zCoord);
            worldObj
                .markBlockRangeForRenderUpdate(xCoord - 1, yCoord - 1, zCoord - 1, xCoord + 1, yCoord + 1, zCoord + 1);
        }
    }

    public boolean isGlowing() {
        return glow > 0;
    }

    @Override
    public boolean canUpdate() {
        return true;
    }

    @Override
    public void updateEntity() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        if (!worldObj.blockExists(xCoord, yCoord, zCoord)) {
            return;
        }
        long time = worldObj.getTotalWorldTime();
        if (Math.floorMod(time + phase(), 20L) != 0L) {
            return;
        }
        NetworkView view = null;
        try {
            view = NetworkCache.view(worldObj, xCoord, yCoord, zCoord);
        } catch (Throwable ignored) {
            view = null;
        }
        boolean working = false;
        try {
            if (view != null && JobAccelerators.activeCount(view) > 0) {
                working = JobAccelerators.anyJobRunning(worldObj, view);
            }
        } catch (Throwable ignored) {
            working = false;
        }
        setWorking(working, 20);
    }

    /** Same staggered 20-tick phase idea as the original {@code pos.asLong()}. */
    private long phase() {
        return ((long) (xCoord & 0x3FFFFFF) << 38) ^ ((long) (zCoord & 0x3FFFFFF) << 12) ^ (long) (yCoord & 0xFFF);
    }

    /** Original NetworkBlockEntity.setWorking: working sets glow to 25, stopping lowers it by decay. */
    void setWorking(boolean working, int decay) {
        if (working) {
            glow = GLOW_TICKS;
        } else if (glow > 0) {
            glow = Math.max(0, glow - Math.max(1, decay));
        }
        applyGlow();
    }

    private void applyGlow() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        if (!worldObj.blockExists(xCoord, yCoord, zCoord)) {
            return;
        }
        try {
            if (!(worldObj.getBlock(xCoord, yCoord, zCoord) instanceof BlockJobAccelerator)) {
                return;
            }
            int metadata = worldObj.getBlockMetadata(xCoord, yCoord, zCoord);
            int next = BlockJobAccelerator.withActive(metadata, glow > 0);
            if (next != metadata) {
                worldObj.setBlockMetadataWithNotify(xCoord, yCoord, zCoord, next, 2);
            }
        } catch (Throwable ignored) {
            // A foreign block in the same position must never stop the server tick.
        }
    }

    @Override
    public void validate() {
        super.validate();
        FacadePositions.set(xCoord, yCoord, zCoord, hasFacade());
        if (worldObj != null && !worldObj.isRemote) {
            if (hasFacade()) {
                FacadeLight.refreshLoaded(this);
            }
            JobAccelerators.topologyChanged();
            NetworkCache.invalidateChunk(worldObj, xCoord >> 4, zCoord >> 4);
        }
    }

    @Override
    public void invalidate() {
        super.invalidate();
        FacadePositions.set(xCoord, yCoord, zCoord, false);
        if (worldObj != null && !worldObj.isRemote) {
            JobAccelerators.topologyChanged();
            NetworkCache.invalidateChunk(worldObj, xCoord >> 4, zCoord >> 4);
        }
    }

    @Override
    public void onChunkUnload() {
        super.onChunkUnload();
        if (worldObj != null && !worldObj.isRemote) {
            JobAccelerators.topologyChanged();
            NetworkCache.invalidateChunk(worldObj, xCoord >> 4, zCoord >> 4);
        }
    }

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
