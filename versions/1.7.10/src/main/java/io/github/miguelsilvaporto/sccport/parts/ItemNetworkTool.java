/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Network Tool item, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/NetworkToolItem.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;

public class ItemNetworkTool extends Item {

    public ItemNetworkTool() {
        setMaxStackSize(1);
        setUnlocalizedName("network_tool");
        setTextureName(SccPort.MODID + ":network_tool");
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (stack == null || player == null || world == null) {
            return false;
        }
        Block block = world.getBlock(x, y, z);
        if (!NetworkBlocks.isNetworkBlock(block)) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        if (!(player instanceof EntityPlayerMP)) {
            return false;
        }
        String report;
        try {
            report = NetworkReport.report(world, x, y, z);
        } catch (Throwable ignored) {
            report = "b|" + StatCollector.translateToLocal("scc.gui.tool.failed") + "\n";
        }
        PartsNetwork.sendReport((EntityPlayerMP) player, report);
        return true;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        return stack;
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        if (tooltip == null) {
            return;
        }
        String line = StatCollector.translateToLocal("scc.tip.network_tool");
        if (line != null && !line.isEmpty() && !line.equals("scc.tip.network_tool")) {
            tooltip.add(line);
        }
    }
}
