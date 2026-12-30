/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Network channel of the Logic Calculator package. Adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), network/LogicPayload.java, LogicEditPayload.java and SccPackets.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.logic;

import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;

/** Own channel scc_logic: OPEN/LIVE/SAVED/BAR to clients, SAVE/PING/CLOSE to server. */
public final class LogicNetwork {

    public static final int MESSAGE_PAYLOAD = 0;
    public static final int MESSAGE_EDIT = 1;
    private static SimpleNetworkWrapper channel;

    private LogicNetwork() {}

    /** Client side request; no-op without a channel (tests / early startup). */
    public static void sendEdit(int x, int y, int z, int mode, String text) {
        sendEditToServer(x, y, z, mode, text);
    }

    public static void init() {
        if (channel != null) {
            return;
        }
        channel = NetworkRegistry.INSTANCE.newSimpleChannel(LogicMod.MODID);
        channel.registerMessage(LogicPayloadHandler.class, LogicPayload.class, MESSAGE_PAYLOAD, Side.CLIENT);
        channel.registerMessage(LogicEditHandler.class, LogicEditPayload.class, MESSAGE_EDIT, Side.SERVER);
    }

    private static SimpleNetworkWrapper channel() {
        if (channel == null) {
            try {
                init();
            } catch (Throwable unavailable) {
                return null;
            }
        }
        return channel;
    }

    public static void sendOpen(EntityPlayerMP player, int x, int y, int z, String plan, String extra) {
        send(player, x, y, z, LogicPayload.OPEN, plan, extra);
    }

    public static void sendLive(EntityPlayerMP player, int x, int y, int z, String live) {
        send(player, x, y, z, LogicPayload.LIVE, live, "");
    }

    public static void sendSaved(EntityPlayerMP player, int x, int y, int z, String error) {
        send(player, x, y, z, LogicPayload.SAVED, error == null ? "" : error, "");
    }

    public static void sendRouteRecipes(EntityPlayerMP player, int x, int y, int z, String queryKey, String recipes) {
        send(
            player,
            x,
            y,
            z,
            LogicPayload.ROUTE_RECIPES,
            queryKey == null ? "" : queryKey,
            recipes == null ? "" : recipes);
    }

    public static void sendActionBar(EntityPlayerMP player, String text) {
        send(player, 0, 0, 0, LogicPayload.BAR, "tile.logic_calculator.name", text == null ? "" : text);
    }

    private static void send(EntityPlayerMP player, int x, int y, int z, int mode, String text, String extra) {
        if (player == null) {
            return;
        }
        try {
            SimpleNetworkWrapper wrapper = channel();
            if (wrapper == null) {
                return;
            }
            int id = LogicPayload.nextId();
            for (LogicPayload chunk : LogicPayload.createChunks(x, y, z, mode, text, extra, id)) {
                wrapper.sendTo(chunk, player);
            }
        } catch (Throwable error) {
            // A fake or disconnected player has no channel; never break the server tick.
        }
    }

    /** Client side request; no-op without a channel (tests / early startup). */
    public static void sendEditToServer(int x, int y, int z, int mode, String text) {
        SimpleNetworkWrapper wrapper = channel();
        if (wrapper == null) {
            return;
        }
        try {
            int id = LogicPayload.nextId();
            for (LogicEditPayload chunk : LogicEditPayload.createChunks(x, y, z, mode, text, id)) {
                wrapper.sendToServer(chunk);
            }
        } catch (Throwable ignored) {
            // not connected
        }
    }
}
