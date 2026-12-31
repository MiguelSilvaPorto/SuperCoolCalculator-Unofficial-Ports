package io.github.miguelsilvaporto.sccport.block;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.common.util.ForgeDirection;

import io.github.miguelsilvaporto.sccport.accelerator.BlockJobAccelerator;
import io.github.miguelsilvaporto.sccport.breaking.BlockBreakingCalculator;
import io.github.miguelsilvaporto.sccport.crafter.BlockCalculationCrafter;
import io.github.miguelsilvaporto.sccport.crafter.BlockCrafterLattice;
import io.github.miguelsilvaporto.sccport.crafter.BlockCrafterSpire;
import io.github.miguelsilvaporto.sccport.crafter.BlockGreatCrafter;
import io.github.miguelsilvaporto.sccport.crafter.CrafterMeta;
import io.github.miguelsilvaporto.sccport.distributor.BlockStellarDistributor;
import io.github.miguelsilvaporto.sccport.logic.BlockLogicCalculator;
import io.github.miguelsilvaporto.sccport.parts.BlockItemCollector;
import io.github.miguelsilvaporto.sccport.parts.BlockRedstoneEmitter;
import io.github.miguelsilvaporto.sccport.parts.BlockToggleBus;
import io.github.miguelsilvaporto.sccport.parts.BlockWallRedstoneEmitter;
import io.github.miguelsilvaporto.sccport.processing.BlockProcessingCalculator;
import io.github.miguelsilvaporto.sccport.processing.BlockWallProcessingCalculator;
import io.github.miguelsilvaporto.sccport.security.BlockSecurityTerminal;
import io.github.miguelsilvaporto.sccport.sky.BlockSkyHarvester;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.terminal.BlockMonitor;
import io.github.miguelsilvaporto.sccport.terminal.BlockNetworkAntenna;
import io.github.miguelsilvaporto.sccport.terminal.BlockTerminalPanel;
import io.github.miguelsilvaporto.sccport.terminal.BlockWirelessReceiver;
import io.github.miguelsilvaporto.sccport.terminal.BlockWirelessTransmitter;
import io.github.miguelsilvaporto.sccport.tools.BlockEnergizingSocket;
import io.github.miguelsilvaporto.sccport.wormhole.BlockWormholeGate;

/**
 * Geometry of the cable wires that fill the gaps between a cable ending at a block border and a
 * non-full network block inside that block. The box values are the original 1.7.3 cable core,
 * cable arm and part neck models (Super Cool Calculator 1.7.3, MIT, XxRonaldxX, models cable_core,
 * cable_arm, part_neck_2, part_neck_3); the bodies are the boxes the port's renderers draw and
 * the original JSON models. Every renderer draws exactly {@link #plan}'s boxes, so the gap tests
 * check the same geometry that is drawn.
 */
public final class CableWires {

    public static final int NO_FACING = -1;
    /** 0.25 px: the wall panel/terminal models start 0.2 px from the wall to avoid z-fighting. */
    public static final double TOUCH = 0.25D / 16.0D;

    private static final double CABLE_MIN = 6.0D / 16.0D;
    private static final double CABLE_MAX = 10.0D / 16.0D;
    private static final double EPS = 1.0e-6D;

    private static final double[][] FRAME_13 = { { 0, 0, 2, 16, 14, 14 }, { 0, 0, 0, 16, 3, 2 },
        { 0, 13, 0, 16, 16, 2 }, { 0, 3, 0, 3, 13, 2 }, { 13, 3, 0, 16, 13, 2 }, { 0, 0, 14, 16, 4, 16 },
        { 0, 12, 14, 16, 16, 16 }, { 0, 4, 14, 4, 12, 16 }, { 12, 4, 14, 16, 12, 16 }, { 0, 14, 0, 16, 16, 6 },
        { 0, 14, 11, 16, 16, 16 }, { 0, 14, 6, 5, 16, 11 }, { 11, 14, 6, 16, 16, 11 } };

