/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Own SimpleNetworkWrapper channel "scc_tools" for pocket, scanner and brush messages.
 */
package io.github.miguelsilvaporto.sccport.tools;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;

/** Network channel of the scc_tools package. */
public final class ToolsNetwork {

    public static SimpleNetworkWrapper NETWORK;
    private static boolean initialized;

    private ToolsNetwork() {}

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        NETWORK = NetworkRegistry.INSTANCE.newSimpleChannel(ToolsMod.MODID);
        NETWORK.registerMessage(PocketActionHandler.class, PocketActionMessage.class, 0, Side.SERVER);
        NETWORK.registerMessage(ScannerRefreshHandler.class, ScannerRefreshMessage.class, 1, Side.SERVER);
        NETWORK.registerMessage(ScannerViewHandler.class, ScannerViewMessage.class, 2, Side.CLIENT);
        NETWORK.registerMessage(BrushDesignHandler.class, BrushDesignMessage.class, 3, Side.SERVER);
        NETWORK.registerMessage(BrushPaintHandler.class, BrushPaintMessage.class, 4, Side.SERVER);
        NETWORK.registerMessage(BlockDesignsMessage.Handler.class, BlockDesignsMessage.class, 5, Side.CLIENT);
    }

    public static void sendToServer(cpw.mods.fml.common.network.simpleimpl.IMessage message) {
        if (NETWORK != null && message != null) {
            NETWORK.sendToServer(message);
        }
    }

    public static void sendTo(cpw.mods.fml.common.network.simpleimpl.IMessage message,
        net.minecraft.entity.player.EntityPlayerMP player) {
        if (NETWORK != null && message != null && player != null) {
            NETWORK.sendTo(message, player);
        }
    }
}
