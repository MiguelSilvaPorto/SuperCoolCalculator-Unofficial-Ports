/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Block item of the Energizing Socket with the original tooltip.
 */
package io.github.miguelsilvaporto.sccport.tools;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

/** ItemBlock for the socket; displays scc.tip.energizing_socket. */
public final class ItemEnergizingSocket extends ItemBlock {

    public ItemEnergizingSocket(Block block) {
        super(block);
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        if (tooltip != null) {
            tooltip.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("scc.tip.energizing_socket"));
        }
    }
}
