/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Item form of the Interface with its original tooltips; adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX), client/SccTooltips.java and network/InterfaceBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import net.minecraft.block.Block;
import net.minecraft.util.StatCollector;

public class ItemInterfaceBlock extends ItemPartsBlock {

    public ItemInterfaceBlock(Block block) {
        super(block);
    }

    @Override
    protected String[] tips() {
        return new String[] { "scc.tip.interface", "scc.tip.interface.whole" };
    }
}
