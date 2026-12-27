/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Tooltip of the Gravity Lift,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), cosmos/GravityLiftBlock.java (appendHoverText).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

public class ItemGravityLift extends ItemBlock {

    public ItemGravityLift(Block block) {
        super(block);
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
        lines.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("scc.lift.tip.1"));
        lines.add(
            EnumChatFormatting.DARK_GRAY
                + StatCollector.translateToLocalFormatted("scc.lift.tip.2", Integer.valueOf(GravityLift.MAX_DISTANCE)));
        lines.add(
            EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocalFormatted(
                "scc.lift.tip.3",
                Integer.valueOf(GravityLift.FE_BASE),
                Integer.valueOf(GravityLift.FE_PER_BLOCK)));
    }
}
