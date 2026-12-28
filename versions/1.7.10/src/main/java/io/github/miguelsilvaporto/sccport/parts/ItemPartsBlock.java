/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Base block item with original tooltips; adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), client/SccTooltips.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import io.github.miguelsilvaporto.sccport.lang.TooltipLines;

public class ItemPartsBlock extends ItemBlock {

    public ItemPartsBlock(Block block) {
        super(block);
    }

    protected String[] tips() {
        return new String[0];
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        if (tooltip == null) {
            return;
        }
        for (String key : tips()) {
            if (key == null) {
                continue;
            }
            String line = StatCollector.translateToLocal(key);
            if (line != null && !line.isEmpty() && !line.equals(key)) {
                TooltipLines.add(tooltip, line);
            }
        }
    }
}
