package io.github.miguelsilvaporto.sccport;

import java.util.List;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.controller.ControllerCommandLogic;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.guide.Guide;
import io.github.miguelsilvaporto.sccport.guide.GuideNetwork;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkScanner;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Debug command: {@code /scc network [x y z]} reports nodes, connectors, truncation and asleep chunks. */
public class CommandNetwork extends CommandBase {

    @Override
    public String getCommandName() {
        return "scc";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/scc help [command] | guide [chapter] [heading] | network [x y z] | list | power [on|off] | <setting> [value]";
    }

    @SuppressWarnings("unchecked")
    @Override
    public List<String> addTabCompletionOptions(ICommandSender sender, String[] args) {
        boolean operator = sender.canCommandSenderUseCommand(2, "scc");
        String[] words;
        if (args.length >= 2 && "guide".equalsIgnoreCase(args[0])) {
            words = guideSuggestions(args);
        } else if (args.length == 2 && "help".equalsIgnoreCase(args[0])) {
            words = SccHelp.suggestions(operator);
        } else {
            words = ControllerCommandLogic.suggestions(args, operator);
            if (args.length == 1) {
                String[] withGuide = new String[words.length + 1];
                System.arraycopy(words, 0, withGuide, 0, words.length);
                withGuide[words.length] = "guide";
                words = withGuide;
            }
        }
        return getListOfStringsMatchingLastWord(args, words);
    }

    private static String[] guideSuggestions(String[] args) {
        if (args.length == 2) {
            List<String> ids = Guide.chapterIds();
            return ids.toArray(new String[ids.size()]);
        }
        if (args.length == 3) {
            List<String> heads = Guide.headNames(args[1]);
            return heads.toArray(new String[heads.size()]);
        }
        return new String[0];
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        boolean operator = sender.canCommandSenderUseCommand(2, "scc");
        if (args.length == 0 || "help".equalsIgnoreCase(args[0])) {
            for (IChatComponent line : SccHelp.lines(args.length > 1 ? args[1] : null, operator)) {
                sender.addChatMessage(line);
            }
            return;
        }
        if ("guide".equalsIgnoreCase(args[0])) {
            if (!(sender instanceof EntityPlayerMP)) {
                sender.addChatMessage(new ChatComponentTranslation("scc.cmd.guide.player"));
                return;
            }
            if (args.length > 3) {
                sender.addChatMessage(new ChatComponentTranslation("scc.cmd.guide.usage"));
                return;
            }
            String chapter = args.length >= 2 ? args[1] : "";
            String head = args.length >= 3 ? args[2] : "";
            GuideNetwork.sendOpen((EntityPlayerMP) sender, chapter, head);
            return;
        }
        ControllerCommandLogic.Result handled = ControllerCommandLogic.handle(ControllerConfig.get(), args, operator);
        if (handled.handled()) {
            SccPort.saveControllerConfig();
            if (handled.key() != null) {
                sender.addChatMessage(new ChatComponentTranslation(handled.key(), handled.keyArgs()));
            } else {
                sender.addChatMessage(new ChatComponentText(handled.message()));
            }
            return;
        }
        if (args.length < 1 || !"network".equalsIgnoreCase(args[0])) {
            sender.addChatMessage(new ChatComponentTranslation("scc.cmd.network.usage"));
            return;
        }
        World world;
        int x;
        int y;
        int z;
        if (sender instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer) sender;
            world = player.worldObj;
            ChunkCoordinates pos = sender.getPlayerCoordinates();
            x = pos.posX;
            y = pos.posY;
            z = pos.posZ;
        } else {
            MinecraftServer server = MinecraftServer.getServer();
            if (server == null || server.worldServers == null
                || server.worldServers.length == 0
                || server.worldServers[0] == null) {
                sender.addChatMessage(new ChatComponentTranslation("scc.cmd.network.noworld"));
                return;
            }
            world = server.worldServers[0];
            x = 0;
            y = 64;
            z = 0;
        }
        if (args.length >= 4) {
            try {
                x = Integer.parseInt(args[1]);
                y = Integer.parseInt(args[2]);
                z = Integer.parseInt(args[3]);
            } catch (NumberFormatException exception) {
                sender.addChatMessage(new ChatComponentTranslation("scc.cmd.network.usage"));
                return;
            }
        }
        NetworkView view = NetworkCache.view(world, x, y, z);
        if (view == null) {
            sender.addChatMessage(
                new ChatComponentTranslation(
                    "scc.cmd.network.none",
                    Integer.valueOf(x),
                    Integer.valueOf(y),
                    Integer.valueOf(z)));
            return;
        }
        IChatComponent message = new ChatComponentTranslation(
            "scc.cmd.network.report",
            Integer.valueOf(x),
            Integer.valueOf(y),
            Integer.valueOf(z),
            Integer.valueOf(view.nodeCount()),
            Integer.valueOf(
                view.storages()
                    .size()));
        if (view.truncated()) {
            message.appendSibling(
                new ChatComponentTranslation("scc.cmd.network.truncated", Integer.valueOf(NetworkScanner.MAX_NODES)));
        }
        List<NetworkView.Asleep> asleep = view.asleep();
        if (!asleep.isEmpty()) {
            StringBuilder spots = new StringBuilder();
            int shown = Math.min(asleep.size(), 8);
            for (int i = 0; i < shown; i++) {
                if (i > 0) {
                    spots.append(", ");
                }
                NetworkView.Asleep spot = asleep.get(i);
                spots.append("(")
                    .append(spot.x())
                    .append(", ")
                    .append(spot.y())
                    .append(", ")
                    .append(spot.z())
                    .append(")");
            }
            if (asleep.size() > shown) {
                spots.append(", ...");
            }
            message.appendSibling(new ChatComponentText("\n"));
            message.appendSibling(
                new ChatComponentTranslation(
                    "scc.cmd.network.asleep",
                    Integer.valueOf(asleep.size()),
                    spots.toString()));
        }
        sender.addChatMessage(message);
    }
}
