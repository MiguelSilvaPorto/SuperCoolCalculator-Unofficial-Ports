package io.github.miguelsilvaporto.sccport;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.processing.TileEntityProcessingCalculator;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Extra /scc subcommands. Keeps CommandNetwork small. */
final class SccExtraCommands {

    private static boolean profileOn;
    private static long profileStartedMs;
    private static long profileTicks;

    private SccExtraCommands() {}

    static boolean handle(ICommandSender sender, String[] args, boolean operator) {
        if (args == null || args.length == 0) {
            return false;
        }
        String cmd = args[0];
        if ("reloadconfig".equalsIgnoreCase(cmd)) {
            reloadConfig(sender, operator);
            return true;
        }
        if ("drain".equalsIgnoreCase(cmd)) {
            drain(sender, args, operator);
            return true;
        }
        if ("profile".equalsIgnoreCase(cmd)) {
            profile(sender, args, operator);
            return true;
        }
        if ("doctor".equalsIgnoreCase(cmd)) {
            doctor(sender, operator);
            return true;
        }
        if ("unstick".equalsIgnoreCase(cmd)) {
            unstick(sender, operator);
            return true;
        }
        if ("selftest".equalsIgnoreCase(cmd)) {
            sender.addChatMessage(new ChatComponentTranslation("scc.cmd.selftest.unavailable"));
            return true;
        }
        if ("order".equalsIgnoreCase(cmd)) {
            sender.addChatMessage(new ChatComponentTranslation("scc.cmd.order.unavailable"));
            return true;
        }
        if ("orbitvisuals".equalsIgnoreCase(cmd)) {
            orbitVisuals(sender, args, operator);
            return true;
        }
        return false;
    }

    private static void reloadConfig(ICommandSender sender, boolean operator) {
        if (!operator) {
            sender.addChatMessage(new ChatComponentTranslation("scc.cmd.controller.nopermission"));
            return;
        }
        // Save current config and clear cached views for the sender's world.
        SccPort.saveControllerConfig();
        if (sender instanceof EntityPlayer) {
            World world = ((EntityPlayer) sender).worldObj;
            if (world != null) {
                NetworkCache.invalidate(world);
            }
        }
        sender.addChatMessage(new ChatComponentTranslation("scc.cmd.reloadconfig.ok"));
    }

    private static void drain(ICommandSender sender, String[] args, boolean operator) {
        if (!operator) {
            sender.addChatMessage(new ChatComponentTranslation("scc.cmd.controller.nopermission"));
            return;
        }
        int chunks = 8;
        if (args.length >= 2) {
            try {
                chunks = Math.max(1, Math.min(32, Integer.parseInt(args[1])));
            } catch (NumberFormatException ignored) {
                sender.addChatMessage(new ChatComponentTranslation("scc.cmd.drain.usage"));
                return;
            }
        }
        // 1.7.10 has no waterlogging, so there are no waterlogged SCC blocks to drain.
        sender.addChatMessage(new ChatComponentTranslation("scc.cmd.drain.none", Integer.valueOf(chunks)));
    }

    private static void profile(ICommandSender sender, String[] args, boolean operator) {
        if (!operator) {
            sender.addChatMessage(new ChatComponentTranslation("scc.cmd.controller.nopermission"));
            return;
        }
        if (args.length >= 2) {
            String action = args[1];
            if ("on".equalsIgnoreCase(action)) {
                profileOn = true;
                profileStartedMs = System.currentTimeMillis();
                profileTicks = 0;
                sender.addChatMessage(new ChatComponentTranslation("scc.cmd.profile.on"));
                return;
            }
            if ("off".equalsIgnoreCase(action)) {
                profileOn = false;
                sender.addChatMessage(new ChatComponentTranslation("scc.cmd.profile.off"));
                return;
            }
            if ("reset".equalsIgnoreCase(action)) {
                profileStartedMs = System.currentTimeMillis();
                profileTicks = 0;
                sender.addChatMessage(new ChatComponentTranslation("scc.cmd.profile.reset"));
                return;
            }
        }
        if (!profileOn) {
            sender.addChatMessage(new ChatComponentTranslation("scc.cmd.profile.notrunning"));
            return;
        }
        long elapsed = Math.max(1L, System.currentTimeMillis() - profileStartedMs);
        sender.addChatMessage(new ChatComponentTranslation("scc.cmd.profile.report", Long.valueOf(elapsed)));
    }

