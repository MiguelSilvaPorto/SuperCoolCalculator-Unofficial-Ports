package io.github.miguelsilvaporto.sccport.forge;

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
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.crafter.BlockCalculationCrafter;
import io.github.miguelsilvaporto.sccport.crafter.BlockCrafterLattice;
import io.github.miguelsilvaporto.sccport.crafter.BlockCrafterSpire;
import io.github.miguelsilvaporto.sccport.sky.BlockSkyHarvester;
import io.github.miguelsilvaporto.sccport.sky.BlockStarQuarry;

/**
 * One of the eight Star Forge Frame blocks around the core, adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX), {@code star/StarForgeFrameBlock.java}. Metadata bit 0 is formed;
 * a formed frame is a 5/16 high platform and lets cables pass to the forge.
 */
public class BlockStarForgeFrame extends Block {

    public static final int META_FORMED = 1;

    public BlockStarForgeFrame() {
        super(Material.iron);
        setHardness(2.0F);
        setResistance(10.0F);
        setStepSound(soundTypeMetal);
        setLightOpacity(0);
        setBlockName("star_forge_frame");
        setBlockTextureName(SccPort.MODID + ":star_forge/plate");
    }

    /**
     * A formed frame shows a cable port toward a cable or another part of a network, as {@code linked} of the
     * original; never toward its own frames and pylons or toward another structure.
     */
    public static boolean hasPortTo(Block neighbour) {
        return NetworkBlocks.isNetworkBlock(neighbour) && !(neighbour instanceof BlockSkyHarvester)
            && !(neighbour instanceof BlockStarQuarry)
            && !(neighbour instanceof BlockCalculationCrafter)
            && !(neighbour instanceof BlockCrafterLattice)
            && !(neighbour instanceof BlockCrafterSpire);
    }

    public static boolean isFormed(int metadata) {
        return (metadata & META_FORMED) != 0;
    }

    @Override
    public int getRenderType() {
        return ForgeRendererIds.RENDER;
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
        if (isFormed(world.getBlockMetadata(x, y, z))) {
            setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 5.0F / 16.0F, 1.0F);
        } else {
            setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        float height = isFormed(world.getBlockMetadata(x, y, z)) ? 5.0F : 16.0F;
        return AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + height / 16.0D, z + 1.0D);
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
        int[] core = BlockStarForge.coreNear(world, x, y, z);
        if (core == null) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        return BlockStarForge.open(world, core[0], core[1], core[2], player);
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        TileEntityStarForge.notifyCore(world, x, y, z);
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int metadata) {
        TileEntityStarForge.notifyCore(world, x, y, z);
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
            return ForgeBlockIcons.forgePlate;
        }
        if (side == 0) {
            return ForgeBlockIcons.forgeTread;
        }
        return ForgeBlockIcons.forgeSteel;
    }
}
