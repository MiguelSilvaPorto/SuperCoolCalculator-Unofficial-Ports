/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Network channel of the Security Terminal window.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.security;

import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;

/** Own channel so the message ids never collide with the other windows of the port. */
public final class SecurityNetwork {

    public static final String CHANNEL = "scc_security";

    private static SimpleNetworkWrapper channel;

    private SecurityNetwork() {}

    public static void init() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel(CHANNEL);
        channel.registerMessage(SecurityActionMessage.Handler.class, SecurityActionMessage.class, 0, Side.SERVER);
        channel.registerMessage(SecurityViewMessage.Handler.class, SecurityViewMessage.class, 1, Side.CLIENT);
    }

    public static void sendAction(SecurityActionMessage message) {
        if (channel != null && message != null) {
            channel.sendToServer(message);
        }
    }

    public static void sendView(EntityPlayerMP player, SecurityView view) {
        if (channel != null && player != null && view != null) {
            channel.sendTo(new SecurityViewMessage(view), player);
        }
    }
}
