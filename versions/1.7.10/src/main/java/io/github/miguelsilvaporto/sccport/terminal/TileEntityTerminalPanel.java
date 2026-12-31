/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Tile entity of a Terminal Panel adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/CraftingTerminalBlockEntity.java and WallCraftingTerminalBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

/** Standalone wall Terminal Panel; holds the crafting grid for the crafting variant. */
public class TileEntityTerminalPanel extends TileEntity {

    private boolean crafting;
    private final CraftingGridState grid = new CraftingGridState();

    public TileEntityTerminalPanel() {}

    public TileEntityTerminalPanel(boolean crafting) {
        this.crafting = crafting;
    }

    public boolean crafting() {
        return crafting;
    }

    public void setCrafting(boolean crafting) {
        this.crafting = crafting;
    }

    public CraftingGridState gridState() {
        return crafting ? grid : null;
    }

    public void markGridChanged() {
        markDirty();
    }

    public void dropGrid(World world, int x, int y, int z) {
        if (crafting) {
            CraftingDrops.drop(world, x, y, z, grid.drainAndForgetPatterns());
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setBoolean("Crafting", crafting);
        if (crafting) {
            NBTTagCompound gridTag = new NBTTagCompound();
            grid.writeToNBT(gridTag);
            tag.setTag("GridState", gridTag);
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        if (tag == null) {
            return;
        }
        if (tag.hasKey("Crafting")) {
            crafting = tag.getBoolean("Crafting");
        }
        if (crafting && tag.hasKey("GridState", 10)) {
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
