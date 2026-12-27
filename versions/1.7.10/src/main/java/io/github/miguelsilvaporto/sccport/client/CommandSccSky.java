package io.github.miguelsilvaporto.sccport.client;

import java.util.Collections;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentText;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.sky.SkyDebugState;
import io.github.miguelsilvaporto.sccport.sky.SkyObject;
import io.github.miguelsilvaporto.sccport.sky.SkyRenderMath;
import io.github.miguelsilvaporto.sccport.sky.SkySettings;

/** Reviewer command: freeze animation time, print object data and look at an object. Client only. */
@SideOnly(Side.CLIENT)
public class CommandSccSky extends CommandBase {

    private static final String[] SUBCOMMANDS = { "time", "info", "look" };

    @Override
    public String getCommandName() {
        return "sccsky";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/sccsky <time <ticks>|time off|info|look <object>>";
    }

    @Override
    public List<String> getCommandAliases() {
        return Collections.emptyList();
    }

    @Override
    public boolean canCommandSenderUseCommand(ICommandSender sender) {
        return true;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (args == null || args.length == 0) {
            chat(sender, getCommandUsage(sender));
            return;
        }
        String subcommand = args[0].toLowerCase(Locale.ROOT);
        if ("time".equals(subcommand)) {
            handleTime(sender, args);
        } else if ("info".equals(subcommand)) {
            handleInfo(sender);
        } else if ("look".equals(subcommand)) {
            handleLook(sender, args);
        } else {
            chat(sender, getCommandUsage(sender));
        }
    }

    private static void handleTime(ICommandSender sender, String[] args) {
        if (args.length != 2) {
            chat(sender, "/sccsky time <ticks>  or  /sccsky time off");
            return;
        }
        if ("off".equalsIgnoreCase(args[1])) {
            SkyDebugState.clearFreeze();
            chat(sender, "Sky animation time unfrozen.");
            return;
        }
        long ticks;
        try {
            ticks = Long.parseLong(args[1]);
        } catch (NumberFormatException e) {
            chat(sender, "Invalid tick value: " + args[1]);
            return;
        }
        if (ticks < 0L) {
            chat(sender, "Animation time must be >= 0.");
            return;
        }
        SkyDebugState.freezeAnimationTime(ticks);
        chat(sender, "Sky animation time frozen at " + ticks + ".");
    }

    private static void handleInfo(ICommandSender sender) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.theWorld == null) {
            chat(sender, "No client world.");
            return;
        }
        WorldClient world = mc.theWorld;
        float partialTick = SkyManager.getPartialTicks();
        long dayTime = world.getWorldTime();
        double turn = SkyObject.turn(dayTime, partialTick);
        float visibility = SkyObject
            .visibility(world.getCelestialAngle(partialTick), world.getRainStrength(partialTick));
        SkySettings settings = SccClientConfig.get();
        if (!settings.isEnabledFor(world.provider.dimensionId)) {
            visibility = 0.0F;
        }
        visibility *= settings.brightnessFactor();
        double animationTime = SkyDebugState.animationTime(world.getTotalWorldTime(), partialTick);
        chat(
            sender,
            String.format(
                Locale.ROOT,
                "SCC sky: dayTime=%d turn=%.6f animationTime=%.2f%s visibility=%.4f",
                Long.valueOf(dayTime),
                Double.valueOf(turn),
                Double.valueOf(animationTime),
                SkyDebugState.isFrozen() ? " (frozen)" : "",
                Float.valueOf(visibility)));

        double[] direction = new double[3];
        for (SkyObject object : SkyObject.values()) {
            object.direction(turn, direction);
            double altitude = object.altitude(turn);
            float brightness = SkyRenderMath.alpha(visibility, direction[1]);
            chat(
                sender,
                String.format(
                    Locale.ROOT,
                    "%s: direction=(%.5f, %.5f, %.5f) altitude=%.2f brightness=%.4f",
                    object.id(),
                    Double.valueOf(direction[0]),
                    Double.valueOf(direction[1]),
                    Double.valueOf(direction[2]),
                    Double.valueOf(altitude),
                    Float.valueOf(brightness)));
        }
    }

    private static void handleLook(ICommandSender sender, String[] args) {
        if (args.length != 2) {
            chat(sender, "/sccsky look <red_dwarf|yellow_star|blue_giant|neutron_star|singularity>");
            return;
        }
        SkyObject object = SkyObject.byId(args[1]);
        if (object == null) {
            chat(sender, "Unknown sky object: " + args[1]);
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.theWorld == null || mc.thePlayer == null) {
            chat(sender, "No client player.");
            return;
        }
        float partialTick = SkyManager.getPartialTicks();
        double turn = SkyObject.turn(mc.theWorld.getWorldTime(), partialTick);
        double[] direction = new double[3];
        object.direction(turn, direction);
        float yaw = SkyRenderMath.yawForDirection(direction[0], direction[1], direction[2]);
        float pitch = SkyRenderMath.pitchForDirection(direction[1]);

        EntityClientPlayerMP player = mc.thePlayer;
        player.rotationYaw = yaw;
        player.rotationPitch = pitch;
        player.prevRotationYaw = yaw;
        player.prevRotationPitch = pitch;
        player.rotationYawHead = yaw;
        player.prevRotationYawHead = yaw;
        player.renderYawOffset = yaw;
        player.prevRenderYawOffset = yaw;
        chat(
            sender,
            String.format(
                Locale.ROOT,
                "Looking at %s (yaw %.2f, pitch %.2f).",
                object.id(),
                Float.valueOf(yaw),
                Float.valueOf(pitch)));
    }

    private static void chat(ICommandSender sender, String message) {
        if (sender != null) {
            sender.addChatMessage(new ChatComponentText(message));
        }
    }

    @Override
    public List<String> addTabCompletionOptions(ICommandSender sender, String[] args) {
        if (args == null) {
            return null;
        }
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, SUBCOMMANDS);
        }
        if (args.length == 2) {
            String subcommand = args[0].toLowerCase(Locale.ROOT);
            if ("time".equals(subcommand)) {
                return getListOfStringsMatchingLastWord(args, "off");
            }
            if ("look".equals(subcommand)) {
                String[] ids = new String[SkyObject.values().length];
                SkyObject[] objects = SkyObject.values();
                for (int i = 0; i < objects.length; i++) {
                    ids[i] = objects[i].id();
                }
                return getListOfStringsMatchingLastWord(args, ids);
            }
        }
        return null;
    }

    @Override
    public boolean isUsernameIndex(String[] args, int index) {
        return false;
    }
}
