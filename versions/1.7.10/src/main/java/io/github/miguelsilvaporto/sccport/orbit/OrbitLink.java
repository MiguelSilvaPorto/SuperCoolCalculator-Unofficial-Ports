/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Network binding of the Orbit Formation,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/GearLink.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.block.BlockStorageTerminal;
import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController;
import io.github.miguelsilvaporto.sccport.gear.GearLink;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.BlockNetworkAntenna;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityNetworkAntenna;

/**
 * Links the Orbit Formation to a Network Antenna, a Calculator Controller or a Storage Terminal
 * (the three network access blocks of this port). The original accepted an antenna or controller.
 */
public final class OrbitLink {

    public static final double RANGE = 32.0D;

    private OrbitLink() {}

    public static boolean isLinkBlock(Block block) {
        return block instanceof BlockNetworkAntenna || block instanceof BlockCalculatorController
            || block instanceof BlockStorageTerminal;
    }

    /** Called from Item.onItemUseFirst on both sides: the client returns false so its use packet reaches the server. */
    public static boolean tryLink(ItemStack stack, World world, int x, int y, int z, EntityPlayer player) {
        if (stack == null || world == null) {
            return false;
        }
        if (!isLinkBlock(world.getBlock(x, y, z))) {
            return false;
        }
        if (world.isRemote) {
            return false;
        }
        if (player != null && !SccSecurity.check(player, world, x, y, z, SccSecurity.Right.PUT)) {
            return true;
        }
        int dimension = world.provider == null ? 0 : world.provider.dimensionId;
        GearLink.setLink(stack, dimension, x, y, z);
        PlayerItems.changed(player);
        if (player != null) {
            player.addChatMessage(new ChatComponentTranslation("scc.gear.msg.linked", x, y, z));
        }
        return true;
    }

    public static NetworkView view(EntityPlayer player, ItemStack stack) {
        if (player == null || stack == null || player.worldObj == null || player.worldObj.isRemote) {
            return null;
        }
        GearLink.Link link = GearLink.link(stack);
        if (link == null) {
            return null;
        }
        World world = player.worldObj;
        if (world.provider == null || world.provider.dimensionId != link.dimension) {
            return null;
        }
        if (!world.blockExists(link.x, link.y, link.z)) {
            return null;
        }
        Block block = world.getBlock(link.x, link.y, link.z);
        if (!isLinkBlock(block)) {
            return null;
        }
        TileEntity tile;
        try {
            tile = world.getTileEntity(link.x, link.y, link.z);
        } catch (Throwable ignored) {
            return null;
        }
        if (tile == null) {
            return null;
        }
        boolean reaches;
        if (block instanceof BlockNetworkAntenna && tile instanceof TileEntityNetworkAntenna) {
            reaches = ((TileEntityNetworkAntenna) tile)
                .reaches(link.dimension, player.posX, player.posY + player.getEyeHeight(), player.posZ);
        } else {
            reaches = GearLink.inRange(player.posX, player.posY, player.posZ, link.x, link.y, link.z);
        }
        if (!reaches) {
            return null;
        }
        try {
            NetworkView view = NetworkCache.view(world, link.x, link.y, link.z);
            if (view == null || !SccSecurity.may(player, view, SccSecurity.Right.TAKE)) {
                return null;
            }
            return view;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
