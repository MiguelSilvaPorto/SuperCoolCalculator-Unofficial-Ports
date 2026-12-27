package io.github.miguelsilvaporto.sccport.distributor;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;

/** Own packet channel of the distributor package (id 0: window and tool actions). */
public final class DistributorNetwork {

    public static final int MESSAGE_ACTION = 0;

    private static SimpleNetworkWrapper channel;

    private DistributorNetwork() {}

    public static void init() {
        if (channel != null) {
            return;
        }
        channel = NetworkRegistry.INSTANCE.newSimpleChannel(DistributorMod.MODID);
        channel.registerMessage(
            DistributorActionMessage.Handler.class,
            DistributorActionMessage.class,
            MESSAGE_ACTION,
            Side.SERVER);
    }

    public static void sendAction(int x, int y, int z, int action, int a, int b) {
        if (channel == null) {
            return;
        }
        try {
            channel.sendToServer(new DistributorActionMessage(x, y, z, action, a, b));
        } catch (Throwable ignored) {
            // Missing channel in a test or early client: nothing to send.
        }
    }
}
