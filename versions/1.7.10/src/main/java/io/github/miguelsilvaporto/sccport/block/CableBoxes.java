package io.github.miguelsilvaporto.sccport.block;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.util.AxisAlignedBB;

import io.github.miguelsilvaporto.sccport.storage.ConnectorState;

/**
 * Boxes of the cable and connector shapes in 1/16 block units, taken from the original's models
 * and VoxelShapes (Super Cool Calculator 1.7.3, MIT, XxRonaldxX; see docs/research/network-blocks.md
 * chapter 6). Side order is ForgeDirection: down, up, north, south, west, east.
 */
public final class CableBoxes {

    private static final double[] CORE = box(6, 6, 6, 10, 10, 10);

    private static final double[][] ARMS = { box(6, 0, 6, 10, 6, 10), // down
        box(6, 10, 6, 10, 16, 10), // up
        box(6, 6, 0, 10, 10, 6), // north
        box(6, 6, 10, 10, 10, 16), // south
        box(0, 6, 6, 6, 10, 10), // west
        box(10, 6, 6, 16, 10, 10) // east
    };

    private static final double[][] PLATES = { box(1, 0, 1, 15, 3, 15), // down
        box(1, 13, 1, 15, 16, 15), // up
        box(1, 1, 0, 15, 15, 3), // north
        box(1, 1, 13, 15, 15, 16), // south
        box(0, 1, 1, 3, 15, 15), // west
        box(13, 1, 1, 16, 15, 15) // east
    };

    private static final double[][] NECK_COLLISION = { box(6, 2, 6, 10, 6, 10), // down
        box(6, 10, 6, 10, 14, 10), // up
        box(6, 6, 2, 10, 10, 6), // north
        box(6, 6, 10, 10, 10, 14), // south
        box(2, 6, 6, 6, 10, 10), // west
        box(10, 6, 6, 14, 10, 10) // east
    };

    private static final double[][] NECK_MODEL = { box(6, 3, 6, 10, 6, 10), // down
        box(6, 10, 6, 10, 13, 10), // up
        box(6, 6, 3, 10, 10, 6), // north
        box(6, 6, 10, 10, 10, 13), // south
        box(3, 6, 6, 6, 10, 10), // west
        box(10, 6, 6, 13, 10, 10) // east
    };

    private CableBoxes() {}

    private static double[] box(int x1, int y1, int z1, int x2, int y2, int z2) {
        return new double[] { x1 / 16.0D, y1 / 16.0D, z1 / 16.0D, x2 / 16.0D, y2 / 16.0D, z2 / 16.0D };
    }

    public static double[] core() {
        return CORE.clone();
    }

    public static double[] arm(int side) {
        return ARMS[side].clone();
    }

    public static double[] plate(int side) {
        return PLATES[side].clone();
    }

    public static double[] neck(int side) {
        return NECK_COLLISION[side].clone();
    }

    public static double[] modelNeck(int side) {
        return NECK_MODEL[side].clone();
    }

    public static List<double[]> cableBlockBoxes(boolean hasCable, int armMask, ConnectorState[] parts,
        boolean collisionNeck) {
        List<double[]> boxes = new ArrayList<double[]>();
        if (hasCable) {
            boxes.add(CORE.clone());
            for (int side = 0; side < 6; side++) {
                if ((armMask & (1 << side)) != 0) {
                    boxes.add(ARMS[side].clone());
                }
            }
        }
        if (parts != null) {
            for (int side = 0; side < 6; side++) {
                if (parts[side] == null) {
                    continue;
                }
                boxes.add(PLATES[side].clone());
                if (hasCable) {
                    boxes.add(collisionNeck ? NECK_COLLISION[side].clone() : NECK_MODEL[side].clone());
                }
            }
        }
        return boxes;
    }

    public static List<double[]> connectorBlockBoxes(int facing) {
        List<double[]> boxes = new ArrayList<double[]>(1);
        boxes.add(PLATES[facing].clone());
        return boxes;
    }

    public static List<double[]> connectorPartBoxes(int side, boolean hasCable, boolean collisionNeck) {
        List<double[]> boxes = new ArrayList<double[]>(2);
        boxes.add(PLATES[side].clone());
        if (hasCable) {
            boxes.add(collisionNeck ? NECK_COLLISION[side].clone() : NECK_MODEL[side].clone());
        }
        return boxes;
    }

    public static AxisAlignedBB worldBox(double[] box, int x, int y, int z) {
        return AxisAlignedBB.getBoundingBox(x + box[0], y + box[1], z + box[2], x + box[3], y + box[4], z + box[5]);
    }

    public static AxisAlignedBB union(List<double[]> boxes, int x, int y, int z) {
        if (boxes == null || boxes.isEmpty()) {
            return null;
        }
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double minZ = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        double maxZ = -Double.MAX_VALUE;
        for (double[] box : boxes) {
            minX = Math.min(minX, box[0]);
            minY = Math.min(minY, box[1]);
            minZ = Math.min(minZ, box[2]);
            maxX = Math.max(maxX, box[3]);
            maxY = Math.max(maxY, box[4]);
            maxZ = Math.max(maxZ, box[5]);
        }
        return AxisAlignedBB.getBoundingBox(x + minX, y + minY, z + minZ, x + maxX, y + maxY, z + maxZ);
    }

    public static boolean contains(double[] box, float x, float y, float z, double inflate) {
        return x >= box[0] - inflate && x <= box[3] + inflate
            && y >= box[1] - inflate
            && y <= box[4] + inflate
            && z >= box[2] - inflate
            && z <= box[5] + inflate;
    }
}
