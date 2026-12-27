/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Slab item of the Starlight Path with the original tooltip
 * (client/cosmos/CosmosTooltips.java); see licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.deco;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.BlockSlab;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemSlab;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.tier.SccTier;

public class ItemStarlightPath extends ItemSlab {

    private final SccTier tier;

    public ItemStarlightPath(Block block) {
        super(block, (BlockSlab) block, ((BlockStarlightPath) block).doubleBlock(), false);
        this.tier = ((BlockStarlightPath) block).tier();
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
