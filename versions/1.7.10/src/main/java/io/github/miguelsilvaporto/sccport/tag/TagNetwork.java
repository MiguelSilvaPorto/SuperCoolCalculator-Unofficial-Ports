package io.github.miguelsilvaporto.sccport.tag;

import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;

/** Network channel for network-tag editor/view messages. */
public final class TagNetwork {

    public static final String CHANNEL = "scc_tags";

    private static SimpleNetworkWrapper channel;

    private TagNetwork() {}

    public static void init() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel(CHANNEL);
        channel.registerMessage(TagActionMessage.Handler.class, TagActionMessage.class, 0, Side.SERVER);
        channel.registerMessage(TagViewMessage.Handler.class, TagViewMessage.class, 1, Side.CLIENT);
    }

    public static void sendAction(TagActionMessage message) {
        if (channel != null && message != null) {
            channel.sendToServer(message);
        }
    }

    public static void sendView(EntityPlayerMP player, TagViewMessage message) {
        if (channel != null && player != null && message != null) {
            channel.sendTo(message, player);
        }
    }
}
