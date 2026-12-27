/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file de/scc/calculator/star/HarvesterMastBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sky;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.forge.ForgeBlockIcons;

/** Tower part of the Sky Harvester; two directly above the core form the harvester. */
public class BlockHarvesterMast extends Block {

    public static final int META_FORMED = 1;
    public static final int META_LIT = 2;

    public BlockHarvesterMast() {
        super(Material.iron);
        setHardness(2.0F);
        // 1.7.10 divides by 5 and multiplies by 3, so 10 gives the original 6.0 resistance.
        setResistance(10.0F);
        setStepSound(soundTypeMetal);
        setLightOpacity(0);
        setBlockName("harvester_mast");
        setBlockTextureName(SccPort.MODID + ":star_forge/steel");
    }

    public static boolean isFormed(int metadata) {
        return (metadata & META_FORMED) != 0;
    }

    public static boolean isLit(int metadata) {
        return (metadata & META_LIT) != 0;
    }

    public static void setFormed(World world, int x, int y, int z, boolean formed) {
        if (world == null || !world.blockExists(x, y, z)) {
            return;
        }
        if (!(world.getBlock(x, y, z) instanceof BlockHarvesterMast)) {
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        int next = formed ? meta | META_FORMED : meta & ~(META_FORMED | META_LIT);
        if (next != meta) {
            world.setBlockMetadataWithNotify(x, y, z, next, 2);
        }
    }

    public static void setLit(World world, int x, int y, int z, boolean lit) {
        if (world == null || !world.blockExists(x, y, z)) {
            return;
        }
        if (!(world.getBlock(x, y, z) instanceof BlockHarvesterMast)) {
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        int next = lit ? meta | META_LIT : meta & ~META_LIT;
        if (next != meta) {
            world.setBlockMetadataWithNotify(x, y, z, next, 2);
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
        setBlockBounds(3.0F / 16.0F, 0.0F, 3.0F / 16.0F, 13.0F / 16.0F, 1.0F, 13.0F / 16.0F);
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return AxisAlignedBB
            .getBoundingBox(x + 3.0D / 16.0D, y, z + 3.0D / 16.0D, x + 13.0D / 16.0D, y + 1.0D, z + 13.0D / 16.0D);
    }

    @Override
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        return getCollisionBoundingBoxFromPool(world, x, y, z);
    }

    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        return world != null && isLit(world.getBlockMetadata(x, y, z)) ? 13 : 0;
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (player == null || world == null) {
            return false;
        }
        if (!isFormed(world.getBlockMetadata(x, y, z))) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        int[] core = coreBelow(world, x, y, z);
        if (core == null) {
            return false;
        }
        return BlockSkyHarvester.open(world, core[0], core[1], core[2], player);
    }

    public static int[] coreBelow(World world, int x, int y, int z) {
        if (world == null) {
            return null;
        }
        for (int drop = 1; drop <= 2; drop++) {
            int cy = y - drop;
            if (!world.blockExists(x, cy, z)) {
                continue;
            }
            if (world.getBlock(x, cy, z) instanceof BlockSkyHarvester) {
                return new int[] { x, cy, z };
            }
        }
        return null;
    }

    public static void notifyCore(World world, int x, int y, int z) {
        if (world == null || world.isRemote) {
            return;
        }
        int[] core = coreBelow(world, x, y, z);
        if (core != null) {
            BlockSkyHarvester.notifyTile(world, core[0], core[1], core[2]);
        }
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        notifyCore(world, x, y, z);
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (world != null && !world.isRemote) {
            notifyCore(world, x, y, z);
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int metadata) {
        if (world != null && !world.isRemote) {
            notifyCore(world, x, y, z);
        }
        super.breakBlock(world, x, y, z, block, metadata);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        ForgeBlockIcons.register(register);
        blockIcon = ForgeBlockIcons.forgeSteel;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int metadata) {
        if (side == 1 || side == 0) {
            return ForgeBlockIcons.forgeTrim;
        }
        return ForgeBlockIcons.forgeSteel;
    }
}
