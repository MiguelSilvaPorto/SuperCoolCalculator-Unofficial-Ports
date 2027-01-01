package io.github.miguelsilvaporto.sccport.crafter;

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

public class ItemCrafterBlock extends ItemBlock {

    public ItemCrafterBlock(Block block) {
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
    public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
        Block block = field_150939_a;
        if (block instanceof BlockGreatCrafter) {
            BlockGreatCrafter great = (BlockGreatCrafter) block;
            TooltipLines.add(
                lines,
                EnumChatFormatting.GOLD + StatCollector.translateToLocalFormatted(
                    "scc.tip.crafter.great",
                    Integer.valueOf(great.units()),
                    Integer.valueOf(
                        great.tier()
                            .parallelJobs() * great.units())));
            TooltipLines.add(
                lines,
                EnumChatFormatting.GRAY + StatCollector.translateToLocalFormatted(
                    "scc.tip.crafter.speed",
                    Integer.valueOf(
                        great.tier()
                            .ticksPerOperation())));
        } else if (block instanceof BlockCalculationCrafter) {
            BlockCalculationCrafter calc = (BlockCalculationCrafter) block;
            TooltipLines.add(
                lines,
                EnumChatFormatting.GRAY + StatCollector.translateToLocalFormatted(
                    "scc.tip.crafter.tier",
                    io.github.miguelsilvaporto.sccport.tier.TierUpgrades.tierName(calc.tier())));
            TooltipLines.add(
                lines,
                EnumChatFormatting.GRAY + StatCollector.translateToLocalFormatted(
                    "scc.tip.crafter.capacity",
                    Integer.valueOf(
                        Math.max(
                            1,
                            calc.tier()
                                .parallelJobs()))));
            TooltipLines.add(
                lines,
                EnumChatFormatting.GRAY + StatCollector.translateToLocalFormatted(
                    "scc.tip.crafter.speed",
                    Integer.valueOf(
                        Math.max(
                            1,
                            calc.tier()
                                .ticksPerOperation()))));
        } else if (block instanceof BlockCrafterLattice) {
            TooltipLines
                .add(lines, EnumChatFormatting.GRAY + StatCollector.translateToLocal("scc.tip.crafter.lattice"));
        } else if (block instanceof BlockCrafterSpire) {
            TooltipLines.add(lines, EnumChatFormatting.GRAY + StatCollector.translateToLocal("scc.tip.crafter.spire"));
        }
    }
}
