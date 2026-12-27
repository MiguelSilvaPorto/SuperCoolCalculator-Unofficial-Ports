/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Item tooltip keys of the Destructor.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import net.minecraft.block.Block;

public class ItemDestructorBlock extends ItemPartsBlock {

    public ItemDestructorBlock(Block block) {
        super(block);
    }

    @Override
    protected String[] tips() {
        return new String[] { "scc.tip.destructor" };
    }
}
