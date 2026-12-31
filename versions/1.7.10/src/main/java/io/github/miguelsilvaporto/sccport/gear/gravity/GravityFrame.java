/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Walking on walls and ceilings, following Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * gear/GravityBoots.java, gear/GravityFrame.java and client/gear/GravityClient.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gear.gravity;

import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;
import net.minecraftforge.common.util.ForgeDirection;

/** Turns places and directions between the world and somebody who stands on a wall or a ceiling. */
public final class GravityFrame {

    private GravityFrame() {}

    public static ForgeDirection gravity(Entity entity) {
        return entity instanceof GravityHolder
            ? ForgeDirection.getOrientation(((GravityHolder) entity).scc$gravity())
            : ForgeDirection.DOWN;
    }

    public static boolean rotated(Entity entity) {
        return entity instanceof GravityHolder && ((GravityHolder) entity).scc$gravity() != 0;
    }

    /** True when the look angles belong to the turned body and not to the world. */
    public static boolean localLook(Entity entity) {
        return rotated(entity) && !((GravityHolder) entity).scc$worldLook();
    }

    static Vec3 vec(double x, double y, double z) {
        return Vec3.createVectorHelper(x, y, z);
    }

    public static Vec3 toWorld(ForgeDirection down, double x, double y, double z) {
        switch (down) {
            case UP:
                return vec(-x, -y, z);
            case NORTH:
                return vec(x, -z, y);
            case SOUTH:
                return vec(x, z, -y);
            case EAST:
                return vec(-y, x, z);
            case WEST:
                return vec(y, -x, z);
            default:
                return vec(x, y, z);
        }
    }

    public static Vec3 toLocal(ForgeDirection down, double x, double y, double z) {
        switch (down) {
            case UP:
                return vec(-x, -y, z);
            case NORTH:
                return vec(x, z, -y);
            case SOUTH:
                return vec(x, -z, y);
            case EAST:
                return vec(y, -x, z);
            case WEST:
                return vec(-y, x, z);
            default:
                return vec(x, y, z);
        }
    }

    public static Vec3 toWorld(ForgeDirection down, Vec3 local) {
        return toWorld(down, local.xCoord, local.yCoord, local.zCoord);
    }

    public static Vec3 toLocal(ForgeDirection down, Vec3 world) {
        return toLocal(down, world.xCoord, world.yCoord, world.zCoord);
    }

    /** The axis (1, 0, 0 or 0, 0, 1) and angle in degrees that turn the local frame into the world. */
    public static float[] turnToWorld(ForgeDirection down) {
        switch (down) {
            case UP:
                return new float[] { 180.0F, 0.0F, 0.0F, 1.0F };
            case NORTH:
                return new float[] { 90.0F, 1.0F, 0.0F, 0.0F };
            case SOUTH:
                return new float[] { -90.0F, 1.0F, 0.0F, 0.0F };
            case EAST:
                return new float[] { 90.0F, 0.0F, 0.0F, 1.0F };
            case WEST:
                return new float[] { -90.0F, 0.0F, 0.0F, 1.0F };
            default:
                return new float[] { 0.0F, 0.0F, 1.0F, 0.0F };
        }
    }

    /**
     * The turn from one frame into another as angle in degrees and axis. For a half turn the player tips over the way
     * they look, so that left stays left.
     */
    static double[] turn(ForgeDirection from, ForgeDirection to, Vec3 look) {
        if (from == to) {
            return new double[] { 0.0D, 0.0D, 1.0D, 0.0D };
        }
        if (from == to.getOpposite()) {
            double along = look.xCoord * from.offsetX + look.yCoord * from.offsetY + look.zCoord * from.offsetZ;
            double x = look.xCoord - from.offsetX * along;
            double y = look.yCoord - from.offsetY * along;
            double z = look.zCoord - from.offsetZ * along;
            double length = Math.sqrt(x * x + y * y + z * z);
            if (length < 1.0E-3D) {
                return from.offsetY != 0 ? new double[] { 180.0D, 0.0D, 0.0D, 1.0D }
                    : new double[] { 180.0D, 0.0D, 1.0D, 0.0D };
            }
            return new double[] { 180.0D, x / length, y / length, z / length };
        }
        return new double[] { 90.0D, from.offsetY * to.offsetZ - from.offsetZ * to.offsetY,
            from.offsetZ * to.offsetX - from.offsetX * to.offsetZ,
            from.offsetX * to.offsetY - from.offsetY * to.offsetX };
    }

