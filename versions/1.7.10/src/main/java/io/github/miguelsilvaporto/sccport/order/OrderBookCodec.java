/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Bounded NBT wire format of the order list and farm watch windows, written for this port.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;

/** Compressed, size-bounded NBT envelopes of the order list messages. */
public final class OrderBookCodec {

    /** Largest compressed request data accepted from a client (the whole packet is below 32765 bytes). */
    public static final int MAX_DATA_BYTES = 30000;
    public static final int MAX_DATA_RAW = 512 * 1024;
    public static final int MAX_EVENT_BYTES = 16000;
    public static final int MAX_EVENT_RAW = 128 * 1024;
    public static final int MAX_STATE_BYTES = 4 * 1024 * 1024;
    public static final int MAX_STATE_RAW = 8 * 1024 * 1024;
    public static final int MAX_STATE_CHUNKS = 256;
    public static final int MAX_CHUNK_BYTES = 28000;

    private OrderBookCodec() {}

    public static byte[] encodeTag(NBTTagCompound tag) {
        if (tag == null) {
            throw new IllegalArgumentException("tag");
        }
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(128);
            DataOutputStream out = new DataOutputStream(bytes);
            CompressedStreamTools.write(tag, out);
            out.flush();
            return TerminalItemCodec.compress(bytes.toByteArray());
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not encode NBT", e);
        }
    }

    public static NBTTagCompound decodeTag(byte[] data, int maxCompressed, int maxRaw) {
        if (data == null || data.length == 0 || data.length > maxCompressed) {
            throw new IllegalArgumentException("data is missing or too large");
        }
        byte[] raw = TerminalItemCodec.decompress(data, maxRaw);
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(raw));
            NBTTagCompound tag = CompressedStreamTools.read(in);
            if (in.read() != -1) {
                throw new IOException("trailing bytes");
            }
            if (tag == null) {
                throw new IOException("empty compound");
            }
            return tag;
        } catch (IOException e) {
            throw new IllegalArgumentException("Invalid NBT", e);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Invalid NBT", e);
        }
    }

    public static byte[] encodeList(OrderBook.OrderList list) {
        return encodeTag(list == null ? new NBTTagCompound() : list.write());
    }

    public static OrderBook.OrderList decodeList(byte[] data) {
        return OrderBook.OrderList.read(decodeTag(data, MAX_DATA_BYTES, MAX_DATA_RAW));
    }

    /** Full client snapshot: lists, watched items, tick scale and the no-controller flag. */
    public static byte[] encodeState(OrderBook book, StockWatch watch, int ticksPerMinute, boolean noController,
        long gameTime) {
        NBTTagCompound root = new NBTTagCompound();
        root.setBoolean("nocontroller", noController);
        root.setBoolean("haslists", book != null);
        if (book != null) {
            root.setTag("lists", book.write());
        }
        root.setBoolean("haswatch", watch != null);
        if (watch != null) {
            root.setTag("watch", watch.writeForClient(gameTime));
        }
        root.setInteger("tpm", Math.max(1, ticksPerMinute));
        byte[] data = encodeTag(root);
        if (data.length > MAX_STATE_BYTES) {
            throw new IllegalStateException("order book state is too large: " + data.length);
        }
        return data;
    }

    public static NBTTagCompound decodeState(byte[] data) {
        NBTTagCompound root = decodeTag(data, MAX_STATE_BYTES, MAX_STATE_RAW);
        if (root.hasKey("lists", 9)) {
            NBTTagList lists = root.getTagList("lists", 10);
            if (lists.tagCount() > OrderBook.MAX_LISTS) {
                throw new IllegalArgumentException("too many lists");
            }
        }
        if (root.hasKey("watch", 9)) {
            NBTTagList watch = root.getTagList("watch", 10);
            if (watch.tagCount() > StockWatch.MAX) {
                throw new IllegalArgumentException("too many watches");
            }
        }
        return root;
    }
}
