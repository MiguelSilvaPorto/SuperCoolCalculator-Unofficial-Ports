package io.github.miguelsilvaporto.sccport;

import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;

/** GUI actions of the Storage Connector screen. Cable links never use packets. */
public final class ModNetwork {

    public static final int ACTION_SET_FILTER = 1;
    public static final int ACTION_SET_BLACKLIST = 2;
    public static final int ACTION_SET_FLOW = 3;
    public static final int ACTION_ADD_PRIORITY = 4;
    public static final int ACTION_ADD_TAKE_PRIORITY = 5;
    public static final int ACTION_CLEAR_TAKE_PRIORITY = 6;
    public static final int ACTION_SET_FILTER_READS = 7;
    public static final int ACTION_DRAIN = 8;

    public static SimpleNetworkWrapper channel;

    private ModNetwork() {}

    public static void init() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel("scc_connector");
        channel.registerMessage(ConnectorActionMessage.Handler.class, ConnectorActionMessage.class, 0, Side.SERVER);
        channel.registerMessage(ConnectorInfoMessage.Handler.class, ConnectorInfoMessage.class, 1, Side.CLIENT);
        channel.registerMessage(
            io.github.miguelsilvaporto.sccport.tier.MachineTierMessage.Handler.class,
            io.github.miguelsilvaporto.sccport.tier.MachineTierMessage.class,
            4,
            Side.SERVER);
        channel.registerMessage(
            io.github.miguelsilvaporto.sccport.sky.LensUpgradeMessage.Handler.class,
            io.github.miguelsilvaporto.sccport.sky.LensUpgradeMessage.class,
            5,
            Side.SERVER);
        channel.registerMessage(
            io.github.miguelsilvaporto.sccport.parts.WrenchModeMessage.Handler.class,
            io.github.miguelsilvaporto.sccport.parts.WrenchModeMessage.class,
            2,
            Side.SERVER);
        channel.registerMessage(
            io.github.miguelsilvaporto.sccport.wireless.WirelessOpenMessage.Handler.class,
            io.github.miguelsilvaporto.sccport.wireless.WirelessOpenMessage.class,
            3,
            Side.SERVER);
    }

    public static void sendAction(int x, int y, int z, int encodedSide, int action, int value, String text) {
        if (channel != null) {
            channel.sendToServer(
                new ConnectorActionMessage(x, y, z, encodedSide, action, value, text == null ? "" : text));
        }
    }

    public static void sendInfo(EntityPlayerMP player, ConnectorInfoMessage message) {
        if (channel != null && player != null && message != null) {
            channel.sendTo(message, player);
        }
    }

    public static void sendMachineTierUpgrade(int x, int y, int z, int targetOrdinal) {
        if (channel != null) {
            channel.sendToServer(
                new io.github.miguelsilvaporto.sccport.tier.MachineTierMessage(
                    x,
                    y,
                    z,
                    io.github.miguelsilvaporto.sccport.tier.MachineTierMessage.ACTION_UPGRADE,
                    targetOrdinal));
        }
    }

    public static void sendLensUpgrade(int x, int y, int z, int targetOrdinal) {
        if (channel != null) {
            channel.sendToServer(new io.github.miguelsilvaporto.sccport.sky.LensUpgradeMessage(x, y, z, targetOrdinal));
        }
    }

    public static void sendWirelessOpen(boolean crafting) {
        if (channel != null) {
            channel.sendToServer(new io.github.miguelsilvaporto.sccport.wireless.WirelessOpenMessage(crafting));
        }
    }
}
