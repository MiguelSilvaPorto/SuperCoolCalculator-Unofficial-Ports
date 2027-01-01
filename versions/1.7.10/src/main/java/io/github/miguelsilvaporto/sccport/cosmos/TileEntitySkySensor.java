/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Sky Sensor tile entity adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * cosmos/SkySensorBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.settings.BlockSettingsHost;
import io.github.miguelsilvaporto.sccport.sky.SkyObject;
import io.github.miguelsilvaporto.sccport.sky.SkyWorld;

/** Server evaluation every 10 ticks offset by position; settings survive save and sync. */
public class TileEntitySkySensor extends TileEntity implements BlockSettingsHost {

    public static final int METEOR_RANGE = 128;

    private SkySensorMode mode = SkySensorMode.CONJUNCTION;
    private SkyObject star = SkyObject.YELLOW_STAR;
    private int threshold = 45;
    private boolean invert;
    private int analog;
    private int altitudeTenths;

    public TileEntitySkySensor() {}

    public SkySensorMode mode() {
        return mode;
    }

    public SkyObject star() {
        return star;
    }

    public int threshold() {
        return threshold;
    }

    public boolean inverted() {
        return invert;
    }

    public int analog() {
        return analog;
    }

    public int altitudeTenths() {
        return altitudeTenths;
    }

    public void setMode(SkySensorMode value) {
        if (value != null) {
            mode = value;
            changed();
        }
    }

    public void setStar(SkyObject value) {
        if (value != null) {
            star = value;
            changed();
        }
    }

    public void setThreshold(int value) {
        threshold = Math.max(0, Math.min(90, value));
        changed();
    }

    public void setInvert(boolean value) {
        invert = value;
        changed();
    }

    private void changed() {
        markDirty();
        if (level() != null && !level().isRemote && level().blockExists(xCoord, yCoord, zCoord)) {
            update(level(), xCoord, yCoord, zCoord);
            if (level().blockExists(xCoord, yCoord, zCoord)) {
                level().markBlockForUpdate(xCoord, yCoord, zCoord);
            }
        }
    }

    private World level() {
        return worldObj;
    }

    @Override
    public boolean canUpdate() {
        return true;
    }

    @Override
    public void updateEntity() {
        World world = worldObj;
        if (world == null || world.isRemote || !world.blockExists(xCoord, yCoord, zCoord)) {
            return;
        }
        if ((world.getTotalWorldTime() + (xCoord * 31L + yCoord * 17L + zCoord)) % 10L == 0L) {
            update(world, xCoord, yCoord, zCoord);
        }
    }

    public void update(World world, int x, int y, int z) {
        if (world == null || !world.blockExists(x, y, z)) {
            return;
        }
        int[] values = evaluate(world, x, y, z);
        // SkySensorRules already applies inversion (except HARVEST); do not invert a second time here.
        int signal = values[0];
        boolean analogChanged = analog != values[1];
        analog = values[1];
        altitudeTenths = values[2];
        int current = world.getBlockMetadata(x, y, z);
        if (current != signal && world.getBlock(x, y, z) instanceof BlockSkySensor) {
            world.setBlockMetadataWithNotify(x, y, z, signal, 3);
        } else if (analogChanged) {
            world.notifyBlocksOfNeighborChange(x, y, z, world.getBlock(x, y, z));
        }
    }

    int[] evaluate(World world, int x, int y, int z) {
        if (!SkyWorld.isSkyWorld(world)) {
            return new int[] { 0, 0, 0 };
        }
        long dayTime = world.getWorldTime();
        double turn = SkyObject.turn(dayTime, 0.0F);
        double altitude = star.altitude(turn);
        int meteors = 0;
        if (mode == SkySensorMode.METEOR) {
            AxisAlignedBB box = AxisAlignedBB.getBoundingBox(
                x - METEOR_RANGE,
                0 - 64,
                z - METEOR_RANGE,
                x + METEOR_RANGE + 1,
                255 + 256,
                z + METEOR_RANGE + 1);
            List<?> list = world.getEntitiesWithinAABB(MeteorEntity.class, box);
            for (Object object : list) {
                if (object instanceof MeteorEntity && ((Entity) object).isEntityAlive()) {
                    meteors++;
                }
            }
        }
        return SkySensorRules.evaluate(mode, star, threshold, invert, dayTime, altitude, meteors, true);
    }

    public static int[] evaluate(SkySensorMode mode, SkyObject star, int threshold, boolean invert, long dayTime,
        double altitude, int meteors, boolean skyWorld) {
        return SkySensorRules.evaluate(mode, star, threshold, invert, dayTime, altitude, meteors, skyWorld);
    }

    @Override
    public NBTTagCompound captureSettings() {
        if (mode == SkySensorMode.CONJUNCTION && star == SkyObject.YELLOW_STAR && threshold == 45 && !invert) {
            return new NBTTagCompound();
        }
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("mode", mode.ordinal());
        tag.setInteger("star", star.ordinal());
        tag.setInteger("threshold", threshold);
        tag.setBoolean("invert", invert);
        return tag;
    }

    @Override
    public void applySettings(NBTTagCompound settings) {
        SkySensorMode nextMode = SkySensorMode.CONJUNCTION;
        SkyObject nextStar = SkyObject.YELLOW_STAR;
        int nextThreshold = 45;
        boolean nextInvert = false;
        if (settings != null) {
            if (settings.hasKey("mode")) {
                nextMode = SkySensorMode.byId(settings.getInteger("mode"));
            }
            if (settings.hasKey("star")) {
                SkyObject[] objects = SkyObject.values();
                nextStar = objects[Math.floorMod(settings.getInteger("star"), objects.length)];
            }
            if (settings.hasKey("threshold")) {
                nextThreshold = Math.max(0, Math.min(90, settings.getInteger("threshold")));
            }
            nextInvert = settings.getBoolean("invert");
        }
        mode = nextMode;
        star = nextStar;
        threshold = nextThreshold;
        invert = nextInvert;
        markDirty();
        if (worldObj != null && !worldObj.isRemote && worldObj.blockExists(xCoord, yCoord, zCoord)) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setInteger("SensorMode", mode.ordinal());
        tag.setInteger("SensorStar", star.ordinal());
        tag.setInteger("SensorThreshold", threshold);
        tag.setBoolean("SensorInvert", invert);
        tag.setInteger("SensorAnalog", analog);
        tag.setInteger("SensorAlt", altitudeTenths);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        mode = SkySensorMode.byId(tag.getInteger("SensorMode"));
        SkyObject[] objects = SkyObject.values();
        star = objects[Math.floorMod(tag.getInteger("SensorStar"), objects.length)];
        threshold = tag.hasKey("SensorThreshold") ? Math.max(0, Math.min(90, tag.getInteger("SensorThreshold"))) : 45;
        invert = tag.getBoolean("SensorInvert");
        analog = tag.getInteger("SensorAnalog");
        altitudeTenths = tag.getInteger("SensorAlt");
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

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
