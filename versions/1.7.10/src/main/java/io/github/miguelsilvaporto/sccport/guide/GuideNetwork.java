/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Packet channel that asks the client to open the SCC Manual, adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX), network/GuideOpenPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.guide;

import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;

/** Packet channel that asks the client to open the SCC Manual at a chapter and heading. */
public final class GuideNetwork {

    private static SimpleNetworkWrapper channel;

    private GuideNetwork() {}

    public static synchronized void init() {
        if (channel != null) {
            return;
        }
        channel = NetworkRegistry.INSTANCE.newSimpleChannel("scc_guide");
        channel.registerMessage(GuideOpenMessage.Handler.class, GuideOpenMessage.class, 0, Side.CLIENT);
    }

    public static void sendOpen(EntityPlayerMP player, String chapter, String head) {
        if (channel == null || player == null) {
            return;
        }
        channel.sendTo(new GuideOpenMessage(chapter, head), player);
    }
}
