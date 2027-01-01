/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Own network channel of the order list and blueprint window, written for this port so the
 * message ids never collide with the other windows.
 */
package io.github.miguelsilvaporto.sccport.order;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.NetworkMessageGuard;

/** Channel of the order list and farm watch messages. */
public final class OrderBookNetwork {

    public static final String CHANNEL = "scc_orderbook";
    private static SimpleNetworkWrapper channel;

    private OrderBookNetwork() {}

    public static void init() {
        if (channel != null) {
            return;
        }
        SimpleNetworkWrapper created = NetworkRegistry.INSTANCE.newSimpleChannel(CHANNEL);
        created.registerMessage(OrderBookPayload.Handler.class, OrderBookPayload.class, 0, Side.SERVER);
        created.registerMessage(OrderBookSyncPayload.Handler.class, OrderBookSyncPayload.class, 1, Side.CLIENT);
        channel = created;
    }

    public static void sendToServer(OrderBookPayload message, EntityPlayer player) {
        if (channel == null || message == null || !message.isValid()) {
            return;
        }
        NetworkMessageGuard.sendToServer(channel, message, player);
    }

    public static void sendTo(EntityPlayerMP player, OrderBookSyncPayload message) {
        if (channel != null && player != null && message != null && message.isValid()) {
            channel.sendTo(message, player);
        }
    }
}
