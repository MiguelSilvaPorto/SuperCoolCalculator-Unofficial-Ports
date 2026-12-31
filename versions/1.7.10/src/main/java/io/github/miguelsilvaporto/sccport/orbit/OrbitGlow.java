/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Marks enemies lit by the Lantern satellite where 1.7.10 has no GLOWING effect,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/OrbitTicker.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.nbt.NBTTagCompound;

/** Server-side replacement for MobEffects.GLOWING: a timed mark in the entity's Forge data. */
public final class OrbitGlow {

    public static final String TAG = "SccOrbitGlow";

    private OrbitGlow() {}

    public static void mark(EntityLivingBase entity, int ticks) {
        if (entity == null || entity.worldObj == null) {
            return;
        }
        NBTTagCompound data = entity.getEntityData();
        if (data != null) {
            data.setLong(TAG, entity.worldObj.getTotalWorldTime() + Math.max(1, ticks));
        }
    }

    public static boolean glowing(Entity entity) {
        if (entity == null || entity.worldObj == null) {
            return false;
        }
        NBTTagCompound data = entity.getEntityData();
        if (data == null || !data.hasKey(TAG, 4)) {
            return false;
        }
        return data.getLong(TAG) > entity.worldObj.getTotalWorldTime();
    }
}
