package io.github.miguelsilvaporto.sccport.terminal.fluid;

import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;

/**
 * Registers the terminal fluid messages without editing SccPort (reserved by another task). Called
 * from the proxies' registerRenderers hook, which SccPort calls during preInit on both sides.
 */
public final class TerminalFluidNetwork {

    private static final int CLICK_MESSAGE_ID = 6;
    private static final int LIST_MESSAGE_ID = 7;
    private static final int ORDER_MESSAGE_ID = 8;
    private static boolean registered;

    private TerminalFluidNetwork() {}

    public static synchronized void register() {
        if (registered || SccPort.network == null) {
            return;
        }
        registered = true;
        SccPort.network.registerMessage(
            TerminalFluidClickHandler.class,
            TerminalFluidClickMessage.class,
            CLICK_MESSAGE_ID,
            Side.SERVER);
        SccPort.network.registerMessage(
            TerminalFluidListHandler.class,
            TerminalFluidListMessage.class,
            LIST_MESSAGE_ID,
            Side.CLIENT);
        SccPort.network.registerMessage(
            FluidOrderRequestHandler.class,
            FluidOrderRequestMessage.class,
            ORDER_MESSAGE_ID,
            Side.SERVER);
    }
}
