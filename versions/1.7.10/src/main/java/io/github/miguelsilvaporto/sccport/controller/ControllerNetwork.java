package io.github.miguelsilvaporto.sccport.controller;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;

/** Network channel of the controller window actions; initialized in preInit. */
public final class ControllerNetwork {

    private static SimpleNetworkWrapper channel;

    private ControllerNetwork() {}

    public static void init() {
        if (channel != null) {
            return;
        }
        channel = NetworkRegistry.INSTANCE.newSimpleChannel("scc_unofficial_controller");
        channel.registerMessage(ControllerActionMessage.Handler.class, ControllerActionMessage.class, 0, Side.SERVER);
    }

    public static void sendAction(int x, int y, int z, String action) {
        if (channel == null) {
            init();
        }
        if (channel != null) {
            channel.sendToServer(new ControllerActionMessage(x, y, z, action));
        }
    }
}
