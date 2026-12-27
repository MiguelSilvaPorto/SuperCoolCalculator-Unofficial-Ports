/*
 * Part of Super Cool Calculator (Unofficial Port).
 * One row of the Stellar Distributor list: built on the server and synced in the tile packet.
 */
package io.github.miguelsilvaporto.sccport.distributor;

import net.minecraft.nbt.NBTTagCompound;

/** A block shown in the distributor window, with its status and reason. */
public final class DistributorRow {

    public static final int ST_SUPPLIED = 0;
    public static final int ST_FULL = 1;
    public static final int ST_BATTERY = 2;
    public static final int ST_LIMIT = 3;
    public static final int ST_NO_FE = 4;
    public static final int ST_UNLOADED = 5;
    public static final int ST_RANGE = 6;
    public static final int ST_SOURCE = 7;
    public static final int ST_OWN = 8;
    public static final int ST_IGNORED = 9;
    public static final int ST_EXCLUDED = 10;

    public static final int STATE_IDLE = 0;
    public static final int STATE_WORKING = 1;
    public static final int STATE_OFFLINE = 2;
    public static final int STATE_RESERVE = 3;
    public static final int STATE_NO_POWER = 4;
    public static final int STATE_NO_MODULE = 5;
    public static final int STATE_NO_TARGETS = 6;

    public final int status;
    public final int loss;
    public final int dim;
    public final int x;
    public final int y;
    public final int z;
    /** Registry name of the block without meta (e.g. gregtech:gt.blockmachines). */
    public final String blockName;
    public final int meta;
    public final String reason;
    /** Index in the linked set for linked-mode rows, -1 otherwise. */
    public final int linkIndex;
    public final int check;
    /** True when this row came from the linked set (always has the x unlink button). */
    public final boolean linkedRow;

    public DistributorRow(int status, int loss, int dim, int x, int y, int z, String blockName, int meta, String reason,
        int linkIndex, int check, boolean linkedRow) {
        this.status = status;
        this.loss = Math.max(0, Math.min(90, loss));
        this.dim = dim;
        this.x = x;
        this.y = y;
        this.z = z;
        this.blockName = blockName == null ? "" : blockName;
        this.meta = meta;
        this.reason = reason == null ? "" : reason;
        this.linkIndex = linkIndex;
        this.check = check & 0xFFFF;
        this.linkedRow = linkedRow;
    }

    public DistributorPos pos() {
        return new DistributorPos(dim, x, y, z);
    }

    public NBTTagCompound write() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setByte("s", (byte) status);
        tag.setByte("l", (byte) loss);
        tag.setInteger("d", dim);
        tag.setInteger("x", x);
        tag.setInteger("y", y);
        tag.setInteger("z", z);
        tag.setString("b", blockName);
        tag.setInteger("m", meta);
        tag.setString("r", reason);
        tag.setShort("i", (short) linkIndex);
        tag.setShort("c", (short) check);
        tag.setBoolean("k", linkedRow);
        return tag;
    }

    public static DistributorRow read(NBTTagCompound tag) {
        if (tag == null) {
            return null;
        }
        int status = tag.getByte("s") & 0xFF;
        int loss = tag.getByte("l") & 0xFF;
        return new DistributorRow(
            status,
            loss,
            tag.getInteger("d"),
            tag.getInteger("x"),
            tag.getInteger("y"),
            tag.getInteger("z"),
            tag.getString("b"),
            tag.getInteger("m"),
            tag.getString("r"),
            tag.getShort("i"),
            tag.getShort("c") & 0xFFFF,
            tag.getBoolean("k"));
    }

    public boolean canUnlink() {
        return linkedRow && linkIndex >= 0;
    }

    public boolean canToggleExclude() {
        return !linkedRow && status != ST_OWN && status != ST_UNLOADED && status != ST_RANGE;
    }
}
