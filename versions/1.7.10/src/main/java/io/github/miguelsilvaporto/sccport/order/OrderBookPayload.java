/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client-to-server order list message adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/OrderBookPayload.java. Every field is validated again on the server.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.List;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.NetworkMessageGuard;
import io.netty.buffer.ByteBuf;

/** One action of the order list / farm watch window on the network of the open terminal. */
public final class OrderBookPayload implements IMessage {

    public static final int OP_OPEN = 0;
    public static final int OP_SAVE = 1;
    public static final int OP_DELETE = 2;
    public static final int OP_ORDER = 3;
    public static final int OP_PREVIEW = 4;
    public static final int OP_CLIPBOARD = 5;
    public static final int OP_BLUEPRINT = 6;
    public static final int OP_WATCH = 7;
    public static final int OP_WATCHCFG = 8;
    public static final int OP_STOCK = 9;
    public static final int OP_COUNT = 10;

    public static final int MAX_KEY_CHARS = OrderBook.MAX_KEY_CHARS;
    public static final int MAX_ID_CHARS = OrderBook.MAX_ID_CHARS;
    public static final int MAX_NAME_CHARS = OrderBook.MAX_NAME;
    public static final int MAX_PREVIEW_BATCH = 8;
    public static final int MAX_CLIPBOARD_CHARS = 200000;
    public static final int MAX_STOCK_KEYS = OrderBook.MAX_LINES;

    private int x;
    private int y;
    private int z;
    private int op;
    private NBTTagCompound data = new NBTTagCompound();
    private byte[] encoded = new byte[] { 0 };
    private boolean valid = true;

    public OrderBookPayload() {}

    public OrderBookPayload(int x, int y, int z, int op, NBTTagCompound data) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.op = op;
        this.data = data == null ? new NBTTagCompound() : data;
        if (op < 0 || op >= OP_COUNT) {
            this.valid = false;
            return;
        }
        try {
            this.encoded = OrderBookCodec.encodeTag(this.data);
            if (this.encoded.length > OrderBookCodec.MAX_DATA_BYTES) {
                this.valid = false;
                this.encoded = new byte[] { 0 };
            }
        } catch (RuntimeException e) {
            this.valid = false;
            this.encoded = new byte[] { 0 };
        }
    }

    public static OrderBookPayload open(int x, int y, int z) {
        return new OrderBookPayload(x, y, z, OP_OPEN, new NBTTagCompound());
    }

    public static OrderBookPayload save(int x, int y, int z, OrderBook.OrderList list) {
        NBTTagCompound data = new NBTTagCompound();
        if (list != null) {
            data.setTag("list", list.write());
        }
        return new OrderBookPayload(x, y, z, OP_SAVE, data);
    }

    public static OrderBookPayload delete(int x, int y, int z, String id) {
        NBTTagCompound data = new NBTTagCompound();
        data.setString("id", id == null ? "" : id);
        return new OrderBookPayload(x, y, z, OP_DELETE, data);
    }

    public static OrderBookPayload order(int x, int y, int z, String id) {
        NBTTagCompound data = new NBTTagCompound();
        data.setString("id", id == null ? "" : id);
        return new OrderBookPayload(x, y, z, OP_ORDER, data);
    }

    public static OrderBookPayload preview(int x, int y, int z, String id, int from, int count, int nonce) {
        NBTTagCompound data = new NBTTagCompound();
        data.setString("id", id == null ? "" : id);
        data.setInteger("from", from);
        data.setInteger("count", count);
        data.setInteger("nonce", nonce);
        return new OrderBookPayload(x, y, z, OP_PREVIEW, data);
    }

    public static OrderBookPayload clipboard(int x, int y, int z, String name, String text) {
        NBTTagCompound data = new NBTTagCompound();
        data.setString("name", name == null ? "" : name);
        if (text != null && !text.isEmpty()) {
            data.setString("text", text.length() > MAX_CLIPBOARD_CHARS ? text.substring(0, MAX_CLIPBOARD_CHARS) : text);
        }
        return new OrderBookPayload(x, y, z, OP_CLIPBOARD, data);
    }

    public static OrderBookPayload blueprint(int x, int y, int z) {
        return new OrderBookPayload(x, y, z, OP_BLUEPRINT, new NBTTagCompound());
    }

    public static OrderBookPayload watch(int x, int y, int z, String key, boolean on) {
        NBTTagCompound data = new NBTTagCompound();
        data.setString("k", key == null ? "" : key);
        data.setBoolean("on", on);
        return new OrderBookPayload(x, y, z, OP_WATCH, data);
    }

    public static OrderBookPayload watchConfig(int x, int y, int z, String key, boolean alarm, long threshold,
        int stallMinutes) {
        NBTTagCompound data = new NBTTagCompound();
        data.setString("k", key == null ? "" : key);
        data.setBoolean("alarm", alarm);
        data.setLong("min", threshold);
        data.setInteger("stall", stallMinutes);
        return new OrderBookPayload(x, y, z, OP_WATCHCFG, data);
    }

    /** Asks for the current network stock of the encoded item keys. */
    public static OrderBookPayload stock(int x, int y, int z, int nonce, List<String> keys) {
        NBTTagCompound data = new NBTTagCompound();
        data.setInteger("nonce", nonce);
        NBTTagList list = new NBTTagList();
        if (keys != null) {
            for (String key : keys) {
                if (key == null || key.isEmpty() || key.length() > MAX_KEY_CHARS) {
                    continue;
                }
                if (list.tagCount() >= MAX_STOCK_KEYS) {
                    break;
                }
                list.appendTag(new NBTTagString(key));
            }
        }
        data.setTag("keys", list);
        return new OrderBookPayload(x, y, z, OP_STOCK, data);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf == null || buf.readableBytes() < 17 || buf.readableBytes() > NetworkMessageGuard.MAX_BYTES) {
                valid = false;
                return;
            }
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            op = buf.readUnsignedByte();
            int length = buf.readInt();
            if (op >= OP_COUNT || length < 1
                || length > OrderBookCodec.MAX_DATA_BYTES
                || buf.readableBytes() != length) {
                valid = false;
                return;
            }
            byte[] bytes = new byte[length];
            buf.readBytes(bytes);
            data = OrderBookCodec.decodeTag(bytes, OrderBookCodec.MAX_DATA_BYTES, OrderBookCodec.MAX_DATA_RAW);
            encoded = bytes;
        } catch (RuntimeException e) {
            valid = false;
            data = new NBTTagCompound();
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeByte(op);
        byte[] bytes = encoded == null || encoded.length == 0 ? new byte[] { 0 } : encoded;
        buf.writeInt(bytes.length);
        buf.writeBytes(bytes);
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

    public int getOp() {
        return op;
    }

    public NBTTagCompound getData() {
        return data == null ? new NBTTagCompound() : data;
    }

    public static final class Handler implements IMessageHandler<OrderBookPayload, IMessage> {

        @Override
        public IMessage onMessage(OrderBookPayload message, MessageContext ctx) {
            try {
                if (message == null || !message.valid
                    || ctx == null
                    || ctx.side != Side.SERVER
                    || ctx.getServerHandler() == null) {
                    return null;
                }
                EntityPlayerMP player = ctx.getServerHandler().playerEntity;
                if (player != null) {
                    OrderBookServer.enqueue(player, message);
                }
            } catch (Throwable ignored) {
                // A stale or forged action must never disconnect the player.
            }
            return null;
        }
    }
}
