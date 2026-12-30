/*
 * Part of Super Cool Calculator (Unofficial Port).
 * /scc meteor, /scc sky... and /scc orbitvisuals adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), cosmos/Meteors.java, cosmos/MeteorShowers.java, network/SccCommands.java
 * and the sky Conjunctions command.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.List;

import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;

import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import io.github.miguelsilvaporto.sccport.sky.Conjunctions;

/** Additional /scc children; null means the word belongs to another handler. */
public final class CosmosCommands {

    private CosmosCommands() {}

    public static boolean owns(String word) {
        return "meteor".equalsIgnoreCase(word) || "sky".equalsIgnoreCase(word);
    }

    public static String[] suggestions(String[] args) {
        if (args == null || args.length == 0) {
            return new String[] { "meteor", "sky" };
        }
        String root = args[0];
        if ("meteor".equalsIgnoreCase(root)) {
            return new String[0];
        }
        if ("sky".equalsIgnoreCase(root)) {
            if (args.length == 2) {
                return new String[] { "conjunction", "shower" };
            }
            if (args.length == 3 && "shower".equalsIgnoreCase(args[1])) {
                return new String[] { "jump" };
            }
        }
        return new String[0];
    }

    /** Returns non-null when the command belongs here (message already sent). */
    public static Boolean handle(ICommandSender sender, String[] args, boolean operator) {
        if (args == null || args.length == 0) {
            return null;
        }
        if ("meteor".equalsIgnoreCase(args[0])) {
            meteor(sender, args, operator);
            return Boolean.TRUE;
        }
        if ("sky".equalsIgnoreCase(args[0])) {
            sky(sender, args, operator);
            return Boolean.TRUE;
        }
        return null;
    }

    private static void meteor(ICommandSender sender, String[] args, boolean operator) {
        if (!operator) {
            sender.addChatMessage(new ChatComponentTranslation("scc.cmd.controller.nopermission"));
            return;
        }
        int[] target = null;
        World world;
        EntityPlayer player = sender instanceof EntityPlayer ? (EntityPlayer) sender : null;
        if (args.length >= 4) {
            try {
                int x = parseInt(args[1]);
                int y = parseInt(args[2]);
                int z = parseInt(args[3]);
                target = new int[] { x, y, z };
            } catch (NumberFormatException exception) {
                sender.addChatMessage(new ChatComponentTranslation("scc.meteor.command.usage"));
                return;
            }
        } else if (args.length != 1) {
            sender.addChatMessage(new ChatComponentTranslation("scc.meteor.command.usage"));
            return;
        }
        if (player != null) {
            world = player.worldObj;
        } else {
            MinecraftServer server = MinecraftServer.getServer();
            if (server == null || server.worldServers == null
                || server.worldServers.length == 0
                || server.worldServers[0] == null) {
                sender.addChatMessage(new ChatComponentTranslation("scc.meteor.command.noworld"));
                return;
            }
            world = server.worldServers[0];
        }
        if (player == null && target == null) {
            sender.addChatMessage(new ChatComponentTranslation("scc.meteor.command.usage"));
            return;
        }
        if (target != null && !Crater.chunkLoaded(world, target[0], target[2])) {
            sender.addChatMessage(new ChatComponentTranslation("scc.meteor.command.unloaded"));
            return;
        }
        byte mode = Meteors.launch(world, player, target);
        ChatComponentTranslation message = new ChatComponentTranslation(
            "scc.meteor.command.launched",
            new ChatComponentTranslation(Meteors.modeKey(mode)));
        message.getChatStyle()
            .setColor(EnumChatFormatting.GREEN);
        sender.addChatMessage(message);
    }

    private static void sky(ICommandSender sender, String[] args, boolean operator) {
        if (args.length == 1) {
            if (!Conjunctions.enabled()) {
                sender.addChatMessage(new ChatComponentTranslation("scc.msg.conjunction.off"));
                return;
            }
            MinecraftServer server = MinecraftServer.getServer();
            long now = server == null || server.worldServers == null
                || server.worldServers.length == 0
                || server.worldServers[0] == null ? 0L : server.worldServers[0].getWorldTime();
            List<Conjunctions.Event> active = Conjunctions.active(now);
            if (!active.isEmpty()) {
                for (Conjunctions.Event event : active) {
                    sender.addChatMessage(
                        new ChatComponentTranslation(
                            "scc.msg.conjunction.active",
                            label(event),
                            Conjunctions.clock(event.end() - now)));
                }
                return;
            }
            Conjunctions.Event next = Conjunctions.next(now);
            if (next != null) {
                sender.addChatMessage(
                    new ChatComponentTranslation(
                        "scc.msg.conjunction.next",
                        label(next),
                        Conjunctions.clock(next.start() - now)));
            }
            return;
        }
        if ("conjunction".equalsIgnoreCase(args[1])) {
            if (!operator) {
                sender.addChatMessage(new ChatComponentTranslation("scc.cmd.controller.nopermission"));
                return;
            }
            if (!Conjunctions.enabled()) {
                sender.addChatMessage(new ChatComponentTranslation("scc.msg.conjunction.off"));
                return;
            }
            MinecraftServer server = MinecraftServer.getServer();
            if (server == null || server.worldServers == null
                || server.worldServers.length == 0
                || server.worldServers[0] == null) {
                return;
            }
            long now = server.worldServers[0].getWorldTime();
            Conjunctions.Event next = Conjunctions.next(now);
            if (next == null) {
                return;
            }
            for (WorldServer world : server.worldServers) {
                if (world != null) {
                    world.setWorldTime(next.peak());
                }
            }
            sender.addChatMessage(
                new ChatComponentTranslation("scc.msg.conjunction.jumped", label(next))
                    .setChatStyle(new net.minecraft.util.ChatStyle().setColor(EnumChatFormatting.GREEN)));
            return;
        }
        if ("shower".equalsIgnoreCase(args[1])) {
            if (args.length >= 3 && "jump".equalsIgnoreCase(args[2])) {
                if (!operator) {
                    sender.addChatMessage(new ChatComponentTranslation("scc.cmd.controller.nopermission"));
                    return;
                }
                if (!MeteorShowers.enabled()) {
                    sender.addChatMessage(new ChatComponentTranslation("scc.msg.meteor_shower.off"));
                    return;
                }
                MinecraftServer server = MinecraftServer.getServer();
                if (MeteorShowers.jump(server)) {
                    sender.addChatMessage(new ChatComponentTranslation("scc.msg.meteor_shower.jumped"));
                } else {
                    sender.addChatMessage(new ChatComponentTranslation("scc.msg.meteor_shower.off"));
                }
                return;
            }
            sender.addChatMessage(MeteorShowers.report());
            return;
        }
        sender.addChatMessage(new ChatComponentTranslation("scc.sky.command.usage"));
    }

    private static net.minecraft.util.IChatComponent label(Conjunctions.Event event) {
        return new ChatComponentTranslation(
            "scc.msg.conjunction.pair",
            new ChatComponentTranslation(
                event.a()
                    .nameKey()),
            new ChatComponentTranslation(
                event.b()
                    .nameKey()));
    }

    private static int parseInt(String text) {
        String value = text == null ? "" : text.trim();
        if (value.startsWith("~")) {
            value = value.substring(1);
            if (value.isEmpty()) {
                return 0;
            }
        }
        return Integer.parseInt(value);
    }

}
