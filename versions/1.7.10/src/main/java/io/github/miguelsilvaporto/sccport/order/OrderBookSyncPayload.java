/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server-to-client order list updates adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/OrderBookSyncPayload.java. A 1.7.10 custom payload is limited to
 * 32765 bytes, so full snapshots are split into bounded chunks.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import net.minecraft.nbt.NBTTagCompound;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.NetworkMessageGuard;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.netty.buffer.ByteBuf;

/** One event or one chunk of the full order book state for one terminal position. */
public final class OrderBookSyncPayload implements IMessage {

    public static final int KIND_EVENT = 0;
    public static final int KIND_CHUNK = 1;

    public static final int MAX_EVENT_BYTES = OrderBookCodec.MAX_EVENT_BYTES;
    public static final int MAX_CHUNK_BYTES = OrderBookCodec.MAX_CHUNK_BYTES;
    public static final int MAX_CHUNKS = OrderBookCodec.MAX_STATE_CHUNKS;

    private int x;
    private int y;
    private int z;
    private int kind;
    private NBTTagCompound event = new NBTTagCompound();
    private byte[] eventBytes = new byte[0];
    private int transferId;
    private int index;
    private int total;
    private byte[] chunk = new byte[0];
    private boolean valid = true;

    public OrderBookSyncPayload() {}

    private OrderBookSyncPayload(int x, int y, int z, int kind) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.kind = kind;
    }

    public static OrderBookSyncPayload event(int x, int y, int z, NBTTagCompound event) {
        OrderBookSyncPayload message = new OrderBookSyncPayload(x, y, z, KIND_EVENT);
        try {
            NBTTagCompound value = event == null ? new NBTTagCompound() : event;
            byte[] bytes = OrderBookCodec.encodeTag(value);
            if (bytes.length > MAX_EVENT_BYTES) {
                message.valid = false;
            } else {
                message.event = value;
                message.eventBytes = bytes;
            }
        } catch (RuntimeException e) {
            message.valid = false;
        }
        return message;
    }

    public static OrderBookSyncPayload chunk(int x, int y, int z, int transferId, int index, int total, byte[] data) {
        OrderBookSyncPayload message = new OrderBookSyncPayload(x, y, z, KIND_CHUNK);
        if (data == null || data.length > MAX_CHUNK_BYTES
            || total < 1
            || total > MAX_CHUNKS
            || index < 0
            || index >= total) {
            message.valid = false;
        } else {
            message.transferId = transferId;
            message.index = index;
            message.total = total;
            message.chunk = data;
        }
        return message;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf == null || buf.readableBytes() < 13 || buf.readableBytes() > NetworkMessageGuard.MAX_BYTES) {
                valid = false;
                return;
            }
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            kind = buf.readUnsignedByte();
            if (kind == KIND_EVENT) {
                int length = buf.readInt();
                if (length < 1 || length > MAX_EVENT_BYTES || buf.readableBytes() != length) {
                    valid = false;
                    return;
                }
                eventBytes = new byte[length];
                buf.readBytes(eventBytes);
                event = OrderBookCodec.decodeTag(eventBytes, MAX_EVENT_BYTES, OrderBookCodec.MAX_EVENT_RAW);
            } else if (kind == KIND_CHUNK) {
                transferId = buf.readInt();
                index = buf.readInt();
                total = buf.readInt();
                int length = buf.readInt();
                if (total < 1 || total > MAX_CHUNKS
                    || index < 0
                    || index >= total
                    || length < 1
                    || length > MAX_CHUNK_BYTES
                    || buf.readableBytes() != length) {
                    valid = false;
                    return;
                }
                chunk = new byte[length];
                buf.readBytes(chunk);
            } else {
                valid = false;
            }
        } catch (RuntimeException e) {
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeByte(kind);
        if (kind == KIND_EVENT) {
            byte[] bytes = eventBytes.length == 0 ? new byte[] { 0 } : eventBytes;
            buf.writeInt(bytes.length);
            buf.writeBytes(bytes);
        } else {
            buf.writeInt(transferId);
            buf.writeInt(index);
            buf.writeInt(total);
            buf.writeInt(chunk.length);
            buf.writeBytes(chunk);
        }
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

    public int getKind() {
        return kind;
    }

    public NBTTagCompound getEvent() {
        return event == null ? new NBTTagCompound() : event;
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

    public byte[] getChunk() {
        return chunk == null ? new byte[0] : chunk;
    }

    public static final class Handler implements IMessageHandler<OrderBookSyncPayload, IMessage> {

        @Override
        public IMessage onMessage(OrderBookSyncPayload message, MessageContext ctx) {
            try {
                if (message == null || !message.valid || ctx == null || ctx.side != Side.CLIENT) {
                    return null;
                }
                SccPort.proxy.handleOrderBookSync(message);
            } catch (RuntimeException e) {
                SccPort.LOG.warn("Ignoring invalid order book sync", e);
            }
            return null;
        }
    }
}
