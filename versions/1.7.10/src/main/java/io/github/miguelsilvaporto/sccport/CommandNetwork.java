package io.github.miguelsilvaporto.sccport;

import java.util.List;
import java.util.Locale;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.controller.ControllerCommandLogic;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.load.WorkLoad;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipeCatalog;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipeStats;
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
        return "/scc help [command] | network [x y z] | list | status | power [on|off] | <setting> [value]";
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
        if ("status".equalsIgnoreCase(args[0])) {
            if (!operator) {
                sender.addChatMessage(new ChatComponentTranslation("scc.cmd.status.noperm"));
                return;
            }
            sendStatus(sender);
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

    private static void sendStatus(ICommandSender sender) {
        MachineRecipeStats.Summary summary = MachineRecipeCatalog.status();
        MachineRecipeStats.ListStats totals = summary.totals();
        sender.addChatMessage(new ChatComponentTranslation("scc.cmd.status.header"));
        sender.addChatMessage(
            new ChatComponentTranslation(
                "scc.cmd.status.lists",
                Long.valueOf(summary.knownLists()),
                Long.valueOf(summary.readLists())));
        sender.addChatMessage(
            new ChatComponentTranslation(
                "scc.cmd.status.recipes",
                Long.valueOf(totals.raw()),
                Long.valueOf(totals.itemRecipes()),
                Long.valueOf(totals.itemTargets())));
        sender.addChatMessage(
            new ChatComponentTranslation(
                "scc.cmd.status.included",
                Long.valueOf(totals.hidden()),
                Long.valueOf(totals.fluidOnly()),
                Long.valueOf(totals.fluidChanceOnly()),
                Long.valueOf(totals.chanceOnly()),
                Long.valueOf(totals.alternatives()),
                Long.valueOf(totals.multiOutput())));
        sender.addChatMessage(
            new ChatComponentTranslation(
                "scc.cmd.status.left",
                Long.valueOf(totals.refused(MachineRecipeStats.Refusal.FAKE)),
                Long.valueOf(totals.refused(MachineRecipeStats.Refusal.DISABLED)),
                Long.valueOf(totals.refused(MachineRecipeStats.Refusal.NO_INPUT)),
                Long.valueOf(totals.refused(MachineRecipeStats.Refusal.NO_OUTPUT)),
                Long.valueOf(totals.refused(MachineRecipeStats.Refusal.INPUT_CHANCE)),
                Long.valueOf(totals.refused(MachineRecipeStats.Refusal.SPECIAL_REQUIREMENT)),
                Long.valueOf(totals.refused(MachineRecipeStats.Refusal.FLUID_AMOUNT)),
                Long.valueOf(totals.refused(MachineRecipeStats.Refusal.ALTERNATIVE_LIMIT)),
                Long.valueOf(totals.refused(MachineRecipeStats.Refusal.MALFORMED))));
        sender.addChatMessage(
            new ChatComponentTranslation(
                "scc.cmd.status.assembly",
                Long.valueOf(totals.assemblyLineRecipes()),
                Long.valueOf(totals.assemblyLineSupported())));
        int shown = 0;
        for (WorkLoad.Slowed slowed : WorkLoad.slowed()) {
            if (++shown > 8) {
                break;
            }
            sender.addChatMessage(
                new ChatComponentTranslation(
                    "scc.cmd.status.slow",
                    Integer.valueOf(slowed.x()),
                    Integer.valueOf(slowed.y()),
                    Integer.valueOf(slowed.z()),
                    Integer.valueOf(slowed.dimension()),
                    String.format(Locale.ROOT, "%.1f", Double.valueOf(slowed.millisPerTick())),
                    new ChatComponentTranslation(
                        "scc.cmd.status.slow." + slowed.cause()
                            .id()),
                    Integer.valueOf(slowed.factor())));
        }
    }
}