    private static final double[][] EMITTER_13 = { { 3, 3, 3, 5, 13, 5 }, { 5, 3, 3, 11, 5, 5 }, { 3, 3, 5, 5, 5, 11 },
        { 3, 3, 11, 5, 13, 13 }, { 5, 3, 11, 11, 5, 13 }, { 3, 11, 5, 5, 13, 11 }, { 11, 3, 3, 13, 13, 5 },
        { 5, 11, 3, 11, 13, 5 }, { 11, 3, 5, 13, 5, 11 }, { 11, 3, 11, 13, 13, 13 }, { 5, 11, 11, 11, 13, 13 },
        { 11, 11, 5, 13, 13, 11 }, { 4, 4, 4, 12, 12, 12 } };

    private static final double[][] ANTENNA_7 = { { 3, 0, 3, 13, 1.5D, 13 }, { 7.2D, 1.4D, 7.2D, 8.8D, 15, 8.8D },
        { 2.5D, 4.6D, 6.6D, 13.5D, 6.2D, 9.4D }, { 3.5D, 8.4D, 6.8D, 12.5D, 9.8D, 9.2D },
        { 4.5D, 11.6D, 7.0D, 11.5D, 12.8D, 9.0D }, { 7.0D, 14.6D, 7.0D, 9.0D, 16, 9.0D },
        { 6.4D, 5.0D, 6.4D, 9.6D, 11.0D, 9.6D } };

    private static final double[][] WIRELESS_2 = { { 5, 0, 5, 11, 11, 11 }, { 2, 4, 7, 14, 16, 9 } };

    private static final double[][] DISTRIBUTOR_9 = { { 0, 13, 0, 16, 16, 16 }, { 0, 0, 0, 16, 3, 16 },
        { 0, 3, 0, 3, 13, 3 }, { 13, 3, 0, 16, 13, 3 }, { 0, 3, 13, 3, 13, 16 }, { 13, 3, 13, 16, 13, 16 },
        { 3, 3, 3, 13, 13, 13 }, { 5.5D, 16, 5.5D, 10.5D, 17, 10.5D }, { 7, 17, 7, 9, 21, 9 } };

    private static final double[][] SOCKET_9 = { { 0, 0, 0, 16, 4, 16 }, { 0, 4, 0, 3, 12, 3 }, { 13, 4, 0, 16, 12, 3 },
        { 0, 4, 13, 3, 12, 16 }, { 13, 4, 13, 16, 12, 16 }, { 0, 12, 0, 16, 16, 4 }, { 0, 12, 12, 16, 16, 16 },
        { 0, 12, 4, 4, 16, 12 }, { 12, 12, 4, 16, 16, 12 } };

    private static final double[][] CALCULATION_7 = { { 0, 13, 0, 16, 16, 16 }, { 0, 0, 0, 16, 3, 16 },
        { 0, 3, 0, 3, 13, 3 }, { 13, 3, 0, 16, 13, 3 }, { 0, 3, 13, 3, 13, 16 }, { 13, 3, 13, 16, 13, 16 },
        { 3, 3, 3, 13, 13, 13 } };

    private static final double[][] GREAT_UNFORMED = { { 0, 0, 0, 16, 4, 16 }, { 2, 4, 2, 14, 14, 14 },
        { 1, 7, 1, 15, 10, 15 }, { 0, 4, 0, 3, 16, 3 }, { 13, 4, 0, 16, 16, 3 }, { 0, 4, 13, 3, 16, 16 },
        { 13, 4, 13, 16, 16, 16 }, { 3, 14, 3, 13, 16, 13 } };

    private static final double[][] GREAT_FORMED = { { 0, 0, 0, 16, 4, 16 }, { 0, 4, 0, 16, 6, 16 },
        { 3, 6, 3, 13, 10, 13 }, { 2, 10, 2, 14, 12, 14 } };

    private static final double[][] LATTICE_UNFORMED = { { 0, 0, 0, 16, 4, 16 }, { 1, 4, 1, 15, 12, 15 },
        { 0, 12, 0, 16, 16, 16 } };

    private static final double[][] LATTICE_FORMED = { { 0, 0, 0, 16, 4, 16 }, { 0, 4, 0, 16, 6, 16 } };

