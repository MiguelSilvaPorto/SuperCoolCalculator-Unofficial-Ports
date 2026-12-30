/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Wormhole Gate block item tooltip adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * x/assets/scc/lang and the gate's SccTooltips entry.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import io.github.miguelsilvaporto.sccport.lang.TooltipLines;

/** Block item of the Wormhole Gate with its description tooltip. */
public class ItemWormholeGate extends ItemBlock {

    public ItemWormholeGate(Block block) {
        super(block);
    }

    @Override
    @SuppressWarnings({ "unchecked", "rawtypes" })
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        if (tooltip == null) {
            return;
        }
        String tip = StatCollector.translateToLocal("scc.tip.wormhole_gate");
        if (tip != null && !tip.isEmpty() && !tip.equals("scc.tip.wormhole_gate")) {
            TooltipLines.add(tooltip, EnumChatFormatting.GRAY + tip);
        }
    }
}
