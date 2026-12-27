package io.github.miguelsilvaporto.sccport;

import java.util.List;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.controller.ControllerCommandLogic;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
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
        return "/scc help [command] | network [x y z] | list | power [on|off] | <setting> [value]";
    }

    @SuppressWarnings("unchecked")
    @Override
    public List<String> addTabCompletionOptions(ICommandSender sender, String[] args) {
        boolean operator = sender.canCommandSenderUseCommand(2, "scc");
        String[] words = args.length == 2 && "help".equalsIgnoreCase(args[0]) ? SccHelp.suggestions(operator)
            : ControllerCommandLogic.suggestions(args, operator);
        return getListOfStringsMatchingLastWord(args, words);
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
        ControllerCommandLogic.Result handled = ControllerCommandLogic.handle(ControllerConfig.get(), args, operator);
        if (handled.handled()) {
            SccPort.saveControllerConfig();
            sender.addChatMessage(new ChatComponentText(handled.message()));
            return;
        }
        if (args.length < 1 || !"network".equalsIgnoreCase(args[0])) {
            sender.addChatMessage(new ChatComponentText(getCommandUsage(sender)));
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
                sender.addChatMessage(new ChatComponentText("No world loaded."));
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
                sender.addChatMessage(new ChatComponentText(getCommandUsage(sender)));
                return;
            }
        }
        NetworkView view = NetworkCache.view(world, x, y, z);
        if (view == null) {
            sender.addChatMessage(new ChatComponentText("No network at " + x + ", " + y + ", " + z + "."));
            return;
        }
        StringBuilder message = new StringBuilder();
        message.append("Network at ")
            .append(x)
            .append(", ")
            .append(y)
            .append(", ")
            .append(z)
            .append(": ")
            .append(view.nodeCount())
            .append(" blocks, ")
            .append(
                view.storages()
                    .size())
            .append(" connectors");
        if (view.truncated()) {
            message.append(" (truncated at ")
                .append(NetworkScanner.MAX_NODES)
                .append(" blocks)");
        }
        List<NetworkView.Asleep> asleep = view.asleep();
        if (!asleep.isEmpty()) {
            message.append("\nAsleep (")
                .append(asleep.size())
                .append(" unloaded neighbours): ");
            int shown = Math.min(asleep.size(), 8);
            for (int i = 0; i < shown; i++) {
                if (i > 0) {
                    message.append(", ");
                }
                NetworkView.Asleep spot = asleep.get(i);
                message.append("(")
                    .append(spot.x())
                    .append(", ")
                    .append(spot.y())
                    .append(", ")
                    .append(spot.z())
                    .append(")");
            }
            if (asleep.size() > shown) {
                message.append(", ...");
            }
        }
        sender.addChatMessage(new ChatComponentText(message.toString()));
    }
}
