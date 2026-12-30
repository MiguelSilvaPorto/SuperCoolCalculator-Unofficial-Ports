package io.github.miguelsilvaporto.sccport.controller;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.netty.buffer.ByteBuf;

/**
 * Server to client chunk of the per-viewer controller window snapshot (rules, standing orders,
 * settings, recipe types and live map). Only players with the controller window open receive it.
 */
public final class ControllerSyncMessage implements IMessage {

    public static final int MAX_CHUNK_BYTES = 20000;
    public static final int MAX_CHUNKS = 64;

    private int x;
    private int y;
    private int z;
    private int transferId;
    private int index;
    private int total;
    private byte[] data = new byte[0];
    private boolean valid = true;

    public ControllerSyncMessage() {}

    public ControllerSyncMessage(int x, int y, int z, int transferId, int index, int total, byte[] data) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.transferId = transferId;
        this.index = index;
        this.total = total;
        if (data == null || data.length > MAX_CHUNK_BYTES
            || total < 1
            || total > MAX_CHUNKS
            || index < 0
            || index >= total) {
            valid = false;
        } else {
            this.data = data;
        }
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf.readableBytes() < 22 || buf.readableBytes() > 22 + MAX_CHUNK_BYTES) {
                valid = false;
                return;
            }
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            transferId = buf.readInt();
            index = buf.readUnsignedByte();
            total = buf.readUnsignedByte();
            int length = buf.readInt();
            if (length < 0 || length > MAX_CHUNK_BYTES
                || buf.readableBytes() != length
                || total < 1
                || total > MAX_CHUNKS
                || index >= total) {
                valid = false;
                return;
            }
            data = new byte[length];
            buf.readBytes(data);
        } catch (RuntimeException e) {
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeInt(transferId);
        buf.writeByte(index);
        buf.writeByte(total);
        buf.writeInt(data.length);
        buf.writeBytes(data);
    }

    public boolean isValid() {
        return valid;
    }

    public int getX() {
        return x;
    }

    public int getY() {
        return y;
    }

    public int getZ() {
        return z;
    }

    public int getTransferId() {
        return transferId;
    }

    public int getIndex() {
        return index;
    }

    public int getTotal() {
        return total;
    }

    public byte[] getData() {
        return data;
    }

    public static final class Handler implements IMessageHandler<ControllerSyncMessage, IMessage> {

        @Override
        public IMessage onMessage(ControllerSyncMessage message, MessageContext ctx) {
            if (message == null || !message.valid || ctx == null || ctx.side != Side.CLIENT) {
                return null;
            }
            try {
                SccPort.proxy.handleControllerSync(message);
            } catch (RuntimeException e) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                    "Ignoring controller window sync",
                    e);
            }
            return null;
        }
    }
}
