package io.github.miguelsilvaporto.sccport.block;

import net.minecraft.tileentity.TileEntity;

/** Tile entity for the Storage Terminal. The terminal itself stores no items. */
public class TileEntityStorageTerminal extends TileEntity {

    @Override
    public boolean canUpdate() {
        return false;
    }
}