    private static final double[][] SPIRE = { { 4, 0, 4, 12, 3, 12 }, { 5, 3, 5, 11, 13, 11 }, { 4, 13, 4, 12, 16, 12 },
        { 4.5D, 5, 6.5D, 11.5D, 11, 9.5D }, { 6.5D, 5, 4.5D, 9.5D, 11, 11.5D } };

    private static final double[][] SPIRE_FORMED = { { 5, -10, 5, 11, 0, 11 }, { 3, -10, 3, 13, -8, 13 },
        { 4, 0, 4, 12, 3, 12 }, { 5, 3, 5, 11, 13, 11 }, { 4, 13, 4, 12, 16, 12 }, { 4.5D, 5, 6.5D, 11.5D, 11, 9.5D },
        { 6.5D, 5, 4.5D, 9.5D, 11, 11.5D } };

    private static final double[][] SKY_SMALL = { { 0, 0, 0, 16, 4, 16 }, { 3, 0.5D, -0.5D, 13, 3.5D, 0 },
        { 3, 0.5D, 16, 13, 3.5D, 16.5D }, { -0.5D, 0.5D, 3, 0, 3.5D, 13 }, { 16, 0.5D, 3, 16.5D, 3.5D, 13 },
        { 0, 4, 0, 3, 7, 3 }, { 13, 4, 0, 16, 7, 3 }, { 13, 4, 13, 16, 7, 16 }, { 0, 4, 13, 3, 7, 16 },
        { 2, 4, 2, 14, 11, 14 }, { 1.5D, 11, 1.5D, 14.5D, 13, 14.5D }, { 3, 13, 3, 13, 16, 13 } };

    private static final double[][] SKY_BIG = { { 0, 0, 0, 16, 5, 16 }, { 3, 1, -0.5D, 13, 4, 0 },
        { 3, 1, 16, 13, 4, 16.5D }, { -0.5D, 1, 3, 0, 4, 13 }, { 16, 1, 3, 16.5D, 4, 13 }, { 0, 5, 0, 4, 8, 4 },
        { 12, 5, 0, 16, 8, 4 }, { 12, 5, 12, 16, 8, 16 }, { 0, 5, 12, 4, 8, 16 }, { 2, 5, 2, 14, 12, 14 },
        { 1, 12, 1, 15, 14, 15 }, { 3, 14, 3, 13, 15, 13 }, { 6, 14, 6, 10, 17, 10 } };

    private static final double[][] SKY_HUGE = { { 0, 0, 0, 16, 5, 16 }, { 3, 1, -0.5D, 13, 4, 0 },
        { 3, 1, 16, 13, 4, 16.5D }, { -0.5D, 1, 3, 0, 4, 13 }, { 16, 1, 3, 16.5D, 4, 13 }, { 0, 5, 0, 4, 9, 4 },
        { 12, 5, 0, 16, 9, 4 }, { 12, 5, 12, 16, 9, 16 }, { 0, 5, 12, 4, 9, 16 }, { 2, 5, 2, 14, 12, 14 },
        { 1, 12, 1, 15, 14, 15 }, { 3, 14, 3, 13, 15, 13 }, { 5.5D, 14, 5.5D, 10.5D, 19, 10.5D } };

    private static final double[][] SKY_FORMED_SMALL = { { 0, 0, 0, 16, 4, 16 }, { 1.5D, 4, 1.5D, 14.5D, 13, 14.5D },
        { 3, 13, 3, 13, 16, 13 } };

    private static final double[][] SKY_FORMED_LARGE = { { 0, 0, 0, 16, 4, 16 }, { 2, 4, 2, 14, 16, 14 } };

    private static final double[] PORT_NORTH = { 6, 6, 0, 10, 10, 2 };
    private static final double[] COLLAR_NORTH = { 5, 5, 2, 11, 11, 3 };

    private CableWires() {}

    /** The wire boxes to draw for one block position; empty when there is nothing missing. */
    public static final class WirePlan {

        public final int armMask;
        public final int neckFacing;
        public final double neckDepthPx;
        public final boolean core;