    /** Turns a direction by an angle and axis of {@link #turn}. */
    static Vec3 rotate(double[] turn, Vec3 v) {
        double angle = Math.toRadians(turn[0]);
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        double ax = turn[1];
        double ay = turn[2];
        double az = turn[3];
        double dot = (ax * v.xCoord + ay * v.yCoord + az * v.zCoord) * (1.0D - cos);
        return vec(
            v.xCoord * cos + (ay * v.zCoord - az * v.yCoord) * sin + ax * dot,
            v.yCoord * cos + (az * v.xCoord - ax * v.zCoord) * sin + ay * dot,
            v.zCoord * cos + (ax * v.yCoord - ay * v.xCoord) * sin + az * dot);
    }

    /** The body of a player whose feet are at a place. */
    public static AxisAlignedBB box(ForgeDirection down, Vec3 feet, double width, double height) {
        double half = width / 2.0D;
        double[] min = new double[3];
        double[] max = new double[3];
        double[] at = { feet.xCoord, feet.yCoord, feet.zCoord };
        int[] off = { down.offsetX, down.offsetY, down.offsetZ };
        for (int axis = 0; axis < 3; axis++) {
            min[axis] = off[axis] == 0 ? at[axis] - half : off[axis] < 0 ? at[axis] : at[axis] - height;
            max[axis] = off[axis] == 0 ? at[axis] + half : off[axis] < 0 ? at[axis] + height : at[axis];
        }
        return AxisAlignedBB.getBoundingBox(min[0], min[1], min[2], max[0], max[1], max[2]);
    }

    /** The place of the feet of a body. */
    public static Vec3 feet(ForgeDirection down, AxisAlignedBB box) {
        double[] at = new double[3];
        for (int axis = 0; axis < 3; axis++) {
            int off = offset(down, axis);
            at[axis] = off == 0 ? (min(box, axis) + max(box, axis)) / 2.0D : off < 0 ? min(box, axis) : max(box, axis);
        }
        return vec(at[0], at[1], at[2]);
    }

    /** A place so far above the feet, as the turned player sees it. */
    public static Vec3 above(ForgeDirection down, Vec3 feet, double height) {
        return vec(
            feet.xCoord - down.offsetX * height,
            feet.yCoord - down.offsetY * height,
            feet.zCoord - down.offsetZ * height);
    }

    static int offset(ForgeDirection side, int axis) {
        return axis == 0 ? side.offsetX : axis == 1 ? side.offsetY : side.offsetZ;
    }

    static int axisOf(ForgeDirection side) {
        return side.offsetX != 0 ? 0 : side.offsetY != 0 ? 1 : 2;
    }

    static double min(AxisAlignedBB box, int axis) {
        return axis == 0 ? box.minX : axis == 1 ? box.minY : box.minZ;
    }

    static double max(AxisAlignedBB box, int axis) {
        return axis == 0 ? box.maxX : axis == 1 ? box.maxY : box.maxZ;
    }

    static AxisAlignedBB boxOf(double[] min, double[] max) {
        return AxisAlignedBB.getBoundingBox(min[0], min[1], min[2], max[0], max[1], max[2]);
    }

    /** The side a direction points to most. */
    static ForgeDirection nearest(Vec3 v) {
        ForgeDirection best = ForgeDirection.DOWN;
        double most = Double.NEGATIVE_INFINITY;
        for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
            double along = v.xCoord * side.offsetX + v.yCoord * side.offsetY + v.zCoord * side.offsetZ;
            if (along > most + 1.0E-9D) {
                most = along;
                best = side;
            }
        }
        return best;
    }
}
