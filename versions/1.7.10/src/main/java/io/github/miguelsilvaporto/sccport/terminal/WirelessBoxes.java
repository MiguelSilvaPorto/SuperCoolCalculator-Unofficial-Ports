/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Shapes of the Network Antenna, Wireless Transmitter and Wireless Receiver adapted from
 * Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), NetworkAntennaBlock.java,
 * WirelessTransmitterBlock.java and WirelessReceiverBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

/** Collision and selection boxes in 1/16 block units. */
public final class WirelessBoxes {

    public static final double[][] ANTENNA = { { 3, 0, 3, 13, 2, 13 }, { 6, 1, 6, 10, 13, 10 },
        { 2.5, 4.5, 6.5, 13.5, 6.5, 9.5 }, { 7, 12, 7, 9, 16, 9 } };
    public static final double[][] TRANSMITTER = { { 5, 0, 5, 11, 11, 11 }, { 2, 4, 7, 14, 16, 9 } };
    public static final double[][] RECEIVER = { { 5, 0, 5, 11, 11, 11 }, { 2, 4, 7, 14, 16, 9 } };

    private WirelessBoxes() {}

    private static double[] scaled(double[] box) {
        return new double[] { box[0] / 16.0D, box[1] / 16.0D, box[2] / 16.0D, box[3] / 16.0D, box[4] / 16.0D,
            box[5] / 16.0D };
    }

    public static List<double[]> fractionBoxes(double[][] boxes) {
        List<double[]> result = new ArrayList<double[]>();
        if (boxes != null) {
            for (double[] raw : boxes) {
                result.add(scaled(raw));
            }
        }
        return result;
    }

    public static List<AxisAlignedBB> worldBoxes(double[][] boxes, int x, int y, int z) {
        List<AxisAlignedBB> result = new ArrayList<AxisAlignedBB>();
        if (boxes == null) {
            return result;
        }
        for (double[] raw : boxes) {
            double[] box = scaled(raw);
            result.add(
                AxisAlignedBB.getBoundingBox(x + box[0], y + box[1], z + box[2], x + box[3], y + box[4], z + box[5]));
        }
        return result;
    }

    public static void addCollision(double[][] boxes, World world, int x, int y, int z, AxisAlignedBB mask,
        List<AxisAlignedBB> list, Entity collider) {
        for (AxisAlignedBB box : worldBoxes(boxes, x, y, z)) {
            if (mask.intersectsWith(box)) {
                list.add(box);
            }
        }
    }

    public static AxisAlignedBB union(double[][] boxes, int x, int y, int z) {
        if (boxes == null || boxes.length == 0) {
            return null;
        }
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double minZ = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        double maxZ = -Double.MAX_VALUE;
        for (double[] raw : boxes) {
            double[] box = scaled(raw);
            minX = Math.min(minX, box[0]);
            minY = Math.min(minY, box[1]);
            minZ = Math.min(minZ, box[2]);
            maxX = Math.max(maxX, box[3]);
            maxY = Math.max(maxY, box[4]);
            maxZ = Math.max(maxZ, box[5]);
        }
        return AxisAlignedBB.getBoundingBox(x + minX, y + minY, z + minZ, x + maxX, y + maxY, z + maxZ);
    }
}