        WirePlan(int armMask, int neckFacing, double neckDepthPx, boolean core) {
            this.armMask = armMask;
            this.neckFacing = neckFacing;
            this.neckDepthPx = neckDepthPx;
            this.core = core;
        }

        public boolean empty() {
            return armMask == 0;
        }

        /** World-oriented boxes in fractions of a block, in the order core, neck, arms. */
        public List<double[]> boxes() {
            List<double[]> result = new ArrayList<double[]>();
            if (armMask == 0) {
                return result;
            }
            if (core) {
                result.add(CableBoxes.core());
            }
            if (neckFacing >= 0 && neckDepthPx >= 0.0D) {
                result.add(neckWorldBox(neckFacing, neckDepthPx));
            }
            for (int side = 0; side < 6; side++) {
                if ((armMask & (1 << side)) != 0) {
                    result.add(CableBoxes.arm(side));
                }
            }
            return result;
        }
    }

    public static WirePlan plan(Block block, int meta, IBlockAccess world, int x, int y, int z) {
        if (block == null || world == null || block instanceof BlockCable) {
            // Plain/covered cables and the Toggle Bus draw their own arms/ports.
            return new WirePlan(0, NO_FACING, -1.0D, false);
        }
        if (!isNetworkNode(block, meta)) {
            return new WirePlan(0, NO_FACING, -1.0D, false);
        }
        int links = CableWiring.armMaskForRender(world, x, y, z);
        if (links == 0) {
            return new WirePlan(0, NO_FACING, -1.0D, false);
        }
        List<double[]> body = bodyBoxes(block, meta, world, x, y, z);
        int arms = links & gapMask(body);
        int plateFacing = plateFacing(block, meta, world, x, y, z);
        if (plateFacing >= 0) {
            arms &= ~(1 << plateFacing);
        }
        if (arms == 0) {
            return new WirePlan(0, NO_FACING, -1.0D, false);
        }
        double neckDepth = -1.0D;
        int neckFacing = NO_FACING;
        if (block instanceof BlockStorageConnector) {
            neckFacing = plateFacing;
            neckDepth = 3.0D;
        } else if (block instanceof BlockTerminalPanel || block instanceof BlockSecurityTerminal
            || block instanceof BlockWallRedstoneEmitter
            || block instanceof BlockWallTransferCalculator
            || block instanceof BlockWallProcessingCalculator) {
                neckFacing = plateFacing;
                neckDepth = 2.0D;
            } else if (block instanceof BlockEnergizingSocket) {
                neckFacing = ForgeDirection.DOWN.ordinal();
                neckDepth = 4.0D;
            }
        return new WirePlan(arms, neckFacing, neckDepth, true);
    }

    /** The block's own drawn body boxes, plus the existing Toggle Bus ports when linked. */
    public static List<double[]> bodyBoxes(Block block, int meta, IBlockAccess world, int x, int y, int z) {
        List<double[]> result = new ArrayList<double[]>();
        if (block == null) {
            return result;
        }
        if (block instanceof BlockToggleBus) {
            addRotated(result, EMITTER_13, 2);
            int links = world == null ? 0 : CableWiring.armMaskForRender(world, x, y, z);
            for (int side = 0; side < 6; side++) {
                if ((links & (1 << side)) != 0) {
                    addRotated(result, PORT_NORTH, side);
                    addRotated(result, COLLAR_NORTH, side);
                }
            }
            return result;
        }
        if (block instanceof BlockCable) {
            result.add(CableBoxes.core());
            int links = world == null ? 0 : CableWiring.armMaskForRender(world, x, y, z);
            for (int side = 0; side < 6; side++) {
                if ((links & (1 << side)) != 0) {
                    result.add(CableBoxes.arm(side));
                }
            }
            return result;
        }
        double[][] raw = rawBody(block, meta);
        int facing = modelFacing(block, meta, world, x, y, z);
        addRotated(result, raw, facing);
        return result;
    }

    public static double[] armBox(int side) {
        return CableBoxes.arm(side);
    }

