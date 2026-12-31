package io.github.miguelsilvaporto.sccport.distributor;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import io.github.miguelsilvaporto.sccport.lang.TooltipLines;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Item form of a distributor tier; the active metadata bit never leaks into the item damage. */
public class ItemStellarDistributor extends ItemBlock {

    public ItemStellarDistributor(Block block) {
        super(block);
        setHasSubtypes(false);
    }

    public SccTier tier() {
        return field_150939_a instanceof BlockStellarDistributor ? ((BlockStellarDistributor) field_150939_a).tier()
            : SccTier.BASIC;
    }

    @Override
    public int getMetadata(int damage) {
        return 0;
    }

    @SuppressWarnings("unchecked")
    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        if (tooltip == null) {
            return;
        }
        addLine(tooltip, "scc.tip.stellar_distributor");
        SccTier tier = tier();
        String tierName = StatCollector.translateToLocal("tile." + BlockStellarDistributor.blockName(tier) + ".name");
        String tierLine = StatCollector.translateToLocalFormatted(
            "scc.tip.distributor.tier",
            tierName,
            Integer.valueOf(DistributorConfig.maxTargets(tier)));
        TooltipLines.add(tooltip, EnumChatFormatting.GRAY + tierLine);
    }

    static void addLine(List<String> tooltip, String key) {
        String line = StatCollector.translateToLocal(key);
        if (line != null && !line.isEmpty() && !line.equals(key)) {
            TooltipLines.add(tooltip, EnumChatFormatting.GRAY + line);
        }
    }
}
