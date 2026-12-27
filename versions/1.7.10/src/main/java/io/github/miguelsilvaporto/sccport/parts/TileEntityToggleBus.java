/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Toggle Bus conduction rule adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/ToggleBusBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.storage.ConductiveNode;

/** Cable tile of the Toggle Bus; stops conducting while powered. */
public class TileEntityToggleBus extends TileEntityCable implements ConductiveNode {

    public TileEntityToggleBus() {
        super(true);
    }

    @Override
    public boolean conducts() {
        if (worldObj == null) {
            return true;
        }
        try {
            if (!worldObj.blockExists(xCoord, yCoord, zCoord)) {
                return true;
            }
            return BlockToggleBus.conductsMeta(worldObj.getBlockMetadata(xCoord, yCoord, zCoord));
        } catch (Throwable ignored) {
            return true;
        }
    }
}
