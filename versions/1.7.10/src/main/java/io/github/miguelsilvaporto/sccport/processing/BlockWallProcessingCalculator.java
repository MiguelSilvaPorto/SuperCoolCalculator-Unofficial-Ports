/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Thin wall panel form of the Processing Calculator, adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), network/WallProcessingCalculatorBlock.java and the wall panel model;
 * shape and collision rules follow the port's BlockWallTransferCalculator.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.EnumMap;

import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Thin wall panel of one Processing Calculator tier (same tile entity and settings as the block). */
public class BlockWallProcessingCalculator extends BlockProcessingCalculator {

    /** Render id assigned by the client proxy before the game renders blocks. */
    public static int renderId = 0;

    private static final EnumMap<SccTier, BlockWallProcessingCalculator> WALL_FAMILY = new EnumMap<SccTier, BlockWallProcessingCalculator>(
        SccTier.class);

    private static final double[][] PANEL_BOXES = {
        // DOWN
        box(2, 0.2D, 2, 14, 2, 14),
        // UP
        box(2, 14, 2, 14, 15.8D, 14),
        // NORTH
        box(2, 2, 0.2D, 14, 14, 2),
        // SOUTH
        box(2, 2, 14, 14, 14, 15.8D),
        // WEST
        box(0.2D, 2, 2, 2, 14, 14),
        // EAST
        box(14, 2, 2, 15.8D, 14, 14) };

    private static double[] box(double x1, double y1, double z1, double x2, double y2, double z2) {
        return new double[] { x1 / 16.0D, y1 / 16.0D, z1 / 16.0D, x2 / 16.0D, y2 / 16.0D, z2 / 16.0D };
    }

    public BlockWallProcessingCalculator(SccTier tier) {
        super(tier, blockName(tier), false);
        WALL_FAMILY.put(this.tier(), this);
    }

    public static String blockName(SccTier tier) {
        SccTier value = tier == null ? SccTier.BASIC : tier;
        return value == SccTier.BASIC ? "wall_processing_calculator" : "wall_processing_calculator_" + value.id();
    }

    public static BlockWallProcessingCalculator forTier(SccTier tier) {
        return tier == null ? null : WALL_FAMILY.get(tier);
    }

    @Override
    public net.minecraft.block.Block upgradedBlock(SccTier target) {
        BlockWallProcessingCalculator wall = forTier(target);
        return wall == null ? super.upgradedBlock(target) : wall;
    }

    public static double[] panelBox(int facing) {
        int index = facing >= 0 && facing < PANEL_BOXES.length ? facing : ForgeDirection.NORTH.ordinal();
        return PANEL_BOXES[index].clone();
    }

    private static double[] boxAt(IBlockAccess world, int x, int y, int z) {
        if (world == null) {
            return panelBox(ForgeDirection.NORTH.ordinal());
        }
        int facing = facingOf(world.getBlockMetadata(x, y, z));
        return panelBox(facing);
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public int getRenderType() {
        return renderId;
    }

    private java.util.List<double[]> boxes(IBlockAccess world, int x, int y, int z) {
        java.util.ArrayList<double[]> boxes = new java.util.ArrayList<double[]>();
        boxes.add(boxAt(world, x, y, z));
        return io.github.miguelsilvaporto.sccport.block.CableWires
            .withPlan(boxes, this, world == null ? 0 : world.getBlockMetadata(x, y, z), world, x, y, z);
    }

    @Override
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, java.util.List list,
        Entity collider) {
        for (double[] box : boxes(world, x, y, z)) {
            AxisAlignedBB bounds = io.github.miguelsilvaporto.sccport.block.CableBoxes.worldBox(box, x, y, z);
            if (mask == null || mask.intersectsWith(bounds)) {
                list.add(bounds);
            }
        }
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return io.github.miguelsilvaporto.sccport.block.CableBoxes.union(boxes(world, x, y, z), x, y, z);
    }

    @Override
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        return getCollisionBoundingBoxFromPool(world, x, y, z);
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        double minX = 1.0D;
        double minY = 1.0D;
        double minZ = 1.0D;
        double maxX = 0.0D;
        double maxY = 0.0D;
        double maxZ = 0.0D;
        for (double[] box : boxes(world, x, y, z)) {
            minX = Math.min(minX, box[0]);
            minY = Math.min(minY, box[1]);
            minZ = Math.min(minZ, box[2]);
            maxX = Math.max(maxX, box[3]);
            maxY = Math.max(maxY, box[4]);
            maxZ = Math.max(maxZ, box[5]);
        }
        setBlockBounds((float) minX, (float) minY, (float) minZ, (float) maxX, (float) maxY, (float) maxZ);
    }

    @Override
    public void setBlockBoundsForItemRender() {
        double[] box = panelBox(ForgeDirection.NORTH.ordinal());
        setBlockBounds((float) box[0], (float) box[1], (float) box[2], (float) box[3], (float) box[4], (float) box[5]);
    }

    public static String tooltipKey() {
        return "scc_processing.tip.wall_processing_calculator";
    }
}
