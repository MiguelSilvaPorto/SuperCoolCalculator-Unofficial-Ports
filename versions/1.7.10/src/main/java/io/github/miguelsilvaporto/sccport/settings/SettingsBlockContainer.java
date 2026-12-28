/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Shared block base: drops the block item while its tile still exists and restores settings on placement.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.settings;

import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

public abstract class SettingsBlockContainer extends BlockContainer {

    protected SettingsBlockContainer(Material material) {
        super(material);
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, x, y, z, placer, stack);
        if (world == null || world.isRemote || stack == null) {
            return;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile == null) {
            return;
        }
        BlockSettings.restore(tile, stack);
        restoreItemContents(tile, stack);
    }

    /**
     * Restores non-settings content that a particular block's item carries (vault store, carried
     * energy/upgrade run). Plain settings do not come through here.
     */
    protected void restoreItemContents(TileEntity tile, ItemStack stack) {}

    /**
     * Whether breaking this block should drop its block item. Creative players normally get no
     * block item; a vault with a store is the exception because the store lives in the item.
     */
    protected boolean shouldDropBlockItem(World world, EntityPlayer player, int x, int y, int z, boolean willHarvest,
        TileEntity tile) {
        return player == null || player.capabilities == null || !player.capabilities.isCreativeMode;
    }

    @Override
    public boolean removedByPlayer(World world, EntityPlayer player, int x, int y, int z, boolean willHarvest) {
        if (world != null && !world.isRemote) {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (shouldDropBlockItem(world, player, x, y, z, willHarvest, tile)) {
                dropBlockAsItem(world, x, y, z, world.getBlockMetadata(x, y, z), 0);
            }
        }
        return super.removedByPlayer(world, player, x, y, z, willHarvest);
    }

    @Override
    public void harvestBlock(World world, EntityPlayer player, int x, int y, int z, int meta) {
        // removedByPlayer already dropped the item while the tile entity existed.
    }
}
