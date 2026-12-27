/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server-side seam over a shared crafting grid, following Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/CraftingTerminalBlockEntity.java and TerminalMenu.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.entity.player.EntityPlayer;

/** Server-only access to one crafting grid host (block, panel, cable part or item). */
public interface CraftingGridAccess {

    CraftingGridState gridState();

    boolean playerCanUse(EntityPlayer player);

    void gridChanged();
}
