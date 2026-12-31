package io.github.miguelsilvaporto.sccport.block;

import net.minecraft.tileentity.TileEntity;

/** Tile entity for the Storage Terminal. The terminal itself stores no items. */
public class TileEntityStorageTerminal extends TileEntity {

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
