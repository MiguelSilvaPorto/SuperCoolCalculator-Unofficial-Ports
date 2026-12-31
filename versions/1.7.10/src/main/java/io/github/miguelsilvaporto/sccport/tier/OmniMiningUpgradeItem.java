package io.github.miguelsilvaporto.sccport.tier;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.lang.TooltipLines;

/**
 * Stellar Drill Upgrade: Omni Mining. Adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * {@code de/scc/calculator/gear/OmniMiningUpgradeItem.java}, {@code StarAnvilMenu.canInstallOmni}
 * and {@code StarAnvilCategory.all}. The Star Anvil and Stellar Drill are future port content;
 * the item, its name and the installation data are added now.
 */
public class OmniMiningUpgradeItem extends Item {

    public OmniMiningUpgradeItem() {
        setUnlocalizedName("omni_mining_upgrade");
        setTextureName(SccPort.MODID + ":omni_mining_upgrade");
        setMaxStackSize(16);
    }

    @Override
    public boolean hasEffect(ItemStack stack) {
        return true;
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List<String> tooltip, boolean advanced) {
        TooltipLines.add(tooltip, EnumChatFormatting.GRAY + StatCollector.translateToLocal("scc.gear.omni.tip"));
        TooltipLines.add(tooltip, EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.gear.omni.tip2"));
        TooltipLines.add(tooltip, EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.gear.omni.tip3"));
    }
}
