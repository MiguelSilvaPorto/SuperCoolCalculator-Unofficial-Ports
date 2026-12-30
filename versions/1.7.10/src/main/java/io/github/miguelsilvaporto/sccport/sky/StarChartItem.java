package io.github.miguelsilvaporto.sccport.sky;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.lang.TooltipLines;

/** Star Chart item: right-click opens the sky map window (client side only). */
public class StarChartItem extends Item {

    public StarChartItem() {
        setUnlocalizedName("star_chart");
        setTextureName(SccPort.MODID + ":star_chart");
        setMaxStackSize(1);
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (world != null && world.isRemote && SccPort.proxy != null) {
            SccPort.proxy.openStarChart();
        }
        return stack;
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return EnumRarity.rare;
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        TooltipLines.add(tooltip, EnumChatFormatting.GRAY + SkyText.tr("scc.tip.star_chart", ""));
    }
}
