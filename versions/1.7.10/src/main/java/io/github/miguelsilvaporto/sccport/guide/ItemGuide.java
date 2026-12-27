/*
 * Part of Super Cool Calculator (Unofficial Port).
 * The SCC Manual item, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), network/GuideItem.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.guide;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;

public class ItemGuide extends Item {

    public ItemGuide() {
        setMaxStackSize(1);
        setUnlocalizedName("guide");
        setTextureName(SccPort.MODID + ":guide");
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (stack != null && world != null && !world.isRemote && player instanceof EntityPlayerMP) {
            GuideNetwork.sendOpen((EntityPlayerMP) player, "", "");
        }
        return stack;
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        if (tooltip == null) {
            return;
        }
        String line = GuideText.tr("scc.guide.item.tip");
        if (!line.isEmpty()) {
            tooltip.add(EnumChatFormatting.GRAY + line);
        }
        String hint = GuideText.tr("scc.guide.item.tooltip_search");
        if (!hint.isEmpty()) {
            tooltip.add(EnumChatFormatting.DARK_GRAY + hint);
        }
    }
}
