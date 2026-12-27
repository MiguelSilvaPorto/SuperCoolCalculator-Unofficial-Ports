/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Item tooltip keys of the Toggle Bus; Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import net.minecraft.block.Block;

public class ItemToggleBusBlock extends ItemPartsBlock {

    public ItemToggleBusBlock(Block block) {
        super(block);
    }

    @Override
    protected String[] tips() {
        return new String[] { "scc.tip.toggle_bus" };
    }
}
