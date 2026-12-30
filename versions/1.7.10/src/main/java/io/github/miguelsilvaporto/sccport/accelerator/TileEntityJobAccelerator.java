/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Job Accelerator tile entity, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/JobAcceleratorBlockEntity.java (20-tick check while any job runs, 25-tick glow) and
 * network/NetworkBlockEntity.java (setWorking/tickGlow/applyGlow).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.accelerator;

import net.minecraft.tileentity.TileEntity;

import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** The Job Accelerator has no contents and no settings; it only glows while jobs run. */
public class TileEntityJobAccelerator extends TileEntity {

    /** Original {@code NetworkBlockEntity.GLOW_TICKS}. */
    private static final int GLOW_TICKS = 25;

    private transient int glow;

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
        if (worldObj != null && !worldObj.isRemote) {
            JobAccelerators.topologyChanged();
            NetworkCache.invalidateChunk(worldObj, xCoord >> 4, zCoord >> 4);
        }
    }

    @Override
    public void invalidate() {
        super.invalidate();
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
}
