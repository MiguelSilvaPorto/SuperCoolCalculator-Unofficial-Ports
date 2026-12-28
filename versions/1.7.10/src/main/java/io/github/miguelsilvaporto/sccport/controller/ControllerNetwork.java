package io.github.miguelsilvaporto.sccport.controller;

import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;

/** Network channel of the controller window actions and per-viewer sync; initialized in preInit. */
public final class ControllerNetwork {

    private static final AtomicInteger TRANSFERS = new AtomicInteger();
    private static SimpleNetworkWrapper channel;

    private ControllerNetwork() {}

    public static void init() {
        if (channel != null) {
            return;
        }
        channel = NetworkRegistry.INSTANCE.newSimpleChannel("scc_controller");
        channel.registerMessage(ControllerActionMessage.Handler.class, ControllerActionMessage.class, 0, Side.SERVER);
        channel.registerMessage(ControllerSyncMessage.Handler.class, ControllerSyncMessage.class, 1, Side.CLIENT);
    }

    public static void sendAction(int x, int y, int z, String action) {
        if (channel == null) {
            init();
        }
        if (channel != null) {
            channel.sendToServer(new ControllerActionMessage(x, y, z, action));
        }
    }

    /** Sends the compressed snapshot in bounded chunks only to the given player. */
    public static void sendSync(EntityPlayerMP player, int x, int y, int z, ControllerSyncData data) {
        if (player == null || data == null) {
            return;
        }
        if (channel == null) {
            init();
        }
        if (channel == null) {
            return;
        }
        try {
            byte[] compressed = TerminalItemCodec.compress(data.toBytes());
            int chunkSize = ControllerSyncMessage.MAX_CHUNK_BYTES;
            int total = (compressed.length + chunkSize - 1) / chunkSize;
            if (total < 1 || total > ControllerSyncMessage.MAX_CHUNKS) {
                return;
            }
            int transferId = TRANSFERS.incrementAndGet();
            for (int index = 0; index < total; index++) {
                int start = index * chunkSize;
                int end = Math.min(compressed.length, start + chunkSize);
                byte[] chunk = new byte[end - start];
                System.arraycopy(compressed, start, chunk, 0, chunk.length);
                ControllerSyncMessage message = new ControllerSyncMessage(x, y, z, transferId, index, total, chunk);
                if (!message.isValid()) {
                    return;
                }
                channel.sendTo(message, player);
            }
        } catch (RuntimeException ignored) {
            // A disconnected or fake player has no network channel.
        }
    }
}
