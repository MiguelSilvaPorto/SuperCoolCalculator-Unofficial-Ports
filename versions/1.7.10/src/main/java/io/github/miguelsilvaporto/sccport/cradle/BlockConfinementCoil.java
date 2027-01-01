/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Confinement Coil block adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file star/ConfinementCoilBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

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
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.facade.FacadeLight;

/** One of the four coils on top of the frame corners of a small Stellar Cradle. */
public class BlockConfinementCoil extends Block {

    public static final int META_FORMED = 1;

    public BlockConfinementCoil() {
        super(Material.iron);
        setHardness(3.0F);
        setResistance(10.0F);
        setStepSound(soundTypeMetal);
        setLightOpacity(0);
        setBlockName("confinement_coil");
        setBlockTextureName(SccPort.MODID + ":stellar_cradle/winding");
    }

    public static boolean isFormed(int metadata) {
        return (metadata & META_FORMED) != 0;
    }

    public static void setFormed(World world, int x, int y, int z, boolean formed) {
        if (world == null || !world.blockExists(x, y, z)) {
            return;
        }
        Block block = world.getBlock(x, y, z);
        if (!(block instanceof BlockConfinementCoil)) {
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        int next = formed ? meta | META_FORMED : meta & ~META_FORMED;
        if (next != meta) {
            world.setBlockMetadataWithNotify(x, y, z, next, 2);
            FacadeLight.refresh(world, x, y, z);
        }
    }

    @Override
    public int getRenderType() {
        return CradleRendererIds.RENDER;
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
        setBlockBounds(2.0F / 16.0F, 0.0F, 2.0F / 16.0F, 14.0F / 16.0F, 1.0F, 14.0F / 16.0F);
    }

    private static void addBox(List list, AxisAlignedBB mask, double minX, double minY, double minZ, double maxX,
        double maxY, double maxZ) {
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(minX, minY, minZ, maxX, maxY, maxZ);
        if (mask == null || mask.intersectsWith(box)) {
            list.add(box);
        }
    }

    @SuppressWarnings("unchecked")
    @Override
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List list,
        Entity entity) {
        addBox(
            list,
            mask,
            x + 2.0D / 16.0D,
            y,
            z + 2.0D / 16.0D,
            x + 14.0D / 16.0D,
            y + 3.0D / 16.0D,
            z + 14.0D / 16.0D);
        addBox(
            list,
            mask,
            x + 5.0D / 16.0D,
            y + 3.0D / 16.0D,
            z + 5.0D / 16.0D,
            x + 11.0D / 16.0D,
            y + 1.0D,
            z + 11.0D / 16.0D);
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return AxisAlignedBB
            .getBoundingBox(x + 2.0D / 16.0D, y, z + 2.0D / 16.0D, x + 14.0D / 16.0D, y + 1.0D, z + 14.0D / 16.0D);
    }

    @Override
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        return getCollisionBoundingBoxFromPool(world, x, y, z);
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (player == null || world == null || NetworkBlocks.placesPart(player)) {
            return false;
        }
        if (!isFormed(world.getBlockMetadata(x, y, z))) {
            return false;
        }
        int[] core = CradleMultiblock.coreNear(world, x, y, z);
        if (core == null) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        return BlockStellarCradle.open(world, core[0], core[1], core[2], player);
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int metadata) {
        if (world != null && !world.isRemote) {
            int[] core = CradleMultiblock.coreNear(world, x, y, z);
            if (core != null) {
                BlockStellarCradle.notifyTile(world, core[0], core[1], core[2]);
            }
        }
        super.breakBlock(world, x, y, z, block, metadata);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        CradleBlockIcons.register(register);
        blockIcon = CradleBlockIcons.get("stellar_cradle/winding");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int metadata) {
        IIcon icon = CradleBlockIcons.get("stellar_cradle/winding");
        return icon != null ? icon : blockIcon;
    }
}
