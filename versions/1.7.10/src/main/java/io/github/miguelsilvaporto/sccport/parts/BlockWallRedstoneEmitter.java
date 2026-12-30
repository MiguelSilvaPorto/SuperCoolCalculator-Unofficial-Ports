/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Wall-mounted Redstone Emitter panel, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/WallRedstoneEmitterBlock.java, network/WallPanel.java and
 * models/block/wall_redstone_emitter*.json.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.CableBoxes;
import io.github.miguelsilvaporto.sccport.terminal.BlockTerminalPanel;

/** Redstone Emitter as a small wall panel: same settings, signal goes out every direction. */
public class BlockWallRedstoneEmitter extends BlockRedstoneEmitter {

    public static final int META_WALL_LIT = 8;
    public static final double[] MODEL_BOX = { 2, 2, 0.2D, 14, 14, 2 };

    @SideOnly(Side.CLIENT)
    private IIcon iconFront;
    @SideOnly(Side.CLIENT)
    private IIcon iconFrontLit;
    @SideOnly(Side.CLIENT)
    private IIcon iconBack;
    @SideOnly(Side.CLIENT)
    private IIcon iconSideLeft;
    @SideOnly(Side.CLIENT)
    private IIcon iconSideRight;
    @SideOnly(Side.CLIENT)
    private IIcon iconTop;
    @SideOnly(Side.CLIENT)
    private IIcon iconBottom;

    public BlockWallRedstoneEmitter() {
        super();
        setBlockName("wall_redstone_emitter");
        setBlockTextureName(SccPort.MODID + ":wall_redstone_emitter_front");
        setHardness(2.0F);
        setResistance(6.0F);
    }

    @Override
    public boolean litFromMeta(int metadata) {
        return (metadata & META_WALL_LIT) != 0;
    }

    @Override
    public int metaWithLit(int metadata, boolean lit) {
        return lit ? metadata | META_WALL_LIT : metadata & ~META_WALL_LIT;
    }

    @Override
    public int facingFromMeta(int metadata) {
        return facingOf(metadata);
    }

    public static int facingOf(int metadata) {
        return BlockTerminalPanel.facingOf(metadata & 7);
    }

    @Override
    public int onBlockPlaced(World world, int x, int y, int z, int side, float hitX, float hitY, float hitZ,
        int metadata) {
        int facing = side < 0 || side > 5 ? 2 : side;
        return facing & 7;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void registerBlockIcons(IIconRegister register) {
        String prefix = SccPort.MODID + ":";
        iconFront = register.registerIcon(prefix + "wall_redstone_emitter_front");
        iconFrontLit = register.registerIcon(prefix + "wall_redstone_emitter_front_lit");
        iconBack = register.registerIcon(prefix + "terminal_back");
        iconSideLeft = register.registerIcon(prefix + "terminal_side_l");
        iconSideRight = register.registerIcon(prefix + "terminal_side_r");
        iconTop = register.registerIcon(prefix + "terminal_top");
        iconBottom = register.registerIcon(prefix + "terminal_bottom");
        blockIcon = iconFront;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon modelIcon(boolean lit) {
        return lit ? iconFrontLit : iconFront;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon[] rendererIcons(int metadata) {
        return new IIcon[] { iconBottom, iconTop, modelIcon(litFromMeta(metadata)), iconBack, iconSideLeft,
            iconSideRight };
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(int side, int metadata) {
        return iconForWorldSide(side, metadata);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
        return iconForWorldSide(side, world.getBlockMetadata(x, y, z));
    }

    @SideOnly(Side.CLIENT)
    private IIcon iconForWorldSide(int side, int metadata) {
        int modelSide = BlockTerminalPanel.modelSideOf(side, facingOf(metadata));
        switch (modelSide) {
            case 2:
                return modelIcon(litFromMeta(metadata));
            case 3:
                return iconBack;
            case 1:
                return iconTop;
            case 0:
                return iconBottom;
            case 4:
                return iconSideLeft;
            default:
                return iconSideRight;
        }
    }

    private List<double[]> boxes(IBlockAccess world, int x, int y, int z) {
        int meta = world == null ? 0 : world.getBlockMetadata(x, y, z);
        int facing = facingOf(meta);
        return io.github.miguelsilvaporto.sccport.block.CableWires
            .withPlan(CableBoxes.panelBlockBoxes(facing, false, true), this, meta, world, x, y, z);
    }

    @Override
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List list,
        Entity collider) {
        if (list == null) {
            return;
        }
        for (double[] box : boxes(world, x, y, z)) {
            AxisAlignedBB worldBox = CableBoxes.worldBox(box, x, y, z);
            if (mask == null || mask.intersectsWith(worldBox)) {
                list.add(worldBox);
            }
        }
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return null;
    }

    @Override
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        AxisAlignedBB union = CableBoxes.union(boxes(world, x, y, z), x, y, z);
        return union == null ? super.getSelectedBoundingBoxFromPool(world, x, y, z) : union;
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        List<double[]> boxes = boxes(world, x, y, z);
        if (boxes == null || boxes.isEmpty()) {
            setBlockBounds(0.125F, 0.125F, 0.125F, 0.875F, 0.875F, 0.875F);
            return;
        }
        double minX = 1.0D;
        double minY = 1.0D;
        double minZ = 1.0D;
        double maxX = 0.0D;
        double maxY = 0.0D;
        double maxZ = 0.0D;
        for (double[] box : boxes) {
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
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
        ArrayList<ItemStack> drops = new ArrayList<ItemStack>();
        drops.add(
            io.github.miguelsilvaporto.sccport.settings.BlockSettings
                .stackFor(this, world == null ? null : world.getTileEntity(x, y, z)));
        return drops;
    }

    @Override
    public ItemStack getPickBlock(MovingObjectPosition target, World world, int x, int y, int z,
        net.minecraft.entity.player.EntityPlayer player) {
        return io.github.miguelsilvaporto.sccport.settings.BlockSettings
            .stackFor(this, world == null ? null : world.getTileEntity(x, y, z));
    }
}
