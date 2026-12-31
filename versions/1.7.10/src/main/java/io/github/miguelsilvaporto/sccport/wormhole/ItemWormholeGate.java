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
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.lang.TooltipLines;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;

/** Block item of the Wormhole Gate with its description tooltip. */
public class ItemWormholeGate extends ItemBlock {

    public ItemWormholeGate(Block block) {
        super(block);
    }

    @Override
    public boolean placeBlockAt(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ, int metadata) {
        if (!SccSecurity.checkJoin(player, world, x, y, z)) {
            return false;
        }
        return super.placeBlockAt(stack, player, world, x, y, z, side, hitX, hitY, hitZ, metadata);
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
