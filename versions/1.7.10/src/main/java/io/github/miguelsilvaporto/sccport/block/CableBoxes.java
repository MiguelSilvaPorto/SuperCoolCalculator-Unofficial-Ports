package io.github.miguelsilvaporto.sccport.block;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.util.AxisAlignedBB;

import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPanelState;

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

    private static final double[][] PANEL_PLATES = { box(2, 0, 2, 14, 2, 14), // down
        box(2, 14, 2, 14, 16, 14), // up
        box(2, 2, 0, 14, 14, 2), // north
        box(2, 2, 14, 14, 14, 16), // south
        box(0, 2, 2, 2, 14, 14), // west
        box(14, 2, 2, 16, 14, 14) // east
    };

    private static final double[][] PANEL_NECKS = { box(6, 2, 6, 10, 6, 10), // down
        box(6, 10, 6, 10, 14, 10), // up
        box(6, 6, 2, 10, 10, 6), // north
        box(6, 6, 10, 10, 10, 14), // south
        box(2, 6, 6, 6, 10, 10), // west
        box(10, 6, 6, 14, 10, 10) // east
    };

    public static double[] panelPlate(int side) {
        return PANEL_PLATES[side].clone();
    }

    public static double[] panelNeck(int side) {
        return PANEL_NECKS[side].clone();
    }

    private static final double[][] MONITOR_PLATES = { box(0, 0, 0, 16, 3, 16), // down
        box(0, 13, 0, 16, 16, 16), // up
        box(0, 0, 0, 16, 16, 3), // north
        box(0, 0, 13, 16, 16, 16), // south
        box(0, 0, 0, 3, 16, 16), // west
        box(13, 0, 0, 16, 16, 16) // east
    };

    private static final double[][] MONITOR_NECKS = { box(5, 3, 5, 11, 11, 11), // down
        box(5, 5, 5, 11, 13, 11), // up
        box(5, 5, 3, 11, 11, 11), // north
        box(5, 5, 5, 11, 11, 13), // south
        box(3, 5, 5, 11, 11, 11), // west
        box(5, 5, 5, 13, 11, 11) // east
    };

    public static double[] monitorPlate(int side) {
        return MONITOR_PLATES[normalizeSide(side)].clone();
    }

    public static double[] monitorNeck(int side) {
        return MONITOR_NECKS[normalizeSide(side)].clone();
    }

    private static int normalizeSide(int side) {
        return side < 0 || side > 5 ? 2 : side;
    }

    /** Collision/shape boxes of a monitor hosted on a cable side. */
    public static List<double[]> monitorPartBoxes(int side, boolean hasCable) {
        int safeSide = normalizeSide(side);
        List<double[]> boxes = new ArrayList<double[]>(2);
        boxes.add(MONITOR_PLATES[safeSide].clone());
        if (hasCable) {
            boxes.add(MONITOR_NECKS[safeSide].clone());
        }
        return boxes;
    }

    /** Standalone monitor block shape: full plate plus its mounting neck. */
    public static List<double[]> monitorStandaloneBoxes(int facing) {
        int safeFacing = normalizeSide(facing);
        List<double[]> boxes = new ArrayList<double[]>(2);
        boxes.add(MONITOR_PLATES[safeFacing].clone());
        boxes.add(MONITOR_NECKS[safeFacing].clone());
        return boxes;
    }

    /** Collision boxes of one panel; monitors use the full 16x16x3 plate and neck. */
    public static List<double[]> panelPartBoxes(int side, boolean hasCable, boolean collisionNeck, boolean monitor) {
        if (monitor) {
            return monitorPartBoxes(side, hasCable);
        }
        return panelPartBoxes(side, hasCable, collisionNeck);
    }

    /** Collision boxes of one terminal panel part on the given cable side. */
    public static List<double[]> panelPartBoxes(int side, boolean hasCable, boolean collisionNeck) {
        List<double[]> boxes = new ArrayList<double[]>(2);
        boxes.add(PANEL_PLATES[side].clone());
        if (hasCable) {
            boxes.add((collisionNeck ? PANEL_NECKS : NECK_MODEL)[side].clone());
        }
        return boxes;
    }

    /** Shape boxes of a standalone wall terminal panel block facing the given direction. */
    public static List<double[]> panelBlockBoxes(int facing, boolean hasCable, boolean collisionNeck) {
        int side = facing < 0 || facing > 5 ? 2 : facing;
        return panelPartBoxes(side, hasCable, collisionNeck);
    }

    /** Adds the panel boxes for the sides of a cable block whose panel is not null. */
    public static List<double[]> withPanelBoxes(List<double[]> boxes, boolean hasCable, TerminalPanelState[] panels,
        boolean collisionNeck) {
        if (boxes == null || panels == null) {
            return boxes;
        }
        for (int side = 0; side < 6; side++) {
            if (panels[side] == null) {
                continue;
            }
            if (panels[side].monitor()) {
                boxes.add(MONITOR_PLATES[side].clone());
                if (hasCable) {
                    boxes.add(MONITOR_NECKS[side].clone());
                }
                continue;
            }
            boxes.add(PANEL_PLATES[side].clone());
            if (hasCable) {
                boxes.add((collisionNeck ? PANEL_NECKS : NECK_MODEL)[side].clone());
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
