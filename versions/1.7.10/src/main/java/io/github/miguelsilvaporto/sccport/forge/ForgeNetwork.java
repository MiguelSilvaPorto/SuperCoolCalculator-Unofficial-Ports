package io.github.miguelsilvaporto.sccport.forge;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;

/** Packet channel of the Star Anvil and Star Forge windows. */
public final class ForgeNetwork {

    private static SimpleNetworkWrapper channel;

    private ForgeNetwork() {}

    public static synchronized void register() {
        if (channel != null) {
            return;
        }
        channel = NetworkRegistry.INSTANCE.newSimpleChannel("scc_forge");
        channel.registerMessage(ForgeActionMessage.Handler.class, ForgeActionMessage.class, 0, Side.SERVER);
    }

    public static void sendToServer(int x, int y, int z, int action, int arg) {
        if (channel != null) {
            channel.sendToServer(new ForgeActionMessage(x, y, z, action, arg));
        }
    }
}
