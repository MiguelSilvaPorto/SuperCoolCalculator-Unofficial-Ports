/*
 * Wall panel of the Transfer Calculator, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), de/scc/calculator/network/WallTransferCalculatorBlock.java and
 * x/assets/scc/models/block/wall_transfer_calculator.json; see
 * licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.block;

import java.util.EnumMap;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * Thin wall panel variant of the Transfer Calculator. On 1.7.10 the port has no cable-bus part
 * container yet, so the panel is its own thin block: it keeps the full block's tile entity,
 * settings, window and menu, faces the block it was placed against, and takes the 12x12x1.8
 * panel shape of the original wall model.
 */
public class BlockWallTransferCalculator extends BlockTransferCalculator {

    private static final EnumMap<SccTier, BlockWallTransferCalculator> WALL_FAMILY = new EnumMap<SccTier, BlockWallTransferCalculator>(
        SccTier.class);

    /**
     * Panel box in block coordinates (0..1): minX, minY, minZ, maxX, maxY, maxZ. The north panel
     * is 12 pixels wide and high from [2,2,0.2] to [14,14,2], rotated for the other facings.
     */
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

    public BlockWallTransferCalculator(SccTier tier) {
        super(tier, blockName(tier), false);
        WALL_FAMILY.put(this.tier(), this);
    }

    public static String blockName(SccTier tier) {
        SccTier value = tier == null ? SccTier.BASIC : tier;
        return value == SccTier.BASIC ? "wall_transfer_calculator" : "wall_transfer_calculator_" + value.id();
    }

    public static BlockWallTransferCalculator forTier(SccTier tier) {
        return tier == null ? null : WALL_FAMILY.get(tier);
    }

    @Override
    public Block upgradedBlock(SccTier target) {
        BlockWallTransferCalculator wall = forTier(target);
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
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, java.util.List list,
        Entity collider) {
        double[] box = boxAt(world, x, y, z);
        AxisAlignedBB bounds = CableBoxes.worldBox(box, x, y, z);
        if (mask.intersectsWith(bounds)) {
            list.add(bounds);
        }
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return CableBoxes.worldBox(boxAt(world, x, y, z), x, y, z);
    }

    @Override
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        return getCollisionBoundingBoxFromPool(world, x, y, z);
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        double[] box = boxAt(world, x, y, z);
        setBlockBounds((float) box[0], (float) box[1], (float) box[2], (float) box[3], (float) box[4], (float) box[5]);
    }

    @Override
    public void setBlockBoundsForItemRender() {
        double[] box = panelBox(ForgeDirection.NORTH.ordinal());
        setBlockBounds((float) box[0], (float) box[1], (float) box[2], (float) box[3], (float) box[4], (float) box[5]);
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityTransferCalculator(tier());
    }

    @Override
    public String localizedTooltip() {
        return net.minecraft.util.StatCollector.translateToLocal("scc.tip.wall_transfer_calculator");
    }
}
