/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Item form of the Logic Calculator, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/LogicCalculatorBlock.java and client/SccTooltips.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.logic;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IIcon;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import io.github.miguelsilvaporto.sccport.security.SccSecurity;

/** Block item of the Logic Calculator. */
public class ItemLogicCalculator extends ItemBlock {

    public ItemLogicCalculator(Block block) {
        super(block);
        setHasSubtypes(false);
    }

    @Override
    public int getMetadata(int damage) {
        return 0;
    }

    @Override
    public boolean placeBlockAt(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ, int metadata) {
        if (!SccSecurity.checkJoin(player, world, x, y, z)) {
            return false;
        }
        int facing = player == null ? ForgeDirection.NORTH.ordinal()
            : BlockLogicCalculator.facingFromYaw(player.rotationYaw);
        return super.placeBlockAt(stack, player, world, x, y, z, side, hitX, hitY, hitZ, facing);
    }

    @SuppressWarnings("unchecked")
    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        if (tooltip == null) {
            return;
        }
        String line = StatCollector.translateToLocal(BlockLogicCalculator.tooltipKey());
        if (line != null && !line.isEmpty() && !line.equals(BlockLogicCalculator.tooltipKey())) {
            tooltip.add(EnumChatFormatting.GRAY + line);
        }
    }

    @Override
    public IIcon getIconFromDamage(int metadata) {
        Block block = Block.getBlockFromItem(this);
        if (block instanceof BlockLogicCalculator) {
            return block.getIcon(ForgeDirection.NORTH.ordinal(), 0);
        }
        return super.getIconFromDamage(metadata);
    }
}
