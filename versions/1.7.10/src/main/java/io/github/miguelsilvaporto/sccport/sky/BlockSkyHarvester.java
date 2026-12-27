/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Block shape and properties adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file de/scc/calculator/star/SkyHarvesterBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sky;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.forge.ForgeBlockIcons;

/** Single Sky Harvester core: an iron base with a tower, formed by two masts above it. */
public class BlockSkyHarvester extends BlockContainer {

    public static final int META_FORMED = 1;

    public BlockSkyHarvester() {
        super(Material.iron);
        setHardness(2.0F);
        // 1.7.10 divides by 5 and multiplies by 3, so 10 gives the original 6.0 resistance.
        setResistance(10.0F);
        setStepSound(soundTypeMetal);
        setLightOpacity(0);
        setLightLevel(6.0F / 15.0F);
        setBlockName("sky_harvester");
        setBlockTextureName(SccPort.MODID + ":star_forge/plate");
    }

    public static boolean isFormed(int metadata) {
        return (metadata & META_FORMED) != 0;
    }

    public static void setFormed(World world, int x, int y, int z, boolean formed) {
        if (world == null || !world.blockExists(x, y, z)) {
            return;
        }
        Block block = world.getBlock(x, y, z);
        if (!(block instanceof BlockSkyHarvester)) {
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        int next = formed ? meta | META_FORMED : meta & ~META_FORMED;
        if (next != meta) {
            world.setBlockMetadataWithNotify(x, y, z, next, 2);
        }
    }

    public static void unform(World world, int x, int y, int z) {
        if (world == null) {
            return;
        }
        if (world.blockExists(x, y, z)) {
            BlockSkyHarvester.setFormed(world, x, y, z, false);
            BlockHarvesterMast.setFormed(world, x, y + 1, z, false);
            BlockHarvesterMast.setFormed(world, x, y + 2, z, false);
            BlockHarvesterMast.setLit(world, x, y + 2, z, false);
        }
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntitySkyHarvester();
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
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
    }

    @SuppressWarnings("unchecked")
    @Override
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List list,
        Entity entity) {
        AxisAlignedBB base = AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + 4.0D / 16.0D, z + 1.0D);
        if (base != null && mask.intersectsWith(base)) {
            list.add(base);
        }
        AxisAlignedBB tower = AxisAlignedBB.getBoundingBox(
            x + 1.5D / 16.0D,
            y + 4.0D / 16.0D,
            z + 1.5D / 16.0D,
            x + 14.5D / 16.0D,
            y + 1.0D,
            z + 14.5D / 16.0D);
        if (tower != null && mask.intersectsWith(tower)) {
            list.add(tower);
        }
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + 4.0D / 16.0D, z + 1.0D);
    }

    @Override
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        return AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + 1.0D, z + 1.0D);
    }

    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        return 6;
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (player == null || world == null || NetworkBlocks.placesPart(player)) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        if (!(world.getTileEntity(x, y, z) instanceof TileEntitySkyHarvester)) {
            return false;
        }
        return open(world, x, y, z, player);
    }

    public static boolean open(World world, int x, int y, int z, EntityPlayer player) {
        if (world == null || player == null) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        if (SccPort.instance != null) {
            player.openGui(SccPort.instance, Sky.GUI_SKY_HARVESTER, world, x, y, z);
        }
        return true;
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        notifyTile(world, x, y, z);
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (world != null && !world.isRemote) {
            notifyTile(world, x, y, z);
        }
    }

    public static void notifyTile(World world, int x, int y, int z) {
        if (world == null || world.isRemote || !world.blockExists(x, y, z)) {
            return;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileEntitySkyHarvester) {
            ((TileEntitySkyHarvester) tile).nudgeSurvey();
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int metadata) {
        if (world != null && !world.isRemote) {
            unform(world, x, y, z);
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof TileEntitySkyHarvester) {
                TileEntitySkyHarvester harvester = (TileEntitySkyHarvester) tile;
                harvester.remove();
                List<ItemStack> drops = harvester.drain();
                for (ItemStack stack : drops) {
                    if (stack == null || stack.stackSize <= 0) {
                        continue;
                    }
                    EntityItem entity = new EntityItem(world, x + 0.5D, y + 0.5D, z + 0.5D, stack);
                    world.spawnEntityInWorld(entity);
                }
            }
        }
        super.breakBlock(world, x, y, z, block, metadata);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        ForgeBlockIcons.register(register);
        blockIcon = ForgeBlockIcons.forgePlate;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int metadata) {
        if (side == 1) {
            return ForgeBlockIcons.forgeTread;
        }
        if (side == 0) {
            return ForgeBlockIcons.forgePlate;
        }
        return ForgeBlockIcons.forgePlate;
    }
}
