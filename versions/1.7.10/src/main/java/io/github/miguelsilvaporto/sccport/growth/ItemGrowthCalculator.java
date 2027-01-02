/*
 * Part of Super Cool Calculator (Unofficial Port). Own addition, not in the original.
 */
package io.github.miguelsilvaporto.sccport.growth;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.parts.ItemPartsBlock;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

public class ItemGrowthCalculator extends ItemPartsBlock {

    public ItemGrowthCalculator(Block block) {
        super(block);
    }

    @Override
    protected String[] tips() {
        return new String[] { "scc.tip.growth_calculator" };
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        super.addInformation(stack, player, tooltip, advanced);
        SccTier tier = ((BlockGrowthCalculator) field_150939_a).tier();
        tooltip.add(
            StatCollector.translateToLocalFormatted(
                "scc.tip.growth_calculator.speed",
                Integer.valueOf(TileEntityGrowthCalculator.ticksPerHarvest(tier) / 20),
                Integer.valueOf(TileEntityGrowthCalculator.fePerTick(tier))));
    }

    @Override
    public boolean placeBlockAt(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ, int metadata) {
        return SccSecurity.checkJoin(player, world, x, y, z)
            && super.placeBlockAt(stack, player, world, x, y, z, side, hitX, hitY, hitZ, 0);
    }
}
