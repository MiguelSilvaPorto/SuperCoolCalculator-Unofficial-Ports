package io.github.miguelsilvaporto.sccport;

import java.util.List;
import java.util.Locale;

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
import net.minecraftforge.common.DimensionManager;

import io.github.miguelsilvaporto.sccport.controller.ControllerCommandLogic;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.guide.Guide;
import io.github.miguelsilvaporto.sccport.guide.GuideNetwork;
import io.github.miguelsilvaporto.sccport.load.WorkLoad;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipeCatalog;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipeStats;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkScanner;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.vault.VaultStorage;

/** Debug command: {@code /scc network [x y z]} reports nodes, connectors, truncation and asleep chunks. */
public class CommandNetwork extends CommandBase {

    @Override
    public String getCommandName() {
        return "scc";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/scc help [command] | guide [chapter] [heading] | network [x y z] | list | status | power [on|off] | <setting> [value]";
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

    /**
     * In 1.7.10 the game refuses every command it does not know to all players who are no operators, whatever level the
     * command asks for. Help and the manual are for everyone; what changes or shows more asks for the operator itself.
     */
    @Override
    public boolean canCommandSenderUseCommand(ICommandSender sender) {
        return true;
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
        if (!operator && sender instanceof EntityPlayer
            && ((EntityPlayer) sender).getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) > 64.0D * 64.0D) {
            sender.addChatMessage(new ChatComponentTranslation("scc.cmd.network.usage"));
            return;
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
        sender.addChatMessage(VaultStorage.status(DimensionManager.getWorld(0)));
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