    /** Adds the block's wire boxes to an existing fraction-box list (shape/collision helpers). */
    public static List<double[]> withPlan(List<double[]> boxes, Block block, int meta, IBlockAccess world, int x, int y,
        int z) {
        if (boxes == null) {
            boxes = new ArrayList<double[]>();
        }
        boxes.addAll(plan(block, meta, world, x, y, z).boxes());
        return boxes;
    }

    /** Adds the block's wire boxes that intersect mask to a collision box list. */
    public static void addWireBoxes(List<AxisAlignedBB> list, AxisAlignedBB mask, Block block, int meta,
        IBlockAccess world, int x, int y, int z) {
        for (double[] box : plan(block, meta, world, x, y, z).boxes()) {
            AxisAlignedBB worldBox = CableBoxes.worldBox(box, x, y, z);
            if (mask == null || mask.intersectsWith(worldBox)) {
                list.add(worldBox);
            }
        }
    }

    /** Extends a world-space box with the block's wire boxes, if any. */
    public static AxisAlignedBB includeWires(AxisAlignedBB base, Block block, int meta, IBlockAccess world, int x,
        int y, int z) {
        List<double[]> wires = plan(block, meta, world, x, y, z).boxes();
        if (wires.isEmpty()) {
            return base;
        }
        double minX = base == null ? Double.MAX_VALUE : base.minX;
        double minY = base == null ? Double.MAX_VALUE : base.minY;
        double minZ = base == null ? Double.MAX_VALUE : base.minZ;
        double maxX = base == null ? -Double.MAX_VALUE : base.maxX;
        double maxY = base == null ? -Double.MAX_VALUE : base.maxY;
        double maxZ = base == null ? -Double.MAX_VALUE : base.maxZ;
        for (double[] wire : wires) {
            minX = Math.min(minX, x + wire[0]);
            minY = Math.min(minY, y + wire[1]);
            minZ = Math.min(minZ, z + wire[2]);
            maxX = Math.max(maxX, x + wire[3]);
            maxY = Math.max(maxY, y + wire[4]);
            maxZ = Math.max(maxZ, z + wire[5]);
        }
        return AxisAlignedBB.getBoundingBox(minX, minY, minZ, maxX, maxY, maxZ);
    }

    public static double[] coreBox() {
        return CableBoxes.core();
    }

    public static double[] neckWorldBox(int facing, double depthPx) {
        double[] north = { 6, 6, depthPx, 10, 10, 6 };
        return rotateBox(north, facing);
    }

    private static boolean isNetworkNode(Block block, int meta) {
        if (!NetworkBlocks.isNetworkBlock(block)) {
            return false;
        }
        if (block instanceof BlockCrafterLattice || block instanceof BlockCrafterSpire) {
            return CrafterMeta.formed(meta);
        }
        return true;
    }

