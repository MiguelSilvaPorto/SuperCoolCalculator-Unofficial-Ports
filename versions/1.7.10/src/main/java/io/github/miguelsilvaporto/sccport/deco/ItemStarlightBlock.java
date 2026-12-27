/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Block item of the Starlight Lamp and Starlight Glass, with the original tooltip
 * (client/cosmos/CosmosTooltips.java); see licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.deco;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.tier.SccTier;

public class ItemStarlightBlock extends ItemBlock {

    private final SccTier tier;

    public ItemStarlightBlock(Block block) {
        super(block);
        this.tier = block instanceof BlockStarlightLamp ? ((BlockStarlightLamp) block).tier()
            : block instanceof BlockStarlightGlass ? ((BlockStarlightGlass) block).tier() : SccTier.BASIC;
    }

    public SccTier tier() {
        return tier;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        Starlight.addTooltip(tier, tooltip);
    }
}
