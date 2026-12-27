package io.github.miguelsilvaporto.sccport.block;

import net.minecraft.tileentity.TileEntity;

/** Tile entity for the Storage Hub. The hub itself stores no items. */
public class TileEntityStorageHub extends TileEntity {

    @Override
    public boolean canUpdate() {
        return false;
    }
}
