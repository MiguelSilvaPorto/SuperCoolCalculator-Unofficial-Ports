/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Item of the Job Accelerator: stack tooltip from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), x/assets/scc/lang/en_us.json and pt_br.json (scc.tip.job_accelerator).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.accelerator;

import net.minecraft.block.Block;

import io.github.miguelsilvaporto.sccport.parts.ItemPartsBlock;

public class ItemJobAccelerator extends ItemPartsBlock {

    public ItemJobAccelerator(Block block) {
        super(block);
        setHasSubtypes(false);
    }

    @Override
    protected String[] tips() {
        return new String[] { "scc.tip.job_accelerator" };
    }

    @Override
    public int getMetadata(int damage) {
        return 0;
    }
}
