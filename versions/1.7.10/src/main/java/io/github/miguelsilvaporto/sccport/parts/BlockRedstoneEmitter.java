/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Redstone emitter block, textures and shapes adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), network/RedstoneEmitterBlock.java and models/block/redstone_emitter*.json.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.settings.SettingsBlockContainer;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;

/** Calculated Redstone Emitter: emits 15 while stock crosses the configured threshold. */
public class BlockRedstoneEmitter extends SettingsBlockContainer {

    public static final int META_LIT = 1;

    /** The 13 boxes of the original redstone_emitter.json model, in model pixels. */
    public static final double[][] MODEL_BOXES = { { 3, 3, 3, 5, 13, 5 }, { 5, 3, 3, 11, 5, 5 }, { 3, 3, 5, 5, 5, 11 },
        { 3, 3, 11, 5, 13, 13 }, { 5, 3, 11, 11, 5, 13 }, { 3, 11, 5, 5, 13, 11 }, { 11, 3, 3, 13, 13, 5 },
        { 5, 11, 3, 11, 13, 5 }, { 11, 3, 5, 13, 5, 11 }, { 11, 3, 11, 13, 13, 13 }, { 5, 11, 11, 11, 13, 13 },
        { 11, 11, 5, 13, 13, 11 }, { 4, 4, 4, 12, 12, 12 } };

    @SideOnly(Side.CLIENT)
    private IIcon iconOff;
    @SideOnly(Side.CLIENT)
    private IIcon iconLit;

    public BlockRedstoneEmitter() {
        super(Material.iron);
        setHardness(2.0F);
        setResistance(6.0F);
        setStepSound(soundTypeMetal);
        setBlockName("redstone_emitter");
        setBlockTextureName(SccPort.MODID + ":redstone_emitter");
        setLightOpacity(0);
    }

    public boolean litFromMeta(int metadata) {
        return (metadata & META_LIT) != 0;
    }

    public int metaWithLit(int metadata, boolean lit) {
        return lit ? metadata | META_LIT : metadata & ~META_LIT;
    }

    public int facingFromMeta(int metadata) {
        return 2;
    }

    public static boolean isEmitterLit(IBlockAccess world, int x, int y, int z, int metadata) {
        net.minecraft.block.Block block = world.getBlock(x, y, z);
        if (block instanceof BlockRedstoneEmitter) {
            return ((BlockRedstoneEmitter) block).litFromMeta(metadata);
        }
        return (metadata & META_LIT) != 0;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void registerBlockIcons(IIconRegister register) {
        String prefix = SccPort.MODID + ":";
        iconOff = register.registerIcon(prefix + "redstone_emitter");
        iconLit = register.registerIcon(prefix + "redstone_emitter_lit");
        blockIcon = iconOff;
    }

    @SideOnly(Side.CLIENT)
    public IIcon modelIcon(boolean lit) {
        return lit ? iconLit : iconOff;
    }

    @SideOnly(Side.CLIENT)
    public IIcon[] rendererIcons(int metadata) {
        IIcon icon = modelIcon(litFromMeta(metadata));
        return new IIcon[] { icon, icon, icon, icon, icon, icon };
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(int side, int metadata) {
        return modelIcon(litFromMeta(metadata));
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
        int metadata = world.getBlockMetadata(x, y, z);
        net.minecraft.block.Block block = world.getBlock(x, y, z);
        if (block instanceof BlockRedstoneEmitter) {
            return ((BlockRedstoneEmitter) block).modelIcon(((BlockRedstoneEmitter) block).litFromMeta(metadata));
        }
        return getIcon(side, metadata);
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityRedstoneEmitter();
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public int getRenderType() {
        return PartsRendererIds.emitter;
    }

    @Override
    public int getRenderBlockPass() {
        return 0;
    }

    @Override
    public int getLightOpacity() {
        return 0;
    }

    @Override
    public boolean canProvidePower() {
        return true;
    }

    @Override
    public int isProvidingWeakPower(IBlockAccess world, int x, int y, int z, int side) {
        try {
            int metadata = world.getBlockMetadata(x, y, z);
            net.minecraft.block.Block block = world.getBlock(x, y, z);
            boolean lit = block instanceof BlockRedstoneEmitter ? ((BlockRedstoneEmitter) block).litFromMeta(metadata)
                : (metadata & META_LIT) != 0;
            return lit ? 15 : 0;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    @Override
    public int isProvidingStrongPower(IBlockAccess world, int x, int y, int z, int side) {
        return isProvidingWeakPower(world, x, y, z, side);
    }

    @Override
    public boolean shouldCheckWeakPower(IBlockAccess world, int x, int y, int z, int side) {
        return false;
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        if (world != null && !world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, net.minecraft.block.Block neighbour) {
        if (world != null && !world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, net.minecraft.block.Block block, int metadata) {
        super.breakBlock(world, x, y, z, block, metadata);
        if (world != null && !world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (player == null || world == null || NetworkBlocks.placesPart(player) || player.isSneaking()) {
            return false;
        }
        if (player.getCurrentEquippedItem() != null) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        if (!(world.getTileEntity(x, y, z) instanceof TileEntityRedstoneEmitter)) {
            return false;
        }
        player.openGui(PartsMod.instance, PartsMod.GUI_EMITTER, world, x, y, z);
        return true;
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
    public ItemStack getPickBlock(MovingObjectPosition target, World world, int x, int y, int z, EntityPlayer player) {
        return new ItemStack(this, 1, 0);
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        setBlockBounds(3.0F / 16.0F, 3.0F / 16.0F, 3.0F / 16.0F, 13.0F / 16.0F, 13.0F / 16.0F, 13.0F / 16.0F);
    }

    @Override
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List list,
        Entity collider) {
        if (list == null) {
            return;
        }
        for (double[] box : MODEL_BOXES) {
            AxisAlignedBB worldBox = AxisAlignedBB.getBoundingBox(
                x + box[0] / 16.0D,
                y + box[1] / 16.0D,
                z + box[2] / 16.0D,
                x + box[3] / 16.0D,
                y + box[4] / 16.0D,
                z + box[5] / 16.0D);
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
        return AxisAlignedBB.getBoundingBox(
            x + 3.0D / 16.0D,
            y + 3.0D / 16.0D,
            z + 3.0D / 16.0D,
            x + 13.0D / 16.0D,
            y + 13.0D / 16.0D,
            z + 13.0D / 16.0D);
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, x, y, z, placer, stack);
        if (world != null && !world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }
}