    private static double[][] rawBody(Block block, int meta) {
        if (block instanceof BlockStorageConnector) {
            return new double[][] { { 1, 1, 0, 15, 15, 3 } };
        }
        if (block instanceof BlockTerminalPanel || block instanceof BlockSecurityTerminal
            || block instanceof BlockWallRedstoneEmitter
            || block instanceof BlockWallTransferCalculator
            || block instanceof BlockWallProcessingCalculator) {
            return new double[][] { { 2, 2, 0.2D, 14, 14, 2 } };
        }
        if (block instanceof BlockMonitor) {
            return new double[][] { { 0, 0, 0, 16, 16, 3 }, { 5, 5, 3, 11, 11, 11 } };
        }
        if (block instanceof BlockStorageTerminal) {
            return FRAME_13;
        }
        if (block instanceof BlockBreakingCalculator || block instanceof BlockLogicCalculator) {
            return FRAME_13;
        }
        if (block instanceof BlockTransferCalculator) {
            if (block instanceof BlockWallTransferCalculator) {
                return new double[][] { { 2, 2, 0.2D, 14, 14, 2 } };
            }
            return FRAME_13;
        }
        if (block instanceof BlockProcessingCalculator) {
            if (block instanceof BlockWallProcessingCalculator) {
                return new double[][] { { 2, 2, 0.2D, 14, 14, 2 } };
            }
            return new double[][] { { 0, 0, 0, 16, 16, 16 } };
        }
        if (block instanceof BlockRedstoneEmitter) {
            if (block instanceof BlockWallRedstoneEmitter) {
                return new double[][] { { 2, 2, 0.2D, 14, 14, 2 } };
            }
            return EMITTER_13;
        }
        if (block instanceof BlockItemCollector || block instanceof BlockJobAccelerator) {
            return EMITTER_13;
        }
        if (block instanceof BlockWormholeGate) {
            return new double[][] { { 0, 0, 0, 16, 16, 16 } };
        }
        if (block instanceof BlockNetworkAntenna) {
            return ANTENNA_7;
        }
        if (block instanceof BlockWirelessReceiver || block instanceof BlockWirelessTransmitter) {
            return WIRELESS_2;
        }
        if (block instanceof BlockStellarDistributor) {
            return DISTRIBUTOR_9;
        }
        if (block instanceof BlockEnergizingSocket) {
            return SOCKET_9;
        }
        if (block instanceof BlockGreatCrafter) {
            return CrafterMeta.formed(meta) ? GREAT_FORMED : GREAT_UNFORMED;
        }
        if (block instanceof BlockCalculationCrafter) {
            return CALCULATION_7;
        }
        if (block instanceof BlockCrafterLattice) {
            return CrafterMeta.formed(meta) ? LATTICE_FORMED : LATTICE_UNFORMED;
        }
        if (block instanceof BlockCrafterSpire) {
            return CrafterMeta.formed(meta) ? SPIRE_FORMED : SPIRE;
        }
        if (block instanceof BlockSkyHarvester) {
            BlockSkyHarvester harvester = (BlockSkyHarvester) block;
            int size = harvester.harvesterSize();
            if (BlockSkyHarvester.isFormed(meta)) {
                return size > 1 ? SKY_FORMED_LARGE : SKY_FORMED_SMALL;
            }
            if (size >= 5) {
                return SKY_HUGE;
            }
            return size >= 3 ? SKY_BIG : SKY_SMALL;
        }
        // Full cubes (constructor/destructor, interface/requester, controller, vaults, gravity
        // lift, star quarry) and any other network block whose body fills its block.
        return new double[][] { { 0, 0, 0, 16, 16, 16 } };
    }

    private static int modelFacing(Block block, int meta, IBlockAccess world, int x, int y, int z) {
        if (block instanceof BlockStorageConnector) {
            return world == null ? ConnectorState.normalizeFacing(meta)
                : BlockStorageConnector.facingAt(world, x, y, z);
        }
        if (block instanceof BlockTerminalPanel) {
            return BlockTerminalPanel.facingOf(meta);
        }
        if (block instanceof BlockSecurityTerminal) {
            return BlockSecurityTerminal.facingOf(meta);
        }
        if (block instanceof BlockMonitor) {
            return BlockMonitor.facingOf(meta);
        }
        if (block instanceof BlockWallRedstoneEmitter) {
            return BlockWallRedstoneEmitter.facingOf(meta);
        }
        if (block instanceof BlockWallTransferCalculator) {
            return BlockTransferCalculator.facingOf(meta);
        }
        if (block instanceof BlockWallProcessingCalculator) {
            return BlockProcessingCalculator.facingOf(meta);
        }
        if (block instanceof BlockStorageTerminal) {
            int facing = BlockStorageTerminal.facingOf(meta);
            return facing >= ForgeDirection.NORTH.ordinal() && facing <= ForgeDirection.EAST.ordinal() ? facing
                : ForgeDirection.NORTH.ordinal();
        }
        if (block instanceof BlockTransferCalculator) {
            return BlockTransferCalculator.facingOf(meta);
        }
        if (block instanceof BlockBreakingCalculator) {
            return BlockBreakingCalculator.facingOf(meta);
        }
        if (block instanceof BlockLogicCalculator) {
            return BlockLogicCalculator.facingOf(meta);
        }
        return ForgeDirection.NORTH.ordinal();
    }

