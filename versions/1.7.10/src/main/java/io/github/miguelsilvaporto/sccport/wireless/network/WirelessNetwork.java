/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Packet channel of the wireless terminal restock and the antenna/transmitter windows.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wireless.network;

import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.NetworkMessageGuard;

/** Packet channel of the wireless restock, antenna and transmitter windows. */
public final class WirelessNetwork {

    private static SimpleNetworkWrapper channel;

    private WirelessNetwork() {}

    public static synchronized void init() {
        if (channel != null) {
            return;
        }
        channel = NetworkRegistry.INSTANCE.newSimpleChannel("scc_wireless");
        channel.registerMessage(RestockMessage.Handler.class, RestockMessage.class, 0, Side.SERVER);
        channel.registerMessage(WirelessToolMessage.Handler.class, WirelessToolMessage.class, 1, Side.SERVER);
        channel.registerMessage(AntennaActionMessage.Handler.class, AntennaActionMessage.class, 2, Side.SERVER);
        channel.registerMessage(TransmitterActionMessage.Handler.class, TransmitterActionMessage.class, 3, Side.SERVER);
        channel.registerMessage(TransmitterViewMessage.Handler.class, TransmitterViewMessage.class, 4, Side.CLIENT);
        channel.registerMessage(WirelessPickMessage.Handler.class, WirelessPickMessage.class, 5, Side.SERVER);
        channel.registerMessage(OrderHintMessage.Handler.class, OrderHintMessage.class, 6, Side.CLIENT);
        channel
            .registerMessage(RemoteControllerMessage.Handler.class, RemoteControllerMessage.class, 7, Side.CLIENT);
    }

    public static SimpleNetworkWrapper channel() {
        if (channel == null) {
            init();
        }
        return channel;
    }

    public static boolean sendToServer(RestockMessage message, net.minecraft.entity.player.EntityPlayer player) {
        return NetworkMessageGuard.sendToServer(channel(), message, player);
    }

    public static boolean sendToServer(WirelessToolMessage message, net.minecraft.entity.player.EntityPlayer player) {
        return NetworkMessageGuard.sendToServer(channel(), message, player);
    }

    public static boolean sendToServer(AntennaActionMessage message, net.minecraft.entity.player.EntityPlayer player) {
        return NetworkMessageGuard.sendToServer(channel(), message, player);
    }

    public static boolean sendToServer(TransmitterActionMessage message,
        net.minecraft.entity.player.EntityPlayer player) {
        return NetworkMessageGuard.sendToServer(channel(), message, player);
    }

    public static boolean sendToServer(WirelessPickMessage message, net.minecraft.entity.player.EntityPlayer player) {
        return NetworkMessageGuard.sendToServer(channel(), message, player);
    }

    public static void sendToPlayer(EntityPlayerMP player, RemoteControllerMessage message) {
        channel().sendTo(message, player);
    }

    public static void sendToPlayer(EntityPlayerMP player, OrderHintMessage message) {
        channel().sendTo(message, player);
    }

    public static void sendToPlayer(EntityPlayerMP player, TransmitterViewMessage message) {
        if (player == null || message == null || !message.isValid() || channel == null) {
            return;
        }
        if (NetworkMessageGuard.fits(message)) {
            channel.sendTo(message, player);
        }
    }
}
