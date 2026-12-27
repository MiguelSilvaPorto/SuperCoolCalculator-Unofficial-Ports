/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Wall settings sync bookkeeping adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/MonitorWalls.java (WallSync: wallStamp, wallKey and the last settings tag).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.nbt.NBTTagCompound;

/** Bookkeeping of the wall settings of one monitor. */
public final class MonitorWallSync {

    long stamp;
    long wallKey;
    NBTTagCompound last;

    public void save(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        if (stamp != 0L) {
            tag.setLong("wallStamp", stamp);
        }
        if (wallKey != 0L) {
            tag.setLong("wallKey", wallKey);
        }
    }

    public void load(NBTTagCompound tag) {
        stamp = tag == null ? 0L : tag.getLong("wallStamp");
        wallKey = tag == null ? 0L : tag.getLong("wallKey");
        last = null;
    }

    public void reset() {
        stamp = 0L;
        wallKey = 0L;
        last = null;
    }
}
