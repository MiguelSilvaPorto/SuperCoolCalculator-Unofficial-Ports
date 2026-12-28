/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Item-carried block settings/inventory NBT for the Wrench, adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX), WrenchItem.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

/** Stores a block entity's NBT on its item so dismantling keeps settings and contents. */
public final class PartBlockData {

    public static final String KEY = "scc_parts:be";

    private PartBlockData() {}

    /** True when the item carries legacy whole-tile data under {@link #KEY}. */
    public static boolean hasLegacy(ItemStack stack) {
        return tagOf(stack) != null;
    }

    public static NBTTagCompound capture(TileEntity tile) {
        if (tile == null) {
            return null;
        }
        NBTTagCompound data = new NBTTagCompound();
        try {
            tile.writeToNBT(data);
        } catch (Throwable ignored) {
            return null;
        }
        data.removeTag("x");
        data.removeTag("y");
        data.removeTag("z");
        data.removeTag("id");
        return data;
    }

    /** Creates the block item with the tile's complete NBT attached. */
    public static ItemStack withTile(Block block, TileEntity tile) {
        ItemStack stack = new ItemStack(block, 1, 0);
        NBTTagCompound data = capture(tile);
        if (data != null) {
            NBTTagCompound container = new NBTTagCompound();
            container.setTag(KEY, data);
            stack.setTagCompound(container);
        }
        return stack;
    }

    /** Returns a copy of the stored block entity NBT, or null when the stack carries none. */
    public static NBTTagCompound tagOf(ItemStack stack) {
        if (stack == null || !stack.hasTagCompound()) {
            return null;
        }
        NBTTagCompound container = stack.getTagCompound();
        if (container == null || !container.hasKey(KEY, 10)) {
            return null;
        }
        return (NBTTagCompound) container.getCompoundTag(KEY)
            .copy();
    }

    /** Restores stored NBT into a tile entity, keeping its world coordinates. */
    public static boolean restore(TileEntity tile, NBTTagCompound data) {
        if (tile == null || data == null) {
            return false;
        }
        int x = tile.xCoord;
        int y = tile.yCoord;
        int z = tile.zCoord;
        try {
            tile.readFromNBT((NBTTagCompound) data.copy());
            tile.xCoord = x;
            tile.yCoord = y;
            tile.zCoord = z;
            tile.markDirty();
            return true;
        } catch (Throwable ignored) {
            tile.xCoord = x;
            tile.yCoord = y;
            tile.zCoord = z;
            return false;
        }
    }
}
