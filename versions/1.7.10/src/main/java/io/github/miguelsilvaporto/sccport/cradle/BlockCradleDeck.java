/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Cradle Deck block adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * files star/{CradleDeckBlock,MultiblockDeckBlock}.java and blockstates/cradle_deck.json.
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

/**
 * Deck ring block of the great Stellar Cradles. Metadata: bit 0 formed, bits 1..5 the
 * {@link CradleDeckRules.Spot} ordinal + 1, bit 6 the grand flag.
 */
public class BlockCradleDeck extends Block {

    public static final int META_FORMED = 1;
    public static final int SPOT_SHIFT = 1;
    public static final int SPOT_MASK = 0x1F;
    public static final int META_GRAND = 0x40;
    public static final int META_MASK = 0x7F;

    public BlockCradleDeck() {
        super(Material.iron);
        setHardness(3.0F);
        setResistance(10.0F);
        setStepSound(soundTypeMetal);
        setLightOpacity(0);
        setBlockName("cradle_deck");
        setBlockTextureName(SccPort.MODID + ":cradle/side_deck");
    }

    public static boolean isFormed(int metadata) {
        return (metadata & META_FORMED) != 0;
    }

    public static boolean isGrand(int metadata) {
        return (metadata & META_GRAND) != 0;
    }

    public static CradleDeckRules.Spot spot(int metadata) {
        int stored = (metadata >> SPOT_SHIFT) & SPOT_MASK;
        return CradleDeckRules.Spot.byOrdinal(stored - 1);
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
        if (world != null && isFormed(world.getBlockMetadata(x, y, z))) {
            setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 6.0F / 16.0F, 1.0F);
        } else {
            setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        boolean formed = world != null && world.blockExists(x, y, z) && isFormed(world.getBlockMetadata(x, y, z));
        return AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + (formed ? 6.0D / 16.0D : 1.0D), z + 1.0D);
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
        int[] core = CradleMultiblock.coreForDeck(world, x, y, z);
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
        blockIcon = CradleBlockIcons.get("cradle/side_deck");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int metadata) {
        IIcon icon = CradleBlockIcons.get("cradle/side_deck");
        return icon != null ? icon : blockIcon;
    }
}
