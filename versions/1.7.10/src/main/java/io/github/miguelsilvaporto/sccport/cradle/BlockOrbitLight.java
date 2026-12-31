/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Invisible orbit light block adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file gear/OrbitLightBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.facade.FacadeLight;

/**
 * Invisible light placed in the ring around a Mini Sun. Metadata is the light level (0..15);
 * a scheduled tick removes it once no lit Mini Sun is within reach.
 */
public class BlockOrbitLight extends Block {

    public static final int CHECK = 20;

    public BlockOrbitLight() {
        super(Material.air);
        setHardness(0.0F);
        setResistance(0.0F);
        setStepSound(soundTypeGlass);
        setLightOpacity(0);
        setBlockName("orbit_light");
        setBlockTextureName("scc_unofficial:cradle/gl_altar");
    }

    @Override
    public int getRenderType() {
        return -1;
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
        setBlockBounds(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
    }

    @Override
    public net.minecraft.util.AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return null;
    }

    @Override
    public net.minecraft.util.AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        return null;
    }

    @Override
    public boolean isReplaceable(IBlockAccess world, int x, int y, int z) {
        return true;
    }

    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        return Math.max(0, Math.min(15, world.getBlockMetadata(x, y, z)));
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        if (world != null && !world.isRemote) {
            world.scheduleBlockUpdate(x, y, z, this, CHECK);
        }
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        if (world == null || world.isRemote) {
            return;
        }
        if (SunLights.lightsHere(world, x, y, z)) {
            world.scheduleBlockUpdate(x, y, z, this, CHECK);
        } else {
            world.setBlockToAir(x, y, z);
            FacadeLight.refresh(world, x, y, z);
        }
    }
}
