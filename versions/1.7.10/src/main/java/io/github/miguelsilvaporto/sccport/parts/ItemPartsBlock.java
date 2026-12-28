/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Base block item with original tooltips; adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), client/SccTooltips.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;

public class ItemPartsBlock extends ItemBlock {

    public ItemPartsBlock(Block block) {
        super(block);
    }

    protected String[] tips() {
        return new String[0];
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        NBTTagCompound saved = PartBlockData.tagOf(stack);
        boolean replaceable = world != null && world.getBlock(x, y, z)
            .isReplaceable(world, x, y, z);
        boolean placed = super.onItemUse(stack, player, world, x, y, z, side, hitX, hitY, hitZ);
        if (placed && world != null && !world.isRemote) {
            PlayerItems.changed(player);
        }
        if (!placed || saved == null || world == null || world.isRemote) {
            return placed;
        }
        ForgeDirection direction = side >= 0 && side < 6 ? ForgeDirection.getOrientation(side) : ForgeDirection.UP;
        int px = replaceable ? x : x + direction.offsetX;
        int py = replaceable ? y : y + direction.offsetY;
        int pz = replaceable ? z : z + direction.offsetZ;
        try {
            TileEntity tile = world.getTileEntity(px, py, pz);
            if (tile == null && field_150939_a instanceof net.minecraft.block.ITileEntityProvider) {
                tile = ((net.minecraft.block.ITileEntityProvider) field_150939_a)
                    .createNewTileEntity(world, world.getBlockMetadata(px, py, pz));
                if (tile != null) {
                    tile.xCoord = px;
                    tile.yCoord = py;
                    tile.zCoord = pz;
                    world.setTileEntity(px, py, pz, tile);
                }
            }
            if (tile != null && PartBlockData.restore(tile, saved)) {
                world.markBlockForUpdate(px, py, pz);
                NetworkCache.invalidate(world);
            }
        } catch (Throwable ignored) {
            // The block is placed; a broken saved tag never loses the block itself.
        }
        return true;
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        if (tooltip == null) {
            return;
        }
        for (String key : tips()) {
            if (key == null) {
                continue;
            }
            String line = StatCollector.translateToLocal(key);
            if (line != null && !line.isEmpty() && !line.equals(key)) {
                tooltip.add(line);
            }
        }
    }
}
