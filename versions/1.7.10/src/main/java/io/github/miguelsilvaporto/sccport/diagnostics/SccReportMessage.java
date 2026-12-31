/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Tells the client that an operator asked for a report: it writes its own faults to a file
 * on the client. The message carries nothing, no address or session data is sent.
 */
package io.github.miguelsilvaporto.sccport.diagnostics;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/** Empty server to client trigger for the client's own diagnostics file. */
public final class SccReportMessage implements IMessage {

    @Override
    public void fromBytes(ByteBuf buf) {
        // no payload
    }

    @Override
    public void toBytes(ByteBuf buf) {
        // no payload
    }
}
