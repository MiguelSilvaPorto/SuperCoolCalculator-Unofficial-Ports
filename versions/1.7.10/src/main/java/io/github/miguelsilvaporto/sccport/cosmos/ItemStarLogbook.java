/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Star Logbook item adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/StarLogbookItem.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;

/** Right-click opens the read-only logbook screen; the server keeps writing without the book. */
public class ItemStarLogbook extends Item {

    public ItemStarLogbook() {
        setMaxStackSize(1);
        setUnlocalizedName("star_logbook");
        setTextureName(CosmosMod.MODID + ":star_logbook");
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (world != null && world.isRemote && player != null) {
            CosmosMod.proxy.openStarLog();
            return stack;
        }
        if (player != null && !world.isRemote) {
            // A right-click also refreshes the cache for a client that opened the screen late.
            if (player instanceof net.minecraft.entity.player.EntityPlayerMP) {
                StarLog.sync((net.minecraft.entity.player.EntityPlayerMP) player, "");
            }
        }
        return stack;
    }

    @SuppressWarnings("unchecked")
    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        tooltip.add(EnumChatFormatting.GRAY + CosmosText.tr("scc.starlog.item.tip", ""));
    }
}
