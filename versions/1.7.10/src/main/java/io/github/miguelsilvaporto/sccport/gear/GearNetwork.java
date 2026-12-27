package io.github.miguelsilvaporto.sccport.gear;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;

/** Packet channel of the Stellar Gear settings window and the plasma arc swing. */
public final class GearNetwork {

    private static SimpleNetworkWrapper channel;
    private static boolean initialized;

    private GearNetwork() {}

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        channel = NetworkRegistry.INSTANCE.newSimpleChannel("scc_unofficial_gear");
        channel.registerMessage(GearActionMessage.Handler.class, GearActionMessage.class, 0, Side.SERVER);
        channel.registerMessage(GearSwingMessage.Handler.class, GearSwingMessage.class, 1, Side.SERVER);
        channel.registerMessage(ModuleActionMessage.Handler.class, ModuleActionMessage.class, 2, Side.SERVER);
    }

    public static void sendAction(int where, int action) {
        if (!initialized) {
            init();
        }
        if (channel != null) {
            channel.sendToServer(new GearActionMessage(where, action));
        }
    }

    public static void sendSwing() {
        if (!initialized) {
            init();
        }
        if (channel != null) {
            channel.sendToServer(new GearSwingMessage());
        }
    }

    public static void sendModuleAction(int where, int action, int module, int value) {
        if (!initialized) {
            init();
        }
        if (channel != null) {
            channel.sendToServer(new ModuleActionMessage(where, action, module, value));
        }
    }
}
