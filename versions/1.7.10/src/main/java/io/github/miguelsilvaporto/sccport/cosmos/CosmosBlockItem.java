/*
 * Part of Super Cool Calculator (Unofficial Port).
 * ItemBlock for cosmos blocks, adding their translated tooltip lines.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

/** 1.7.10 puts item tooltips on the item, not on the block. */
public class CosmosBlockItem extends ItemBlock {

    public CosmosBlockItem(Block block) {
        super(block);
    }

    @SuppressWarnings("unchecked")
    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        if (field_150939_a instanceof CosmosTooltip) {
            String[] keys = ((CosmosTooltip) field_150939_a).tooltipKeys();
            if (keys != null) {
                for (String key : keys) {
                    if (key != null) {
                        tooltip.add(EnumChatFormatting.GRAY + CosmosText.tr(key, ""));
                    }
                }
            }
        }
    }
}