    private static void doctor(ICommandSender sender, boolean operator) {
        if (!operator) {
            sender.addChatMessage(new ChatComponentTranslation("scc.cmd.controller.nopermission"));
            return;
        }
        if (!(sender instanceof EntityPlayer)) {
            sender.addChatMessage(new ChatComponentTranslation("scc.cmd.doctor.player"));
            return;
        }
        EntityPlayer player = (EntityPlayer) sender;
        NetworkView view = nearestView(player);
        if (view == null) {
            sender.addChatMessage(new ChatComponentTranslation("scc.cmd.doctor.none"));
            return;
        }
        sender.addChatMessage(
            new ChatComponentTranslation(
                "scc.cmd.doctor.ok",
                Integer.valueOf(view.nodeCount()),
                Integer.valueOf(view.storages()
                    .size()),
                view.truncated() ? new ChatComponentTranslation("scc.cmd.doctor.offline")
                    : new ChatComponentTranslation("scc.cmd.doctor.online")));
    }

    private static void unstick(ICommandSender sender, boolean operator) {
        if (!operator) {
            sender.addChatMessage(new ChatComponentTranslation("scc.cmd.controller.nopermission"));
            return;
        }
        if (!(sender instanceof EntityPlayer)) {
            sender.addChatMessage(new ChatComponentTranslation("scc.cmd.unstick.player"));
            return;
        }
        EntityPlayer player = (EntityPlayer) sender;
        NetworkView view = nearestView(player);
        if (view == null) {
            sender.addChatMessage(new ChatComponentTranslation("scc.cmd.unstick.none"));
            return;
        }
        int found = 0;
        World world = player.worldObj;
        int px = (int) Math.floor(player.posX);
        int py = (int) Math.floor(player.posY);
        int pz = (int) Math.floor(player.posZ);
        for (int dx = -16; dx <= 16; dx++) {
            for (int dy = -8; dy <= 8; dy++) {
                for (int dz = -16; dz <= 16; dz++) {
                    int x = px + dx;
                    int y = py + dy;
                    int z = pz + dz;
                    if (world == null || !world.blockExists(x, y, z)) {
                        continue;
                    }
                    TileEntity tile = world.getTileEntity(x, y, z);
                    if (tile instanceof TileEntityProcessingCalculator) {
                        ((TileEntityProcessingCalculator) tile).markDirty();
                        found++;
                    }
                }
            }
        }
        NetworkCache.invalidate(world);
        sender.addChatMessage(new ChatComponentTranslation("scc.cmd.unstick.ok", Integer.valueOf(found)));
    }

    private static void orbitVisuals(ICommandSender sender, String[] args, boolean operator) {
        if (!operator) {
            sender.addChatMessage(new ChatComponentTranslation("scc.cmd.controller.nopermission"));
            return;
        }
        // Orbit visuals are not present in this port tree (sky/orbit rendering lives in sky-events branch).
        sender.addChatMessage(new ChatComponentTranslation("scc.cmd.orbitvisuals.unavailable"));
    }

    private static NetworkView nearestView(EntityPlayer player) {
        if (player == null || player.worldObj == null) {
            return null;
        }
        World world = player.worldObj;
        int px = (int) Math.floor(player.posX);
        int py = (int) Math.floor(player.posY);
        int pz = (int) Math.floor(player.posZ);
        int bestX = 0;
        int bestY = 0;
        int bestZ = 0;
        double best = Double.MAX_VALUE;
        for (int dx = -12; dx <= 12; dx++) {
            for (int dy = -12; dy <= 12; dy++) {
                for (int dz = -12; dz <= 12; dz++) {
                    double dist = dx * dx + dy * dy + dz * dz;
                    if (dist > 144.0D || dist >= best) {
                        continue;
                    }
                    int x = px + dx;
                    int y = py + dy;
                    int z = pz + dz;
                    if (!world.blockExists(x, y, z)) {
                        continue;
                    }
                    net.minecraft.block.Block block = world.getBlock(x, y, z);
                    if (block instanceof io.github.miguelsilvaporto.sccport.block.BlockCable
                        || NetworkBlocks.isNetworkBlock(block)) {
                        best = dist;
                        bestX = x;
                        bestY = y;
                        bestZ = z;
                    }
                }
            }
        }
        if (best == Double.MAX_VALUE) {
            return null;
        }
        try {
            return NetworkCache.view(world, bestX, bestY, bestZ);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
