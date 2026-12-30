/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Measures a client-to-server message before it reaches the 1.7.10 custom payload limit.
 */
package io.github.miguelsilvaporto.sccport;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ChatComponentTranslation;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/**
 * A 1.7.10 C17PacketCustomPayload refuses payloads of 32767 bytes or more. FML prepends one
 * discriminator byte, so the encoded {@link IMessage} may be at most {@link #MAX_BYTES} bytes.
 */
public final class NetworkMessageGuard {

    public static final int MAX_BYTES = 32765;
    public static final String TOO_LARGE_KEY = "scc.msg.network.too_large";

    private NetworkMessageGuard() {}

    /** Number of bytes {@code message.toBytes} writes (never the 1-byte FML discriminator). */
    public static int encodedSize(IMessage message) {
        if (message == null) {
            return 0;
        }
        ByteBuf buffer = Unpooled.buffer(256);
        try {
            message.toBytes(buffer);
            return buffer.readableBytes();
        } catch (RuntimeException e) {
            return Integer.MAX_VALUE;
        } finally {
            buffer.release();
        }
    }

    public static boolean fits(IMessage message) {
        return encodedSize(message) <= MAX_BYTES;
    }

    /**
     * Sends a client message only when its encoded size fits; an oversized message is refused
     * and the player gets a chat notice instead of a closed connection.
     */
    public static boolean sendToServer(SimpleNetworkWrapper channel, IMessage message, EntityPlayer player) {
        if (message == null) {
            return false;
        }
        int size = encodedSize(message);
        if (size > MAX_BYTES) {
            if (player != null) {
                player.addChatMessage(
                    new ChatComponentTranslation(
                        TOO_LARGE_KEY,
                        io.github.miguelsilvaporto.sccport.lang.ChatNumbers.args(
                            Integer.valueOf(size),
                            Integer.valueOf(MAX_BYTES))));
            }
            return false;
        }
        if (channel == null) {
            return false;
        }
        channel.sendToServer(message);
        return true;
    }
}
