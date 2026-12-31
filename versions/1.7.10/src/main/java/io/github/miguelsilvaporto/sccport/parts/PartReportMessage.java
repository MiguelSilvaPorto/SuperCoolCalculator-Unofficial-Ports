/*
 * Part of Super Cool Calculator (Unofficial Port).
 * S2C network report packet, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/NetworkToolPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.nio.charset.StandardCharsets;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.NetworkMessageGuard;
import io.netty.buffer.ByteBuf;

/** Server-to-client report text of the Network Tool. */
public final class PartReportMessage implements IMessage {

    private static final int MAX_TEXT = NetworkMessageGuard.MAX_BYTES - 4;
    private String text = "";

    public PartReportMessage() {}

    public PartReportMessage(String text) {
        this.text = text == null ? "" : text;
    }

    public String text() {
        return text;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        int length = Math.max(0, Math.min(MAX_TEXT, buf.readInt()));
        byte[] bytes = new byte[length];
        buf.readBytes(bytes);
        text = new String(bytes, StandardCharsets.UTF_8);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        int length = Math.min(bytes.length, MAX_TEXT);
        buf.writeInt(length);
        buf.writeBytes(bytes, 0, length);
    }

    public static final class Handler implements IMessageHandler<PartReportMessage, IMessage> {

        @Override
        public IMessage onMessage(PartReportMessage message, MessageContext ctx) {
            if (message == null || ctx == null || ctx.side != Side.CLIENT) {
                return null;
            }
            try {
                if (PartsMod.proxy != null) {
                    PartsMod.proxy.handleNetworkReport(message.text());
                }
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                    "Part report request failed",
                    ignored);
                // A malformed report never crashes the client.
            }
            return null;
        }
    }
}
