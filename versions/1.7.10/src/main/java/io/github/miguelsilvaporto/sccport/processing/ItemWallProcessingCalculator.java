/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Item of the wall Processing Calculator, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/WallProcessingCalculatorBlock.java and the port's wall transfer item.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;

import io.github.miguelsilvaporto.sccport.lang.TooltipLines;

/** Item form of the six wall panel blocks; keeps the panel tooltip and facing on placement. */
public class ItemWallProcessingCalculator extends ItemProcessingCalculator {

    public ItemWallProcessingCalculator(Block block) {
        super(block);
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        TooltipLines.add(tooltip, StatCollector.translateToLocal(BlockWallProcessingCalculator.tooltipKey()));
    }
}
