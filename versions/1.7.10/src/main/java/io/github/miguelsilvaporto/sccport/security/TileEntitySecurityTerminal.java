/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Standalone Security Terminal tile, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/SecurityTerminalBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.security;

import net.minecraft.tileentity.TileEntity;

/** The standalone Security Terminal has no contents of its own; the controller holds the rights. */
public class TileEntitySecurityTerminal extends TileEntity {

    @Override
    public boolean canUpdate() {
        return false;
    }
}
