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
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.sky.Conjunctions;

/** Additional /scc children; null means the word belongs to another handler. */
public final class CosmosCommands {

    private CosmosCommands() {}

    public static boolean owns(String word) {
        return "meteor".equalsIgnoreCase(word) || "sky".equalsIgnoreCase(word) || "orbitvisuals".equalsIgnoreCase(word);
    }

    public static String[] suggestions(String[] args) {
        if (args == null || args.length == 0) {
            return new String[] { "meteor", "sky", "orbitvisuals" };
        }
        String root = args[0];
        if ("meteor".equalsIgnoreCase(root)) {
            return new String[0];
        }
        if ("orbitvisuals".equalsIgnoreCase(root)) {
            return args.length == 2 ? new String[] { "status", "on", "off" } : new String[0];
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
        if ("orbitvisuals".equalsIgnoreCase(args[0])) {
            orbitVisuals(sender, args, operator);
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
                sender.addChatMessage(
                    new ChatComponentText(
                        CosmosText.tr("scc.meteor.command.usage", "Give a target position: /scc meteor <x y z>")));
                return;
            }
        } else if (args.length != 1) {
            sender.addChatMessage(
                new ChatComponentText(
                    CosmosText.tr("scc.meteor.command.usage", "Give a target position: /scc meteor <x y z>")));
            return;
        }
        if (player != null) {
            world = player.worldObj;
        } else {
            MinecraftServer server = MinecraftServer.getServer();
            if (server == null || server.worldServers == null
                || server.worldServers.length == 0
                || server.worldServers[0] == null) {
                sender.addChatMessage(
                    new ChatComponentText(CosmosText.tr("scc.meteor.command.noworld", "No world loaded.")));
                return;
            }
            world = server.worldServers[0];
        }
        if (player == null && target == null) {
            sender.addChatMessage(
                new ChatComponentText(
                    CosmosText.tr("scc.meteor.command.usage", "Give a target position: /scc meteor <x y z>")));
            return;
        }
        if (target != null && !Crater.chunkLoaded(world, target[0], target[2])) {
            sender.addChatMessage(
                new ChatComponentText(CosmosText.tr("scc.meteor.command.unloaded", "That chunk is not loaded.")));
            return;
        }
        byte mode = Meteors.launch(world, player, target);
        String message = CosmosText
            .trf("scc.meteor.command.launched", "Meteor launched - %s.", Meteors.describeMode(mode));
        sender.addChatMessage(
            new ChatComponentText(message)
                .setChatStyle(new net.minecraft.util.ChatStyle().setColor(EnumChatFormatting.GREEN)));
    }

    private static void orbitVisuals(ICommandSender sender, String[] args, boolean operator) {
        if (!operator) {
            sender.addChatMessage(new ChatComponentTranslation("scc.cmd.controller.nopermission"));
            return;
        }
        ControllerConfig config = ControllerConfig.get();
        if (args.length >= 2) {
            String value = args[1];
            if ("on".equalsIgnoreCase(value)) {
                config.setOrbitVisualsEnabled(true);
            } else if ("off".equalsIgnoreCase(value)) {
                config.setOrbitVisualsEnabled(false);
            } else if (!"status".equalsIgnoreCase(value)) {
                sender.addChatMessage(
                    new ChatComponentText(
                        CosmosText.tr("scc.cmd.orbitvisuals.usage", "Usage: /scc orbitvisuals [status|on|off]")));
                return;
            }
        }
        if (args.length >= 2 && !"status".equalsIgnoreCase(args[1])) {
            io.github.miguelsilvaporto.sccport.SccPort.saveControllerConfig();
            OrbitTicker.broadcastAll(MinecraftServer.getServer());
        }
        boolean value = config.orbitVisualsEnabled();
        sender.addChatMessage(
            new ChatComponentTranslation(value ? "scc.cmd.orbitvisuals.on" : "scc.cmd.orbitvisuals.off").setChatStyle(
                new net.minecraft.util.ChatStyle()
                    .setColor(value ? EnumChatFormatting.GREEN : EnumChatFormatting.YELLOW)));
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
            sender.addChatMessage(new ChatComponentText(MeteorShowers.report()));
            return;
        }
        sender.addChatMessage(
            new ChatComponentText(
                CosmosText.tr("scc.sky.command.usage", "Usage: /scc sky [conjunction] | /scc sky shower [jump]")));
    }

    private static String label(Conjunctions.Event event) {
        String a = CosmosText.tr(
            event.a()
                .nameKey(),
            event.a()
                .id());
        String b = CosmosText.tr(
            event.b()
                .nameKey(),
            event.b()
                .id());
        return a + " & " + b;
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
