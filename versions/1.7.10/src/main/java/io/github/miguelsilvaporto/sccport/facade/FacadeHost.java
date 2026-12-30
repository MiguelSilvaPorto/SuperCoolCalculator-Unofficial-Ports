/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Network blocks that can hide inside a facade, as the original FacadeShell/FacadeFaces allowed.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.facade;

import net.minecraft.block.Block;

/** One block tile that can carry a facade look. */
public interface FacadeHost {

    boolean hasFacade();

    Block facadeBlock();

    int facadeMeta();

    /** Stores the look; returns false when the block cannot be covered. */
    boolean setFacade(Block block, int meta);

    void clearFacade();
}
