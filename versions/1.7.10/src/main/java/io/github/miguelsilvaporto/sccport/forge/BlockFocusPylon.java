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

/**
 * Focus Pylon at the four corners above the Star Forge frames, adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), {@code star/FocusPylonBlock.java}. Metadata bit 0 marks a
 * pylon belonging to a formed forge; each pylon adds charge speed and one laser.
 */
public class BlockFocusPylon extends Block {

    public static final int META_FORMED = 1;

    public BlockFocusPylon() {
        super(Material.iron);
        setHardness(2.0F);
        setResistance(10.0F);
        setStepSound(soundTypeMetal);
        setLightLevel(5.0F / 15.0F);
        setLightOpacity(0);
        setBlockName("focus_pylon");
        setBlockTextureName(SccPort.MODID + ":star_forge/crystal");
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
        setBlockBounds(2.0F / 16.0F, 0.0F, 2.0F / 16.0F, 14.0F / 16.0F, 1.0F, 14.0F / 16.0F);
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
        blockIcon = ForgeBlockIcons.forgeCrystal;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int metadata) {
        if (side == 1 || side == 0) {
            return ForgeBlockIcons.forgeCoreLit;
        }
        return ForgeBlockIcons.forgeCrystal;
    }
}
