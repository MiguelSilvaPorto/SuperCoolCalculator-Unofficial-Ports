/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server side Security Terminal actions and view building adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX), network/SecurityEditPayload.java and network/SecurityViewPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.security;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;

import com.mojang.authlib.GameProfile;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;

/** All security terminal packets and window openings are handled here on the server. */
public final class SecurityServer {

    private SecurityServer() {}

    /** Called from the GUI handler to validate opening the Security Terminal window. */
    public static ContainerSecurity openTerminal(EntityPlayer player, World world, int x, int y, int z, int side) {
        if (!(player instanceof EntityPlayerMP) || world == null || world.isRemote) {
            return null;
        }
        if (!world.blockExists(x, y, z) || !ContainerSecurity.isTerminal(world, x, y, z, side)) {
            return null;
        }
        if (!SccSecurity.inReach(player, world, x, y, z)) {
            return null;
        }
        TileEntityCalculatorController controller = SccSecurity.controllerAt(world, x, y, z);
        if (controller == null) {
            SccSecurity.warn(player, "scc.msg.security.nocontroller");
            return null;
        }
        if (!SccSecurity.mayManage(player, controller)) {
            SccSecurity.warn(player, "scc.msg.security.notowner");
            return null;
        }
        return new ContainerSecurity(player, world, x, y, z, side, true);
    }

    public static void handleAction(EntityPlayerMP player, SecurityActionMessage message) {
        if (player == null || message == null || !message.isValid()) {
            return;
        }
        World world = player.worldObj;
        if (world == null || world.isRemote) {
            return;
        }
        if (!(player.openContainer instanceof ContainerSecurity)) {
            return;
        }
        ContainerSecurity container = (ContainerSecurity) player.openContainer;
        if (!container.isServerSide() || !container.matches(message.x(), message.y(), message.z(), message.side())) {
            return;
        }
        if (!container.canInteractWith(player)) {
            return;
        }
        int x = message.x();
        int y = message.y();
        int z = message.z();
        if (!SccSecurity.inReach(player, world, x, y, z)) {
            return;
        }
        TileEntityCalculatorController controller = SccSecurity.controllerAt(world, x, y, z);
        if (controller == null) {
            SccSecurity.warn(player, "scc.msg.security.nocontroller");
            return;
        }
        if (message.action() == SecurityActionMessage.CLAIM) {
            if (controller.owner() == null) {
                controller.setOwner(player.getUniqueID(), playerName(player));
                SccSecurity.say(player, "scc.msg.security.claimed");
            }
            sendView(player, container, controller);
            return;
        }
        if (!SccSecurity.mayManage(player, controller)) {
            SccSecurity.warn(player, "scc.msg.security.notowner");
            return;
        }
        int bits = message.bits() & SccSecurity.Right.ALL;
        switch (message.action()) {
            case SecurityActionMessage.REFRESH:
                break;
            case SecurityActionMessage.ADD:
                add(player, controller, message.name(), bits);
                break;
            case SecurityActionMessage.SET:
                set(player, controller, message.target(), bits);
                break;
            case SecurityActionMessage.REMOVE:
                remove(player, controller, message.target());
                break;
            default:
                break;
        }
        sendView(player, container, controller);
    }

    private static void add(EntityPlayerMP player, TileEntityCalculatorController controller, String rawName,
        int bits) {
        String name = rawName == null ? "" : rawName.trim();
        if (name.isEmpty()) {
            return;
        }
        GameProfile profile = resolveProfile(player, name);
        if (profile == null || profile.getId() == null) {
            SccSecurity.warn(player, "scc.msg.security.unknown", name);
            return;
        }
        finishAdd(player, controller, profile.getId(), profile.getName(), bits);
    }

