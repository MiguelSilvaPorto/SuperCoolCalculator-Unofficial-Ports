/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Grid storage adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/CraftingTerminalBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

/** Tile entity of the Crafting Terminal; stores the shared 3x3 grid and its patterns. */
public class TileEntityCraftingTerminal extends TileEntity {

    private final CraftingGridState grid = new CraftingGridState();

    public CraftingGridState gridState() {
        return grid;
    }

    public void markGridChanged() {
        markDirty();
    }

    public void dropGrid(World world, int x, int y, int z) {
        CraftingDrops.drop(world, x, y, z, grid.drainAndForgetPatterns());
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        NBTTagCompound gridTag = new NBTTagCompound();
        grid.writeToNBT(gridTag);
        tag.setTag("GridState", gridTag);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        if (tag != null && tag.hasKey("GridState", 10)) {
            grid.readFromNBT(tag.getCompoundTag("GridState"));
        }
    }

    @Override
    public boolean canUpdate() {
        return false;
    }

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
