/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Packet registration adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/WormholeOpenPayload.java, WormholeRenamePayload.java and WormholeColorPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole;

import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;

/** Packet channel of the Wormhole Gate and Remote. */
public final class WormholeNetwork {

    public static final String CHANNEL = "scc_wormhole";
    private static SimpleNetworkWrapper channel;

    private WormholeNetwork() {}

    public static void init() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel(CHANNEL);
        channel.registerMessage(WormholeOpenMessage.Handler.class, WormholeOpenMessage.class, 0, Side.SERVER);
        channel.registerMessage(WormholeActionMessage.Handler.class, WormholeActionMessage.class, 1, Side.SERVER);
        channel.registerMessage(WormholeWindowMessage.Handler.class, WormholeWindowMessage.class, 2, Side.CLIENT);
    }

    public static void sendOpen(int x, int y, int z) {
        if (channel != null) {
            channel.sendToServer(new WormholeOpenMessage(x, y, z));
        }
    }

    public static void sendRename(int x, int y, int z, String name) {
        if (channel != null) {
            channel.sendToServer(WormholeActionMessage.rename(x, y, z, name));
        }
    }

    public static void sendColor(int x, int y, int z, int color) {
        if (channel != null) {
            channel.sendToServer(WormholeActionMessage.color(x, y, z, color));
        }
    }

    public static void sendWindow(EntityPlayerMP player, WormholeWindowMessage message) {
        if (channel != null && player != null && message != null) {
            channel.sendTo(message, player);
        }
    }
}
