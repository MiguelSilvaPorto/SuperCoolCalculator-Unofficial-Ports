/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Network channel of the network parts windows and tools, adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX), network packet structures; see licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;

public final class PartsNetwork {

    private static SimpleNetworkWrapper channel;

    private PartsNetwork() {}

    public static void init() {
        if (channel != null) {
            return;
        }
        channel = NetworkRegistry.INSTANCE.newSimpleChannel("scc_parts");
        channel.registerMessage(PartActionMessage.Handler.class, PartActionMessage.class, 0, Side.SERVER);
        channel.registerMessage(PartReportMessage.Handler.class, PartReportMessage.class, 1, Side.CLIENT);
    }

    public static void sendReport(EntityPlayerMP player, String text) {
        if (player == null) {
            return;
        }
        if (channel == null) {
            init();
        }
        if (channel != null) {
            channel.sendTo(new PartReportMessage(text), player);
        }
    }

    public static void sendAction(int x, int y, int z, int action, int a, int b, String text) {
        if (channel == null) {
            init();
        }
        if (channel != null) {
            channel.sendToServer(new PartActionMessage(x, y, z, action, a, b, text));
        }
    }
}
