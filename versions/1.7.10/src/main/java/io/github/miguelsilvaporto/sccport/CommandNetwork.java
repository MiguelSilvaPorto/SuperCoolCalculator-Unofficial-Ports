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
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;

import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.controller.ControllerCommandLogic;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.cosmos.CosmosCommands;
import io.github.miguelsilvaporto.sccport.diagnostics.SccReport;
import io.github.miguelsilvaporto.sccport.guide.Guide;
import io.github.miguelsilvaporto.sccport.guide.GuideNetwork;
import io.github.miguelsilvaporto.sccport.load.WorkLoad;
import io.github.miguelsilvaporto.sccport.orbit.OrbitNetwork;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipeCatalog;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipeStats;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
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
        return "/scc help [command] | guide [chapter] [heading] | network [x y z] | trust <player> [rights] | untrust <player> | rights | report | orbitvisuals [on|off|status] | list | status | power [on|off] | <setting> [value]";
    }

    @SuppressWarnings("unchecked")
    @Override
    public List<String> addTabCompletionOptions(ICommandSender sender, String[] args) {
        boolean operator = sender.canCommandSenderUseCommand(2, "scc");
        String[] words;
        if (args.length >= 2 && "guide".equalsIgnoreCase(args[0])) {
            words = guideSuggestions(args);
        } else if (args.length == 2 && "order".equalsIgnoreCase(args[0])) {
            words = io.github.miguelsilvaporto.sccport.order.OrderCommand.suggestions(args[1]);
        } else if (args.length == 2 && "orbitvisuals".equalsIgnoreCase(args[0])) {
            words = new String[] { "on", "off", "status" };
        } else if (args.length == 2 && "help".equalsIgnoreCase(args[0])) {
            words = SccHelp.suggestions(operator);
        } else if (args.length == 2 && ("trust".equalsIgnoreCase(args[0]) || "untrust".equalsIgnoreCase(args[0]))) {
            words = onlinePlayerNames();
        } else if (args.length >= 2 && CosmosCommands.owns(args[0])) {
            words = CosmosCommands.suggestions(args);
        } else {
            words = ControllerCommandLogic.suggestions(args, operator);
            if (args.length == 1) {
                String[] extras = operator
                    ? new String[] { "trust", "untrust", "rights", "report", "relatorio", "meteor", "sky",
                        "orbitvisuals" }
                    : new String[] { "trust", "untrust", "rights", "report", "relatorio" };
                String[] withExtras = new String[words.length + extras.length + 1];
                System.arraycopy(words, 0, withExtras, 0, words.length);
                int index = words.length;
                for (String extra : extras) {
                    withExtras[index++] = extra;
                }
                withExtras[index] = "guide";
                words = withExtras;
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
        if ("report".equalsIgnoreCase(args[0]) || "relatorio".equalsIgnoreCase(args[0])) {
            if (!operator) {
                sender.addChatMessage(new ChatComponentTranslation("scc.cmd.report.noperm"));
                return;
            }
            SccReport.start(sender);
            return;
        }
        if ("orbitvisuals".equalsIgnoreCase(args[0])) {
            orbitVisuals(sender, args, operator);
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
        Boolean cosmosHandled = CosmosCommands.handle(sender, args, operator);
        if (cosmosHandled != null) {
            if (cosmosHandled.booleanValue()) {
                SccPort.saveControllerConfig();
            }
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
        if (SccExtraCommands.handle(sender, args, operator)) {
            return;
        }
        if ("trust".equalsIgnoreCase(args[0]) || "untrust".equalsIgnoreCase(args[0])
            || "rights".equalsIgnoreCase(args[0])) {
            securityCommand(sender, args, operator);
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
            io.github.miguelsilvaporto.sccport.lang.ChatNumbers.number(view.nodeCount()),
            io.github.miguelsilvaporto.sccport.lang.ChatNumbers.number(
                view.storages()
                    .size()));
        if (view.truncated()) {
            message.appendSibling(
                new ChatComponentTranslation(
                    "scc.cmd.network.truncated",
                    io.github.miguelsilvaporto.sccport.lang.ChatNumbers.number(NetworkScanner.MAX_NODES)));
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
                    io.github.miguelsilvaporto.sccport.lang.ChatNumbers.number(asleep.size()),
                    spots.toString()));
        }
        sender.addChatMessage(message);
    }

    private static String[] onlinePlayerNames() {
        try {
            MinecraftServer server = MinecraftServer.getServer();
            if (server == null) {
                return new String[0];
            }
            List<EntityPlayerMP> players = server.getConfigurationManager().playerEntityList;
            String[] names = new String[players.size()];
            for (int i = 0; i < players.size(); i++) {
                names[i] = players.get(i)
                    .getCommandSenderName();
            }
            return names;
        } catch (Throwable ignored) {
            return new String[0];
        }
    }

    private static TileEntityCalculatorController controllerNear(ICommandSender sender) {
        if (!(sender instanceof EntityPlayer)) {
            return null;
        }
        EntityPlayer player = (EntityPlayer) sender;
        World world = player.worldObj;
        if (world == null) {
            return null;
        }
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
            return SccSecurity.firstController(NetworkCache.view(world, bestX, bestY, bestZ));
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean securityMayManage(ICommandSender sender, TileEntityCalculatorController controller,
        boolean operator) {
        if (operator) {
            return true;
        }
        if (sender instanceof EntityPlayer && SccSecurity.mayManage((EntityPlayer) sender, controller)) {
            return true;
        }
        sender.addChatMessage(new ChatComponentTranslation("scc.msg.security.notowner"));
        return false;
    }

    private static void securityCommand(ICommandSender sender, String[] args, boolean operator) {
        if (!"rights".equalsIgnoreCase(args[0]) && args.length < 2) {
            sender.addChatMessage(new ChatComponentTranslation("scc.cmd.security.usage"));
            return;
        }
        TileEntityCalculatorController controller = controllerNear(sender);
        if (controller == null) {
            sender.addChatMessage(new ChatComponentTranslation("scc.msg.security.nocontroller"));
            return;
        }
        if ("rights".equalsIgnoreCase(args[0])) {
            if (!securityMayManage(sender, controller, operator)) {
                return;
            }
            String owner = controller.ownerName()
                .isEmpty() ? "?" : controller.ownerName();
            sender.addChatMessage(new ChatComponentTranslation("scc.msg.security.owner", owner));
            List<String> lines = controller.trustList();
            if (lines.isEmpty()) {
                sender.addChatMessage(new ChatComponentTranslation("scc.msg.security.none"));
                return;
            }
            sender.addChatMessage(new ChatComponentTranslation("scc.msg.security.list"));
            for (String line : lines) {
                sender.addChatMessage(new ChatComponentText("  " + line));
            }
            return;
        }
        if (args.length < 2) {
            sender.addChatMessage(new ChatComponentTranslation("scc.cmd.security.usage"));
            return;
        }
        EntityPlayerMP target = null;
        try {
            MinecraftServer server = MinecraftServer.getServer();
            if (server != null) {
                target = server.getConfigurationManager()
                    .func_152612_a(args[1]);
            }
        } catch (Throwable ignored) {
            target = null;
        }
        if (target == null) {
            sender.addChatMessage(new ChatComponentTranslation("scc.msg.security.unknown", args[1]));
            return;
        }
        if (!securityMayManage(sender, controller, operator)) {
            return;
        }
        String name = target.getGameProfile() == null ? target.getCommandSenderName()
            : target.getGameProfile()
                .getName();
        if (controller.owner() != null && controller.owner()
            .equals(target.getUniqueID())) {
            sender.addChatMessage(new ChatComponentTranslation("scc.msg.security.isowner", name));
            return;
        }
        if ("trust".equalsIgnoreCase(args[0])) {
            int bits = SccSecurity.parse(args.length >= 3 ? args[2] : null);
            controller.trust(target.getUniqueID(), name, bits);
            sender
                .addChatMessage(new ChatComponentTranslation("scc.msg.security.trusted", name, SccSecurity.show(bits)));
        } else if ("untrust".equalsIgnoreCase(args[0])) {
            controller.untrust(target.getUniqueID());
            sender.addChatMessage(new ChatComponentTranslation("scc.msg.security.untrusted", name));
        }
    }

    private static void sendStatus(ICommandSender sender) {
        MachineRecipeStats.Summary summary = MachineRecipeCatalog.status();
        MachineRecipeStats.ListStats totals = summary.totals();
        sender.addChatMessage(new ChatComponentTranslation("scc.cmd.status.header"));
        sender.addChatMessage(
            new ChatComponentTranslation(
                "scc.cmd.status.lists",
                io.github.miguelsilvaporto.sccport.lang.ChatNumbers
                    .args(Long.valueOf(summary.knownLists()), Long.valueOf(summary.readLists()))));
        sender.addChatMessage(
            new ChatComponentTranslation(
                "scc.cmd.status.recipes",
                io.github.miguelsilvaporto.sccport.lang.ChatNumbers.args(
                    Long.valueOf(totals.raw()),
                    Long.valueOf(totals.itemRecipes()),
                    Long.valueOf(totals.itemTargets()))));
        sender.addChatMessage(
            new ChatComponentTranslation(
                "scc.cmd.status.included",
                io.github.miguelsilvaporto.sccport.lang.ChatNumbers.args(
                    Long.valueOf(totals.hidden()),
                    Long.valueOf(totals.fluidOnly()),
                    Long.valueOf(totals.fluidChanceOnly()),
                    Long.valueOf(totals.chanceOnly()),
                    Long.valueOf(totals.alternatives()),
                    Long.valueOf(totals.multiOutput()))));
        sender.addChatMessage(
            new ChatComponentTranslation(
                "scc.cmd.status.left",
                io.github.miguelsilvaporto.sccport.lang.ChatNumbers.args(
                    Long.valueOf(totals.refused(MachineRecipeStats.Refusal.FAKE)),
                    Long.valueOf(totals.refused(MachineRecipeStats.Refusal.DISABLED)),
                    Long.valueOf(totals.refused(MachineRecipeStats.Refusal.NO_INPUT)),
                    Long.valueOf(totals.refused(MachineRecipeStats.Refusal.NO_OUTPUT)),
                    Long.valueOf(totals.refused(MachineRecipeStats.Refusal.INPUT_CHANCE)),
                    Long.valueOf(totals.refused(MachineRecipeStats.Refusal.FLUID_AMOUNT)),
                    Long.valueOf(totals.refused(MachineRecipeStats.Refusal.ALTERNATIVE_LIMIT)),
                    Long.valueOf(totals.refused(MachineRecipeStats.Refusal.MALFORMED)))));
        sender.addChatMessage(
            new ChatComponentTranslation(
                "scc.cmd.status.assembly",
                io.github.miguelsilvaporto.sccport.lang.ChatNumbers
                    .args(Long.valueOf(totals.assemblyLineRecipes()), Long.valueOf(totals.assemblyLineSupported()))));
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
                    io.github.miguelsilvaporto.sccport.lang.ChatNumbers
                        .oneDecimal(Math.round(slowed.millisPerTick() * 10.0D)),
                    new ChatComponentTranslation(
                        "scc.cmd.status.slow." + slowed.cause()
                            .id()),
                    io.github.miguelsilvaporto.sccport.lang.ChatNumbers.number(slowed.factor())));
        }
    }

    private static void orbitVisuals(ICommandSender sender, String[] args, boolean operator) {
        if (!operator) {
            sender.addChatMessage(new ChatComponentTranslation("scc.cmd.orbitvisuals.noperm"));
            return;
        }
        if (args.length > 2) {
            sender.addChatMessage(new ChatComponentTranslation("scc.cmd.orbitvisuals.usage"));
            return;
        }
        ControllerConfig config = ControllerConfig.get();
        if (args.length == 2) {
            String mode = args[1];
            if ("on".equalsIgnoreCase(mode) || "off".equalsIgnoreCase(mode)) {
                config.setOrbitVisualsEnabled("on".equalsIgnoreCase(mode));
                SccPort.saveControllerConfig();
                OrbitNetwork.sendConfigToAll();
            } else if (!"status".equalsIgnoreCase(mode)) {
                sender.addChatMessage(new ChatComponentTranslation("scc.cmd.orbitvisuals.usage"));
                return;
            }
        }
        boolean on = config.orbitVisualsEnabled();
        IChatComponent message = new ChatComponentTranslation(
            on ? "scc.cmd.orbitvisuals.on" : "scc.cmd.orbitvisuals.off");
        message.getChatStyle()
            .setColor(on ? EnumChatFormatting.GREEN : EnumChatFormatting.YELLOW);
        sender.addChatMessage(message);
    }

}
