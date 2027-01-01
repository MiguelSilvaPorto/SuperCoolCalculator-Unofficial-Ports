package io.github.miguelsilvaporto.sccport.sky;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;

/** Packet channel of the Sky Harvester and Star Quarry windows. */
public final class SkyNetwork {

    private static SimpleNetworkWrapper channel;

    private SkyNetwork() {}

    public static synchronized void register() {
        if (channel != null) {
            return;
        }
        channel = NetworkRegistry.INSTANCE.newSimpleChannel("scc_sky");
        channel.registerMessage(SkyActionMessage.Handler.class, SkyActionMessage.class, 0, Side.SERVER);
        channel.registerMessage(QuarrySurveyMessage.Handler.class, QuarrySurveyMessage.class, 1, Side.SERVER);
    }

    public static void sendToServer(SkyActionMessage message) {
        if (channel != null) {
            channel.sendToServer(message);
        }
    }

    public static void sendAction(int x, int y, int z, int action, int arg, String text) {
        sendToServer(new SkyActionMessage(x, y, z, action, arg, text));
    }

    public static void sendSurvey(int[] fields) {
        if (channel == null) {
            register();
        }
        if (channel != null) {
            QuarrySurveyMessage message = new QuarrySurveyMessage(fields);
            if (message.isValid()) {
                channel.sendToServer(message);
            }
        }
    }
}