    private static GameProfile resolveProfile(EntityPlayerMP player, String name) {
        MinecraftServer server = serverOf(player);
        if (server == null) {
            return null;
        }
        try {
            EntityPlayerMP online = server.getConfigurationManager()
                .func_152612_a(name);
            if (online != null) {
                return online.getGameProfile();
            }
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.SECURITY,
                "Security server operation failed",
                ignored);
            // Fall through to the profile cache when the player list is not readable.
        }
        try {
            if (server.func_152358_ax() != null) {
                // Look only at profiles already in the server cache: the 1.7.10 name lookup can
                // perform a blocking HTTP request on the server thread for unknown names.
                for (String cached : server.func_152358_ax()
                    .func_152654_a()) {
                    if (cached != null && cached.equalsIgnoreCase(name)) {
                        return server.func_152358_ax()
                            .func_152655_a(cached);
                    }
                }
            }
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.SECURITY,
                "Security server operation failed",
                ignored);
            // No profile cache (or offline lookup failed): report unknown below.
        }
        return null;
    }

    private static MinecraftServer serverOf(EntityPlayerMP player) {
        try {
            return player.mcServer != null ? player.mcServer : MinecraftServer.getServer();
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.SECURITY,
                "Security server operation failed",
                ignored);
            return null;
        }
    }

    private static void finishAdd(EntityPlayerMP player, TileEntityCalculatorController controller, UUID id,
        String name, int bits) {
        String safeName = name == null ? "" : name;
        if (id.equals(controller.owner())) {
            SccSecurity.warn(player, "scc.msg.security.isowner", safeName);
            return;
        }
        if (!controller.trusts(id) && controller.trusted()
            .size() >= SecurityView.MAX_ENTRIES) {
            SccSecurity.warn(player, "scc.msg.security.full", Integer.valueOf(SecurityView.MAX_ENTRIES));
            return;
        }
        int actual = bits == 0 ? SccSecurity.Right.ALL : bits & SccSecurity.Right.ALL;
        controller.trust(id, safeName, actual);
        SccSecurity.say(player, "scc.msg.security.trusted", safeName, SccSecurity.show(actual));
    }

    private static void set(EntityPlayerMP player, TileEntityCalculatorController controller, UUID target, int bits) {
        if (target == null || !controller.trusts(target)) {
            return;
        }
        if (target.equals(controller.owner())) {
            return;
        }
        controller.trust(target, nameOf(controller, target), bits & SccSecurity.Right.ALL);
    }

    private static void remove(EntityPlayerMP player, TileEntityCalculatorController controller, UUID target) {
        if (target == null || target.equals(controller.owner()) || !controller.trusts(target)) {
            return;
        }
        String name = nameOf(controller, target);
        controller.untrust(target);
        SccSecurity.say(player, "scc.msg.security.untrusted", name.isEmpty() ? target.toString() : name);
    }

    private static String nameOf(TileEntityCalculatorController controller, UUID id) {
        for (SccSecurity.Trusted entry : controller.trusted()) {
            if (entry.id()
                .equals(id)) {
                return entry.name();
            }
        }
        return "";
    }

    public static void sendView(EntityPlayerMP player, ContainerSecurity container,
        TileEntityCalculatorController controller) {
        if (player == null || container == null || controller == null) {
            return;
        }
        String owner = resolveName(player, controller.owner(), controller.ownerName());
        List<SccSecurity.Trusted> entries = new ArrayList<SccSecurity.Trusted>();
        for (SccSecurity.Trusted entry : controller.trusted()) {
            if (entries.size() >= SecurityView.MAX_ENTRIES) {
                break;
            }
            String name = resolveName(player, entry.id(), entry.name());
            entries.add(new SccSecurity.Trusted(entry.id(), name, entry.bits()));
        }
        SecurityView view = new SecurityView(
            container.getX(),
            container.getY(),
            container.getZ(),
            container.getSide(),
            ControllerConfig.get()
                .security(),
            owner,
            entries);
        SecurityNetwork.sendView(player, view);
    }

    private static String resolveName(EntityPlayerMP viewer, UUID id, String stored) {
        if (id == null) {
            return stored == null ? "" : stored;
        }
        MinecraftServer server = serverOf(viewer);
        if (server != null) {
            try {
                for (Object each : server.getConfigurationManager().playerEntityList) {
                    if (each instanceof EntityPlayer && id.equals(((EntityPlayer) each).getUniqueID())) {
                        GameProfile profile = ((EntityPlayer) each).getGameProfile();
                        if (profile != null && profile.getName() != null
                            && !profile.getName()
                                .isEmpty()) {
                            return profile.getName();
                        }
                    }
                }
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.SECURITY,
                    "Security server operation failed",
                    ignored);
                // A broken player list must not stop the window from showing the stored name.
            }
            try {
                if (server.func_152358_ax() != null) {
                    GameProfile profile = server.func_152358_ax()
                        .func_152652_a(id);
                    if (profile != null && profile.getName() != null
                        && !profile.getName()
                            .isEmpty()) {
                        return profile.getName();
                    }
                }
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.SECURITY,
                    "Security server operation failed",
                    ignored);
                // Fall back to the stored name.
            }
        }
        return stored == null ? "" : stored;
    }

    private static String playerName(EntityPlayerMP player) {
        try {
            GameProfile profile = player.getGameProfile();
            if (profile != null && profile.getName() != null) {
                return profile.getName();
            }
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.SECURITY,
                "Security server operation failed",
                ignored);
            // Use the command sender name below.
        }
        String name = player.getCommandSenderName();
        return name == null ? "" : name;
    }
}
