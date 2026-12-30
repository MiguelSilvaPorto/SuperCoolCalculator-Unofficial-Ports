/*
 * Item of the Transfer Calculator wall panel, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), de/scc/calculator/network/WallTransferCalculatorBlock.java item texts; see
 * licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.block;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;

import io.github.miguelsilvaporto.sccport.lang.TooltipLines;

/** Item form of the six wall panel blocks; keeps the item tooltip of the original panel. */
public class ItemWallTransferCalculator extends ItemTransferCalculator {

    public ItemWallTransferCalculator(Block block) {
        super(block);
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        TooltipLines.add(tooltip, StatCollector.translateToLocal("scc.tip.wall_transfer_calculator"));
    }
}
