package io.github.miguelsilvaporto.sccport.forge;

import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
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

/**
 * Core block of the Star Forge multiblock, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), {@code star/StarForgeBlock.java}. Metadata bit 0 is formed, bit 1 is lit while
 * charging; light is 8 when idle and 15 while charging.
 */
public class BlockStarForge extends BlockContainer {

    public static final int META_FORMED = 1;
    public static final int META_LIT = 2;

    public BlockStarForge() {
        super(Material.iron);
        setHardness(2.0F);
        setResistance(10.0F);
        setStepSound(soundTypeMetal);
        setLightOpacity(0);
        setLightLevel(8.0F / 15.0F);
        setBlockName("star_forge");
        setBlockTextureName(SccPort.MODID + ":star_forge/core");
    }

    public static boolean isFormed(int metadata) {
        return (metadata & META_FORMED) != 0;
    }

    public static boolean isLit(int metadata) {
        return (metadata & META_LIT) != 0;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityStarForge();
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
            setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 9.0F / 16.0F, 1.0F);
        } else {
            setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 11.0F / 16.0F, 1.0F);
        }
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        float height = isFormed(world.getBlockMetadata(x, y, z)) ? 9.0F : 11.0F;
        return AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + height / 16.0D, z + 1.0D);
    }

    @Override
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        return getCollisionBoundingBoxFromPool(world, x, y, z);
    }

    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        return isLit(world.getBlockMetadata(x, y, z)) ? 15 : 8;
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
        if (!(world.getTileEntity(x, y, z) instanceof TileEntityStarForge)) {
            return false;
        }
        return open(world, x, y, z, player);
    }

    static boolean open(World world, int x, int y, int z, EntityPlayer player) {
        if (world == null || player == null) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        if (SccPort.instance != null) {
            player.openGui(SccPort.instance, SccPort.GUI_STAR_FORGE, world, x, y, z);
        }
        return true;
    }

    /** Finds the core within one block below and one block sideways of a frame or pylon. */
    public static int[] coreNear(World world, int x, int y, int z) {
        if (world == null) {
            return null;
        }
        for (int dy = 0; dy >= -1; dy--) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int cx = x + dx;
                    int cy = y + dy;
                    int cz = z + dz;
                    if (!world.blockExists(cx, cy, cz)) {
                        continue;
                    }
                    if (world.getBlock(cx, cy, cz) instanceof BlockStarForge) {
                        return new int[] { cx, cy, cz };
                    }
                }
            }
        }
        return null;
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        if (world != null && !world.isRemote) {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof TileEntityStarForge) {
                ((TileEntityStarForge) tile).nudgeSurvey();
            }
        }
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (world != null && !world.isRemote) {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof TileEntityStarForge) {
                ((TileEntityStarForge) tile).nudgeSurvey();
            }
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int metadata) {
        if (world != null && !world.isRemote) {
            TileEntityStarForge.unform(world, x, y, z);
        }
        TileEntity tile = world == null ? null : world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityStarForge) {
            List<ItemStack> drops = ((TileEntityStarForge) tile).drain();
            if (world != null && !world.isRemote) {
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
        blockIcon = ForgeBlockIcons.forgeCore;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int metadata) {
        if (side == 1) {
            return ForgeBlockIcons.forgePlate;
        }
        if (side == 0) {
            return ForgeBlockIcons.forgeSteel;
        }
        return ForgeBlockIcons.forgeCore;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void randomDisplayTick(World world, int x, int y, int z, Random random) {
        if (!isLit(world.getBlockMetadata(x, y, z)) || random.nextInt(2) != 0) {
            return;
        }
        double px = x + 0.5D + (random.nextDouble() - 0.5D) * 0.7D;
        double py = y + 1.1D + random.nextDouble() * 0.4D;
        double pz = z + 0.5D + (random.nextDouble() - 0.5D) * 0.7D;
        world.spawnParticle(random.nextInt(3) == 0 ? "portal" : "enchantmenttable", px, py, pz, 0.0D, 0.12D, 0.0D);
    }
}
