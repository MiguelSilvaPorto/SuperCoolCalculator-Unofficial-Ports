/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Invisible orbit light block adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * gear/OrbitLightBlock.java. Metadata 1..15 is the light level.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.ArrayList;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/** No collision, no drops and no item; removes itself when no light source is left. */
public class BlockOrbitLight extends Block {

    public BlockOrbitLight() {
        super(Material.air);
        setBlockName("orbit_light");
        setHardness(0.0F);
        setResistance(0.0F);
        setLightOpacity(0);
        setBlockBounds(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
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
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        return Math.max(1, Math.min(15, world.getBlockMetadata(x, y, z)));
    }

    @Override
    public int getLightValue() {
        return 12;
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return null;
    }

    @Override
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        return null;
    }

    @Override
    public boolean canCollideCheck(int metadata, boolean hitIfLiquid) {
        return false;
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
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
        return new ArrayList<ItemStack>();
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        if (world != null && !world.isRemote) {
            world.scheduleBlockUpdate(x, y, z, this, 20);
        }
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        if (world == null || world.isRemote) {
            return;
        }
        if (!OrbitLights.lightsHere(world, x, y, z)) {
            world.setBlockToAir(x, y, z);
        } else {
            world.scheduleBlockUpdate(x, y, z, this, 20);
        }
    }
}
