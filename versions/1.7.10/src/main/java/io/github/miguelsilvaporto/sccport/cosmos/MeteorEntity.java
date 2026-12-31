/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Meteor flight entity adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * cosmos/MeteorEntity.java and client/cosmos/MeteorClient.java.
 * 1.7.10 has no vector entity data; the start, end and timing are four floats and ints in the
 * data watcher. The client trail uses vanilla particles so common code names no client class.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/** One meteor flight. It never collides, ticks on both sides and calls its arrival once. */
public class MeteorEntity extends Entity {

    public static final byte IMPACT = 0;
    public static final byte CATCH = 1;
    public static final byte BURN = 2;

    private static final int DATA_START_X = 20;
    private static final int DATA_START_Y = 21;
    private static final int DATA_START_Z = 22;
    private static final int DATA_END_X = 23;
    private static final int DATA_END_Y = 24;
    private static final int DATA_END_Z = 25;
    private static final int DATA_DURATION = 26;
    private static final int DATA_START_TIME = 27;
    private static final int DATA_MODE = 28;

    Runnable onArrive;

    public MeteorEntity(World world) {
        super(world);
        noClip = true;
        setSize(1.0F, 1.0F);
        isImmuneToFire = true;
    }

    @Override
    protected void entityInit() {
        dataWatcher.addObject(DATA_START_X, Float.valueOf(0.0F));
        dataWatcher.addObject(DATA_START_Y, Float.valueOf(0.0F));
        dataWatcher.addObject(DATA_START_Z, Float.valueOf(0.0F));
        dataWatcher.addObject(DATA_END_X, Float.valueOf(0.0F));
        dataWatcher.addObject(DATA_END_Y, Float.valueOf(0.0F));
        dataWatcher.addObject(DATA_END_Z, Float.valueOf(0.0F));
        dataWatcher.addObject(DATA_DURATION, Integer.valueOf(80));
        dataWatcher.addObject(DATA_START_TIME, Integer.valueOf(0));
        dataWatcher.addObject(DATA_MODE, Byte.valueOf((byte) 0));
    }

    public void setFlight(Vec3 start, Vec3 end, int ticks, byte mode) {
        dataWatcher.updateObject(DATA_START_X, Float.valueOf((float) start.xCoord));
        dataWatcher.updateObject(DATA_START_Y, Float.valueOf((float) start.yCoord));
        dataWatcher.updateObject(DATA_START_Z, Float.valueOf((float) start.zCoord));
        dataWatcher.updateObject(DATA_END_X, Float.valueOf((float) end.xCoord));
        dataWatcher.updateObject(DATA_END_Y, Float.valueOf((float) end.yCoord));
        dataWatcher.updateObject(DATA_END_Z, Float.valueOf((float) end.zCoord));
        dataWatcher.updateObject(DATA_DURATION, Integer.valueOf(Math.max(1, ticks)));
        dataWatcher.updateObject(DATA_START_TIME, Integer.valueOf((int) worldObj.getTotalWorldTime()));
        dataWatcher.updateObject(DATA_MODE, Byte.valueOf(mode));
        setPosition(start.xCoord, start.yCoord, start.zCoord);
        prevPosX = posX;
        prevPosY = posY;
        prevPosZ = posZ;
    }

    public Vec3 start() {
        return Vec3.createVectorHelper(
            dataWatcher.getWatchableObjectFloat(DATA_START_X),
            dataWatcher.getWatchableObjectFloat(DATA_START_Y),
            dataWatcher.getWatchableObjectFloat(DATA_START_Z));
    }

    public Vec3 end() {
        return Vec3.createVectorHelper(
            dataWatcher.getWatchableObjectFloat(DATA_END_X),
            dataWatcher.getWatchableObjectFloat(DATA_END_Y),
            dataWatcher.getWatchableObjectFloat(DATA_END_Z));
    }

    public byte mode() {
        return dataWatcher.getWatchableObjectByte(DATA_MODE);
    }

    public int duration() {
        return Math.max(1, dataWatcher.getWatchableObjectInt(DATA_DURATION));
    }

