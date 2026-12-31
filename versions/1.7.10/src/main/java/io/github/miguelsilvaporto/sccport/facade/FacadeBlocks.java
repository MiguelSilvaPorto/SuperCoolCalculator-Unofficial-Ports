/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Full-block rule adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/Facades.java (canCover, blockFrom).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.facade;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.Material;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.block.BlockCable;

/** Rules for which blocks can be covered by a facade and registry-name helpers. */
public final class FacadeBlocks {

    private FacadeBlocks() {}

    /** True when the block and metadata form a plain full cube without a tile entity or fluid. */
    public static boolean canCover(Block block, int meta) {
        if (block == null || block instanceof BlockCable) {
            return false;
        }
        if (block instanceof BlockLiquid || block instanceof ITileEntityProvider || block.hasTileEntity(meta)) {
            return false;
        }
        Material material = block.getMaterial();
        if (material == null || material == Material.air || material.isLiquid() || material.isReplaceable()) {
            return false;
        }
        return isFullBlockBounds(block);
    }

    public static boolean canCover(Block block) {
        return canCover(block, 0);
    }

    private static boolean isFullBlockBounds(Block block) {
        try {
            return nearZero(block.getBlockBoundsMinX()) && nearZero(block.getBlockBoundsMinY())
                && nearZero(block.getBlockBoundsMinZ())
                && nearOne(block.getBlockBoundsMaxX())
                && nearOne(block.getBlockBoundsMaxY())
                && nearOne(block.getBlockBoundsMaxZ());
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean nearZero(double value) {
        return Math.abs(value) < 0.000001D;
    }

    private static boolean nearOne(double value) {
        return Math.abs(value - 1.0D) < 0.000001D;
    }

    /** The block+meta shown by a block item stack, or null when the stack cannot be a facade. */
    public static FacadeLook lookFromStack(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            return null;
        }
        if (!(stack.getItem() instanceof ItemBlock)) {
            return null;
        }
        Block block = ((ItemBlock) stack.getItem()).field_150939_a;
        int meta = stack.getItemDamage();
        return canCover(block, meta) ? new FacadeLook(block, meta) : null;
    }

    /** Registry name for a block, falling back to its numeric id for unregistered test blocks. */
    public static String nameOf(Block block) {
        if (block == null) {
            return null;
        }
        String name = Block.blockRegistry.getNameForObject(block);
        if (name != null && !name.isEmpty()) {
            return name;
        }
        try {
            return String.valueOf(Block.getIdFromBlock(block));
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static Block blockFromName(String name) {
        if (name == null || name.isEmpty()) {
            return null;
        }
        try {
            Block block = Block.getBlockFromName(name);
            if (block == null || block.getMaterial() == Material.air) {
                return null;
            }
            return block;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Block that the neighbour at this position really shows (facade or itself). */
    public static Block shownBlock(net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        return FacadeGlass.shownBlock(world, x, y, z);
    }

    public static int shownMeta(net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        return FacadeGlass.shownMeta(world, x, y, z);
    }

    public static FacadeLook shownLook(net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        return FacadeGlass.shownLook(world, x, y, z);
    }

    public static boolean isFacadeHost(net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        return FacadeGlass.isFacadeHost(world, x, y, z);
    }
}
