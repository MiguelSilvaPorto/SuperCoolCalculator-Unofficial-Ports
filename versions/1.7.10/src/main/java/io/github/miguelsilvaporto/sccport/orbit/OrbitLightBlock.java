/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Invisible light block of the Lantern satellite and the optional Little Star light,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/OrbitLightBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.facade.FacadeLight;

/** Level 1..15 lives in the block metadata; invisible, replaceable and never dropped. */
public class OrbitLightBlock extends Block {

    public static final int CHECK_TICKS = 20;

    public OrbitLightBlock() {
        super(Material.circuits);
        setBlockName("orbit_light");
        setHardness(0.0F);
        setResistance(0.0F);
        setLightLevel(12.0F / 15.0F);
        setBlockBounds(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
    }

    public static int light(int metadata) {
        int level = metadata & 15;
        return level < 1 ? 12 : level;
    }

    @Override
    public int getLightValue() {
        return 12;
    }

    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        return light(world.getBlockMetadata(x, y, z));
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
        return -1;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean shouldSideBeRendered(IBlockAccess world, int x, int y, int z, int side) {
        return false;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        // Invisible: no icon is stitched.
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int metadata) {
        return null;
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return null;
    }

    @Override
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        return AxisAlignedBB.getBoundingBox(x, y, z, x, y, z);
    }

    @Override
    public MovingObjectPosition collisionRayTrace(World world, int x, int y, int z, Vec3 start, Vec3 end) {
        return null;
    }

    @Override
    public boolean isReplaceable(IBlockAccess world, int x, int y, int z) {
        return true;
    }

    @Override
    public int quantityDropped(Random random) {
        return 0;
    }

    @Override
    public Item getItemDropped(int metadata, Random random, int fortune) {
        return null;
    }

    @Override
    public int getMobilityFlag() {
        return 1;
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        if (world != null && !world.isRemote) {
            world.scheduleBlockUpdate(x, y, z, this, CHECK_TICKS);
        }
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        if (world == null || world.isRemote) {
            return;
        }
        if (!OrbitLightSupport.lightsHere(world, x, y, z)) {
            world.setBlockToAir(x, y, z);
            FacadeLight.refresh(world, x, y, z);
        } else {
            world.scheduleBlockUpdate(x, y, z, this, CHECK_TICKS);
        }
    }

    @Override
    public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
        return 0;
    }

    @Override
    public boolean hasTileEntity(int metadata) {
        return false;
    }

    @Override
    public TileEntity createTileEntity(World world, int metadata) {
        return null;
    }
}
