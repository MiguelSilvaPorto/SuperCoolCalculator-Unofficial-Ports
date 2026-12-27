/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Item tooltip keys of the wall redstone emitter; Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import net.minecraft.block.Block;

public class ItemWallEmitterBlock extends ItemPartsBlock {

    public ItemWallEmitterBlock(Block block) {
        super(block);
    }

    @Override
    protected String[] tips() {
        return new String[] { "scc.tip.wall_redstone_emitter" };
    }
}
