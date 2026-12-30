/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Wrench item, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), WrenchItem.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.lang.TooltipLines;

public class ItemWrench extends Item {

    /** Client world time of the last use; the item renderer plays the spin frames around it. */
    public static long spinTick = Long.MIN_VALUE;

    public ItemWrench() {
        setMaxStackSize(1);
        setUnlocalizedName("wrench");
        setTextureName(SccPort.MODID + ":wrench");
    }

    @Override
    public boolean onItemUseFirst(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (stack == null || player == null || world == null) {
            return false;
        }
        if (world.isRemote) {
            spinTick = world.getTotalWorldTime();
            return false;
        }
        handleUse(stack, player, world, x, y, z, side, hitX, hitY, hitZ);
        return true;
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (stack == null || player == null || world == null) {
            return false;
        }
        if (world.isRemote) {
            spinTick = world.getTotalWorldTime();
        }
        return handleUse(stack, player, world, x, y, z, side, hitX, hitY, hitZ);
    }

    private boolean handleUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (player.isSneaking()) {
            return PartWrenchLogic.dismantle(world, x, y, z, player, side, hitX, hitY, hitZ);
        }
        return PartWrenchLogic.turn(world, x, y, z, player);
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        if (tooltip == null) {
            return;
        }
        String line = StatCollector.translateToLocal("scc.tip.wrench");
        if (line != null && !line.isEmpty() && !line.equals("scc.tip.wrench")) {
            TooltipLines.add(tooltip, line);
        }
    }
}