    private static int plateFacing(Block block, int meta, IBlockAccess world, int x, int y, int z) {
        if (block instanceof BlockStorageConnector) {
            return world == null ? ConnectorState.normalizeFacing(meta)
                : BlockStorageConnector.facingAt(world, x, y, z);
        }
        if (block instanceof BlockTerminalPanel) {
            return BlockTerminalPanel.facingOf(meta);
        }
        if (block instanceof BlockSecurityTerminal) {
            return BlockSecurityTerminal.facingOf(meta);
        }
        if (block instanceof BlockMonitor) {
            return BlockMonitor.facingOf(meta);
        }
        if (block instanceof BlockWallRedstoneEmitter) {
            return BlockWallRedstoneEmitter.facingOf(meta);
        }
        if (block instanceof BlockWallTransferCalculator) {
            return BlockTransferCalculator.facingOf(meta);
        }
        if (block instanceof BlockWallProcessingCalculator) {
            return BlockProcessingCalculator.facingOf(meta);
        }
        if (block instanceof BlockEnergizingSocket) {
            return ForgeDirection.DOWN.ordinal();
        }
        return NO_FACING;
    }

    private static int gapMask(List<double[]> body) {
        int mask = 0;
        for (int side = 0; side < 6; side++) {
            boolean touch = false;
            for (double[] box : body) {
                if (touchesSide(box, side) && overlapsCableCenter(box, side)) {
                    touch = true;
                    break;
                }
            }
            if (!touch) {
                mask |= 1 << side;
            }
        }
        return mask;
    }

    public static boolean touchesSide(double[] box, int side) {
        switch (side) {
            case 0:
                return box[1] <= TOUCH;
            case 1:
                return box[4] >= 1.0D - TOUCH;
            case 2:
                return box[2] <= TOUCH;
            case 3:
                return box[5] >= 1.0D - TOUCH;
            case 4:
                return box[0] <= TOUCH;
            default:
                return box[3] >= 1.0D - TOUCH;
        }
    }

    public static boolean overlapsCableCenter(double[] box, int side) {
        int axisA;
        int axisB;
        switch (side) {
            case 0:
            case 1:
                axisA = 0;
                axisB = 2;
                break;
            case 2:
            case 3:
                axisA = 0;
                axisB = 1;
                break;
            default:
                axisA = 1;
                axisB = 2;
                break;
        }
        return box[axisA] < CABLE_MAX - EPS && box[axisA + 3] > CABLE_MIN + EPS
            && box[axisB] < CABLE_MAX - EPS
            && box[axisB + 3] > CABLE_MIN + EPS;
    }

    private static void addRotated(List<double[]> out, double[][] raw, int facing) {
        for (double[] box : raw) {
            out.add(rotateBox(box, facing));
        }
    }

    private static void addRotated(List<double[]> out, double[] raw, int facing) {
        out.add(rotateBox(raw, facing));
    }

    /** Turns a pixel box made for the north model to facing, then converts to block fractions. */
    private static double[] rotateBox(double[] box, int facing) {
        double[] a = turnPoint(box[0] / 16.0D, box[1] / 16.0D, box[2] / 16.0D, facing);
        double[] b = turnPoint(box[3] / 16.0D, box[4] / 16.0D, box[5] / 16.0D, facing);
        return new double[] { Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.min(a[2], b[2]), Math.max(a[0], b[0]),
            Math.max(a[1], b[1]), Math.max(a[2], b[2]) };
    }

    /** Same north-model rotation as the renderers (BlockModelRenderer.turn and the model renderers). */
    public static double[] turnPoint(double x, double y, double z, int facing) {
        switch (facing) {
            case 0:
                return new double[] { x, z, 1.0D - y };
            case 1:
                return new double[] { x, 1.0D - z, y };
            case 3:
                return new double[] { 1.0D - x, y, 1.0D - z };
            case 4:
                return new double[] { z, y, 1.0D - x };
            case 5:
                return new double[] { 1.0D - z, y, x };
            default:
                return new double[] { x, y, z };
        }
    }
}
