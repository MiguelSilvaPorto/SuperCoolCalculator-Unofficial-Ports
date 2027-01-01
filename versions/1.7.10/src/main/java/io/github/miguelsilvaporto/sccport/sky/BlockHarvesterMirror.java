/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Mirror deck block adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file de/scc/calculator/star/HarvesterMirrorBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sky;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.forge.ForgeBlockIcons;

/** Deck block of the Big and Huge Sky Harvester; eight or twenty-four of them form the dish. */
public class BlockHarvesterMirror extends Block {

    public static final int META_FORMED = 1;

    public BlockHarvesterMirror() {
        super(Material.iron);
        setHardness(2.0F);
        setResistance(10.0F);
        setStepSound(soundTypeMetal);
        setLightOpacity(0);
        setLightLevel(4.0F / 15.0F);
        setBlockName("harvester_mirror");
        setBlockTextureName(SccPort.MODID + ":star_forge/mirror");
    }

    public static boolean isFormed(int metadata) {
        return (metadata & META_FORMED) != 0;
    }

    public static void setFormed(World world, int x, int y, int z, boolean formed) {
        if (world == null || !world.blockExists(x, y, z)) {
            return;
        }
        if (!(world.getBlock(x, y, z) instanceof BlockHarvesterMirror)) {
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        int next = formed ? meta | META_FORMED : meta & ~META_FORMED;
        if (next != meta) {
            world.setBlockMetadataWithNotify(x, y, z, next, 2);
            io.github.miguelsilvaporto.sccport.storage.NetworkCache.invalidate(world);
        }
    }

    @Override
    public int getRenderType() {
        return SkyRendererIds.RENDER;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        if (world != null && isFormed(world.getBlockMetadata(x, y, z))) {
            setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 4.0F / 16.0F, 1.0F);
        } else {
            setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 12.0F / 16.0F, 1.0F);
        }
    }

    private static AxisAlignedBB box(World world, int x, int y, int z) {
        double height = world != null && world.blockExists(x, y, z) && isFormed(world.getBlockMetadata(x, y, z))
            ? 4.0D / 16.0D
            : 12.0D / 16.0D;
        return AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + height, z + 1.0D);
    }

    @SuppressWarnings("unchecked")
    @Override
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List list,
        Entity entity) {
        AxisAlignedBB collision = box(world, x, y, z);
        if (mask == null || mask.intersectsWith(collision)) {
            list.add(collision);
        }
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return box(world, x, y, z);
    }

    @Override
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        return box(world, x, y, z);
    }

    @Override
    public int damageDropped(int metadata) {
        return 0;
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (player == null || world == null || !isFormed(world.getBlockMetadata(x, y, z))) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        int[] core = GreatHarvester.coreFor(world, x, y, z);
        if (core == null) {
            return false;
        }
        return BlockSkyHarvester.open(world, core[0], core[1], core[2], player);
    }

    public static void notifyNearbyCores(World world, int x, int y, int z) {
        if (world == null || world.isRemote) {
            return;
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                int cx = x + dx;
                int cz = z + dz;
                if (!world.blockExists(cx, y, cz)) {
                    continue;
                }
                if (world.getBlock(cx, y, cz) instanceof BlockSkyHarvester) {
                    BlockSkyHarvester.notifyTile(world, cx, y, cz);
                }
            }
        }
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        notifyNearbyCores(world, x, y, z);
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (world != null && !world.isRemote) {
            notifyNearbyCores(world, x, y, z);
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int metadata) {
        if (world != null && !world.isRemote) {
            notifyNearbyCores(world, x, y, z);
        }
        super.breakBlock(world, x, y, z, block, metadata);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        ForgeBlockIcons.register(register);
        blockIcon = ForgeBlockIcons.forgeMirror;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int metadata) {
        if (side == 1) {
            return isFormed(metadata) ? ForgeBlockIcons.forgeMirrorLit : ForgeBlockIcons.forgeMirror;
        }
        return ForgeBlockIcons.forgePlate;
    }
}
