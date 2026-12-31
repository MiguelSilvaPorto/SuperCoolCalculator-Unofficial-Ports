/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Packet channel of the orbit formation, satellites and pedestal.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import java.util.List;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;

public final class OrbitNetwork {

    public static final String CHANNEL = "scc_orbit";

    private static SimpleNetworkWrapper channel;
    private static boolean initialized;

    private OrbitNetwork() {}

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        channel = NetworkRegistry.INSTANCE.newSimpleChannel(CHANNEL);
        channel.registerMessage(OrbitToggleMessage.Handler.class, OrbitToggleMessage.class, 0, Side.SERVER);
        channel.registerMessage(OrbitHideMessage.Handler.class, OrbitHideMessage.class, 1, Side.SERVER);
        channel.registerMessage(OrbitSyncMessage.Handler.class, OrbitSyncMessage.class, 2, Side.CLIENT);
        channel.registerMessage(OrbitHiddenMessage.Handler.class, OrbitHiddenMessage.class, 3, Side.CLIENT);
        channel.registerMessage(OrbitNotices.Handler.class, OrbitNotices.class, 4, Side.CLIENT);
        channel.registerMessage(OrbitConfigMessage.Handler.class, OrbitConfigMessage.class, 5, Side.CLIENT);
        channel.registerMessage(OrbitWardMessage.Handler.class, OrbitWardMessage.class, 6, Side.CLIENT);
    }

    public static boolean ready() {
        return channel != null;
    }

    public static void sendToServer(IMessage message) {
        if (!initialized) {
            init();
        }
        if (channel != null && message != null) {
            channel.sendToServer(message);
        }
    }

    public static void sendToggle() {
        sendToServer(new OrbitToggleMessage());
    }

    public static void sendHide(boolean hide) {
        sendToServer(new OrbitHideMessage(hide));
    }

    public static void sendTo(EntityPlayerMP player, IMessage message) {
        if (channel == null || player == null || message == null || player.playerNetServerHandler == null) {
            return;
        }
        channel.sendTo(message, player);
    }

    public static void sendSyncTo(EntityPlayerMP player, int entityId, int packed) {
        sendTo(player, new OrbitSyncMessage(entityId, packed));
    }

    /** Every player in the same world (including the owner) sees the ring. */
    public static void sendSyncToWorld(World world, int entityId, int packed) {
        if (channel == null || world == null || world.isRemote || world.playerEntities == null) {
            return;
        }
        OrbitSyncMessage message = new OrbitSyncMessage(entityId, packed);
        for (Object each : world.playerEntities) {
            if (each instanceof EntityPlayerMP) {
                sendTo((EntityPlayerMP) each, message);
            }
        }
    }

    public static void sendHiddenToAll(boolean full, boolean hidden, List<UUID> ids) {
        MinecraftServer server = MinecraftServer.getServer();
        if (channel == null || server == null || server.worldServers == null) {
            return;
        }
        OrbitHiddenMessage message = new OrbitHiddenMessage(full, hidden, ids);
        for (World world : server.worldServers) {
            if (world == null || world.playerEntities == null) {
                continue;
            }
            for (Object each : world.playerEntities) {
                if (each instanceof EntityPlayerMP) {
                    sendTo((EntityPlayerMP) each, message);
                }
            }
        }
    }

    public static void sendConfigToAll() {
        MinecraftServer server = MinecraftServer.getServer();
        if (channel == null || server == null || server.worldServers == null) {
            return;
        }
        OrbitConfigMessage message = new OrbitConfigMessage(
            io.github.miguelsilvaporto.sccport.controller.ControllerConfig.get()
                .orbitVisualsEnabled());
        for (World world : server.worldServers) {
            if (world == null || world.playerEntities == null) {
                continue;
            }
            for (Object each : world.playerEntities) {
                if (each instanceof EntityPlayerMP) {
                    sendTo((EntityPlayerMP) each, message);
                }
            }
        }
    }

    public static void sendConfigTo(EntityPlayerMP player) {
        if (player == null) {
            return;
        }
        sendTo(
            player,
            new OrbitConfigMessage(
                io.github.miguelsilvaporto.sccport.controller.ControllerConfig.get()
                    .orbitVisualsEnabled()));
    }

    public static boolean sendNotice(EntityPlayerMP player, OrbitNotices notice) {
        if (channel == null || player == null || notice == null || player.playerNetServerHandler == null) {
            return false;
        }
        channel.sendTo(notice, player);
        return true;
    }

    public static void sendWard(EntityPlayerMP player, float amount, float cap) {
        if (player == null) {
            return;
        }
        sendTo(player, new OrbitWardMessage(player.getEntityId(), amount, cap));
    }

    public static boolean sendNotice(EntityPlayer player, EnumChatFormatting colour, String key, Object... arguments) {
        if (!(player instanceof EntityPlayerMP)) {
            return false;
        }
        return sendNotice((EntityPlayerMP) player, new OrbitNotices(colour, key, arguments));
    }
}
