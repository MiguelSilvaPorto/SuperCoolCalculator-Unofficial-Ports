/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Packet channel of the Stellar Cradle window.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;

/** Own channel {@code scc_cradle}; the channel name is unique and at most 20 characters. */
public final class CradleActions {

    public static final int ACTION_FEEDING = 1;
    public static final int ACTION_KEEP = 2;
    public static final int ACTION_ORDER_FOOD = 3;
    public static final int ACTION_FILTER = 4;

    private static SimpleNetworkWrapper channel;

    private CradleActions() {}

    public static synchronized void register() {
        if (channel != null) {
            return;
        }
        channel = NetworkRegistry.INSTANCE.newSimpleChannel("scc_cradle");
        channel.registerMessage(CradleActionMessage.Handler.class, CradleActionMessage.class, 0, Side.SERVER);
    }

    public static void sendAction(int x, int y, int z, int action, int arg, String text) {
        if (channel != null) {
            channel.sendToServer(new CradleActionMessage(x, y, z, action, arg, text));
        }
    }
}
