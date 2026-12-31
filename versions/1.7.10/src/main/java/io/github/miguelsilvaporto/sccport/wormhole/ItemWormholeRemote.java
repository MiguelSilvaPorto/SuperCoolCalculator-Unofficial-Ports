/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Wormhole Remote item adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/WormholeRemoteItem.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.lang.TooltipLines;
import io.github.miguelsilvaporto.sccport.notice.SccNotices;
import io.github.miguelsilvaporto.sccport.sound.SccSoundEvents;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityNetworkAntenna;
import io.github.miguelsilvaporto.sccport.wireless.WirelessLink;

/** The Wormhole Remote: links to a Network Antenna or gate and opens the gate list in the air. */
public class ItemWormholeRemote extends Item {

    public ItemWormholeRemote() {
        setMaxStackSize(1);
        setUnlocalizedName("wormhole_remote");
        setTextureName(io.github.miguelsilvaporto.sccport.SccPort.MODID + ":wormhole_remote");
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return EnumRarity.epic;
    }

    // Not in onItemUse: returning true on the client would stop the server from seeing the click.
    @Override
    public boolean onItemUseFirst(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (stack == null || player == null || world == null) {
            return false;
        }
        if (world.isRemote) {
            return false;
        }
        if (!world.blockExists(x, y, z)) {
            return false;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityNetworkAntenna) && !(tile instanceof TileEntityWormholeGate)) {
            return false;
        }
        WirelessLink.write(stack, x, y, z, world.provider == null ? 0 : world.provider.dimensionId);
        PlayerItems.changed(player);
        if (player instanceof EntityPlayerMP && ((EntityPlayerMP) player).playerNetServerHandler != null) {
            ((EntityPlayerMP) player).updateHeldItem();
        }
        ServerSounds.playAt(world, x + 0.5D, y + 0.5D, z + 0.5D, SccSoundEvents.WIRELESS_LINK, 0.7F, 0.8F);
        SccNotices.actionBar(player, "scc.msg.wormhole_remote.linked", x, y, z);
        return true;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (stack != null && world != null && !world.isRemote && player instanceof EntityPlayerMP) {
            WormholeRemote.openList((EntityPlayerMP) player, stack);
        }
        return stack;
    }

    @Override
    @SuppressWarnings({ "unchecked", "rawtypes" })
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        if (tooltip == null) {
            return;
        }
        String tip = StatCollector.translateToLocal("scc.tip.wormhole_remote");
        if (tip != null && !tip.isEmpty() && !tip.equals("scc.tip.wormhole_remote")) {
            TooltipLines.add(tooltip, EnumChatFormatting.GRAY + tip);
        }
        WirelessLink link = WirelessLink.read(stack);
        if (link == null) {
            String unlinked = StatCollector.translateToLocal("scc.tip.wormhole_remote.unlinked");
            if (unlinked != null && !unlinked.isEmpty() && !unlinked.equals("scc.tip.wormhole_remote.unlinked")) {
                TooltipLines.add(tooltip, EnumChatFormatting.GRAY + unlinked);
            }
            return;
        }
        String linked = StatCollector
            .translateToLocalFormatted("scc.tip.wireless.linked", link.x(), link.y(), link.z());
        if (linked != null && !linked.isEmpty() && !linked.equals("scc.tip.wireless.linked")) {
            TooltipLines.add(tooltip, EnumChatFormatting.GRAY + linked);
        }
        String dimension = StatCollector
            .translateToLocalFormatted("scc.tip.wireless.dimension", WormholeText.dimensionName(link.dimension()));
        if (dimension != null && !dimension.isEmpty() && !dimension.equals("scc.tip.wireless.dimension")) {
            TooltipLines.add(tooltip, EnumChatFormatting.DARK_GRAY + dimension);
        }
    }
}