    public float progress(float partialTicks) {
        long now = worldObj.getTotalWorldTime();
        long start = dataWatcher.getWatchableObjectInt(DATA_START_TIME) & 0xFFFFFFFFL;
        // Handle the occasional wrap of the 32 bit int; negative deltas are treated as fresh.
        long elapsed = (now - start) & 0xFFFFFFFFL;
        if (elapsed > 0x7FFFFFFFL) {
            elapsed = 0L;
        }
        float value = ((float) elapsed + partialTicks) / (float) duration();
        return MathHelper.clamp_float(value, 0.0F, 1.0F);
    }

    public Vec3 at(float progress) {
        float eased = mode() == CATCH ? (float) (1.0D - Math.pow(1.0F - progress, 1.6D))
            : (float) Math.pow(progress, 1.3D);
        Vec3 a = start();
        Vec3 b = end();
        return Vec3.createVectorHelper(
            a.xCoord + (b.xCoord - a.xCoord) * eased,
            a.yCoord + (b.yCoord - a.yCoord) * eased,
            a.zCoord + (b.zCoord - a.zCoord) * eased);
    }

    public Vec3 heading() {
        Vec3 a = start();
        Vec3 b = end();
        double dx = b.xCoord - a.xCoord;
        double dy = b.yCoord - a.yCoord;
        double dz = b.zCoord - a.zCoord;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length < 1.0E-6D) {
            return Vec3.createVectorHelper(0.0D, -1.0D, 0.0D);
        }
        return Vec3.createVectorHelper(dx / length, dy / length, dz / length);
    }

    @Override
    public void onUpdate() {
        prevPosX = posX;
        prevPosY = posY;
        prevPosZ = posZ;
        float progress = progress(0.0F);
        Vec3 next = at(progress);
        setPosition(next.xCoord, next.yCoord, next.zCoord);
        if (worldObj.isRemote) {
            clientParticles(progress);
        } else if (onArrive == null || ticksExisted > duration() + 100) {
            setDead();
        } else if (progress >= 1.0F) {
            Runnable arriving = onArrive;
            onArrive = null;
            try {
                arriving.run();
            } finally {
                setDead();
            }
        }
    }

    private void clientParticles(float progress) {
        Vec3 pos = start().addVector(0.0D, 0.0D, 0.0D);
        Vec3 heading = heading();
        double hx = -heading.xCoord;
        double hy = -heading.yCoord;
        double hz = -heading.zCoord;
        for (int i = 0; i < 3; i++) {
            double back = worldObj.rand.nextDouble() * 2.5D;
            worldObj.spawnParticle(
                "flame",
                posX + hx * back + (worldObj.rand.nextDouble() - 0.5D) * 0.6D,
                posY + hy * back + (worldObj.rand.nextDouble() - 0.5D) * 0.6D,
                posZ + hz * back + (worldObj.rand.nextDouble() - 0.5D) * 0.6D,
                hx * 0.05D,
                hy * 0.05D,
                hz * 0.05D);
        }
        for (int i = 0; i < 2; i++) {
            double back = 2.0D + worldObj.rand.nextDouble() * 6.0D;
            worldObj
                .spawnParticle("largesmoke", posX + hx * back, posY + hy * back, posZ + hz * back, 0.0D, 0.02D, 0.0D);
        }
        if (worldObj.rand.nextInt(3) == 0) {
            worldObj.spawnParticle("lava", posX, posY, posZ, 0.0D, 0.0D, 0.0D);
        }
        if (mode() == CATCH && progress > 0.55F) {
            Vec3 end = end();
            double t = worldObj.rand.nextDouble();
            worldObj.spawnParticle(
                "fireworksSpark",
                posX + (end.xCoord - posX) * t,
                posY + (end.yCoord - posY) * t,
                posZ + (end.zCoord - posZ) * t,
                0.0D,
                0.0D,
                0.0D);
        }
    }

    @Override
    public boolean shouldRenderInPass(int pass) {
        return pass == 0;
    }

    @Override
    public boolean isInRangeToRenderDist(double distance) {
        return distance < 262144.0D;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean canBePushed() {
        return false;
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        // No save, like the original noSave entity.
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        // No save, like the original noSave entity.
    }
}
