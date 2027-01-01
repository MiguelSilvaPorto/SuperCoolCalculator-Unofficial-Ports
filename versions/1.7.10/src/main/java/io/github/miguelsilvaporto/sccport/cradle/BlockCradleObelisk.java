/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Cradle Obelisk block adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * files star/{CradleObeliskBlock,MultiblockPillarBlock}.java and blockstates/cradle_obelisk.json.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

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
import io.github.miguelsilvaporto.sccport.facade.FacadeLight;

/**
 * Obelisk block on the corners of the great Stellar Cradle decks. Metadata: bit 0 formed,
 * bits 1..2 part (0 single, 1 lower, 2 upper), bit 3 grand.
 */
public class BlockCradleObelisk extends Block {

    public static final int META_FORMED = 1;
    public static final int META_PART_SHIFT = 1;
    public static final int META_PART_MASK = 0x6;
    public static final int META_GRAND = 8;
    public static final int PART_SINGLE = 0;
    public static final int PART_LOWER = 1;
    public static final int PART_UPPER = 2;

    public BlockCradleObelisk() {
        super(Material.iron);
        setHardness(3.0F);
        setResistance(10.0F);
        setStepSound(soundTypeMetal);
        setLightOpacity(0);
        setBlockName("cradle_obelisk");
        setBlockTextureName(SccPort.MODID + ":cradle/obe_shaft");
    }

    public static boolean isFormed(int metadata) {
        return (metadata & META_FORMED) != 0;
    }

    public static boolean isGrand(int metadata) {
        return (metadata & META_GRAND) != 0;
    }

    public static int part(int metadata) {
        return (metadata & META_PART_MASK) >> META_PART_SHIFT;
    }

    public static void arrange(World world, int x, int y, int z, int dy, int height, int reach, boolean formed) {
        if (world == null || !world.blockExists(x, y, z)) {
            return;
        }
        Block block = world.getBlock(x, y, z);
        if (!(block instanceof BlockCradleObelisk)) {
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        int part = height <= 1 ? PART_SINGLE : (dy >= height ? PART_UPPER : PART_LOWER);
        int next;
        if (formed) {
            next = META_FORMED | (part << META_PART_SHIFT) | (reach >= 3 ? META_GRAND : 0);
        } else {
            next = (meta & ~META_FORMED) & 0xF;
        }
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
        setBlockBounds(4.0F / 16.0F, 0.0F, 4.0F / 16.0F, 12.0F / 16.0F, 1.0F, 12.0F / 16.0F);
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return AxisAlignedBB
            .getBoundingBox(x + 4.0D / 16.0D, y, z + 4.0D / 16.0D, x + 12.0D / 16.0D, y + 1.0D, z + 12.0D / 16.0D);
    }

    @Override
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        return getCollisionBoundingBoxFromPool(world, x, y, z);
    }

    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        return isFormed(world.getBlockMetadata(x, y, z)) ? 12 : 0;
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
        int[] core = CradleMultiblock.coreForPillar(world, x, y, z);
        if (core == null) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        return BlockStellarCradle.open(world, core[0], core[1], core[2], player);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        CradleBlockIcons.register(register);
        blockIcon = CradleBlockIcons.get("cradle/obe_shaft");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int metadata) {
        IIcon icon = CradleBlockIcons.get("cradle/obe_shaft");
        return icon != null ? icon : blockIcon;
    }
}
