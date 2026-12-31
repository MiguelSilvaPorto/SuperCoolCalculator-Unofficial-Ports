/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server answer of the Network Check window, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/NetCheckPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.network;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.github.miguelsilvaporto.sccport.NetworkMessageGuard;
import io.github.miguelsilvaporto.sccport.terminal.NetCheck;
import io.github.miguelsilvaporto.sccport.terminal.TerminalTool;
import io.netty.buffer.ByteBuf;

/** Server to client: the findings of one network check request. */
public final class NetCheckReplyMessage implements IMessage {

    private static final int MAX_KEY = 128;
    private static final int MAX_ARG = 256;
    private static final int MAX_ARGS = 4;

    private int x;
    private int y;
    private int z;
    private int nodes;
    private List<NetCheck.Entry> entries = Collections.emptyList();
    private boolean valid = true;

    public NetCheckReplyMessage() {}

    public NetCheckReplyMessage(int x, int y, int z, int nodes, List<NetCheck.Entry> entries) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.nodes = nodes;
        this.entries = entries == null ? Collections.<NetCheck.Entry>emptyList()
            : new ArrayList<NetCheck.Entry>(entries);
        if (this.entries.size() > NetCheck.MAX_ENTRIES || nodes < -1 || nodes > 1000000) {
            this.valid = false;
        }
    }

    /**
     * Makes an answer that fits the 1.7.10 packet limit; findings beyond it are dropped, as the
     * server again caps the list on the next request.
     */
    public static NetCheckReplyMessage of(int x, int y, int z, int nodes, List<NetCheck.Entry> entries) {
        List<NetCheck.Entry> kept = new ArrayList<NetCheck.Entry>();
        if (entries != null) {
            for (NetCheck.Entry entry : entries) {
                if (entry != null && kept.size() < NetCheck.MAX_ENTRIES) {
                    kept.add(entry);
                }
            }
        }
        NetCheckReplyMessage message = new NetCheckReplyMessage(x, y, z, nodes, kept);
        if (NetworkMessageGuard.fits(message)) {
            return message;
        }
        int low = 0;
        int high = kept.size();
        while (low < high) {
            int mid = (low + high + 1) / 2;
            NetCheckReplyMessage probe = new NetCheckReplyMessage(
                x,
                y,
                z,
                nodes,
                new ArrayList<NetCheck.Entry>(kept.subList(0, mid)));
            if (NetworkMessageGuard.fits(probe)) {
                low = mid;
            } else {
                high = mid - 1;
            }
        }
        return new NetCheckReplyMessage(x, y, z, nodes, new ArrayList<NetCheck.Entry>(kept.subList(0, low)));
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf == null || buf.readableBytes() > NetworkMessageGuard.MAX_BYTES || buf.readableBytes() < 18) {
                valid = false;
                return;
            }
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            nodes = buf.readInt();
            int count = buf.readUnsignedShort();
            if (nodes < -1 || nodes > 1000000 || count > NetCheck.MAX_ENTRIES) {
                valid = false;
                return;
            }
            List<NetCheck.Entry> read = new ArrayList<NetCheck.Entry>(count);
            for (int i = 0; i < count; i++) {
                int severity = buf.readByte();
                String icon = text(buf, TerminalTool.MAX_ICON);
                String headKey = text(buf, MAX_KEY);
                String headArg = text(buf, MAX_ARG);
                String detailKey = text(buf, MAX_KEY);
                int argCount = buf.readUnsignedByte();
                if (argCount > MAX_ARGS) {
                    valid = false;
                    return;
                }
                String[] args = new String[argCount];
                for (int a = 0; a < argCount; a++) {
                    args[a] = text(buf, MAX_ARG);
                }
                String fixKey = text(buf, MAX_KEY);
                boolean hasPos = buf.readBoolean();
                int px = 0;
                int py = 0;
                int pz = 0;
                if (hasPos) {
                    px = buf.readInt();
                    py = buf.readInt();
                    pz = buf.readInt();
                }
                int mark = buf.readByte();
                if (severity < 0 || severity > NetCheck.ERROR || mark < 0 || mark > 2) {
                    valid = false;
                    return;
                }
                read.add(
                    new NetCheck.Entry(
                        severity,
                        icon,
                        headKey,
                        headArg,
                        detailKey,
                        args,
                        fixKey,
                        hasPos,
                        px,
                        py,
                        pz,
                        mark));
            }
            if (buf.readableBytes() != 0) {
                valid = false;
                return;
            }
            entries = read;
        } catch (RuntimeException e) {
            valid = false;
        }
    }

    private static String text(ByteBuf buf, int max) {
        String value = ByteBufUtils.readUTF8String(buf);
        if (value == null || value.length() > max) {
            throw new IllegalArgumentException("text");
        }
        return value;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeInt(nodes);
        buf.writeShort(entries.size());
        for (NetCheck.Entry entry : entries) {
            buf.writeByte(entry.severity);
            writeText(buf, entry.icon, TerminalTool.MAX_ICON);
            writeText(buf, entry.headKey, MAX_KEY);
            writeText(buf, entry.headArg, MAX_ARG);
            writeText(buf, entry.detailKey, MAX_KEY);
            String[] args = entry.detailArgs == null ? new String[0] : entry.detailArgs;
            int count = Math.min(MAX_ARGS, args.length);
            buf.writeByte(count);
            for (int i = 0; i < count; i++) {
                writeText(buf, args[i], MAX_ARG);
            }
            writeText(buf, entry.fixKey, MAX_KEY);
            buf.writeBoolean(entry.hasPos);
            if (entry.hasPos) {
                buf.writeInt(entry.x);
                buf.writeInt(entry.y);
                buf.writeInt(entry.z);
            }
            buf.writeByte(entry.mark);
        }
    }

    private static void writeText(ByteBuf buf, String value, int max) {
        String safe = value == null ? "" : value;
        if (safe.length() > max) {
            safe = safe.substring(0, max);
        }
        ByteBufUtils.writeUTF8String(buf, safe);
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

    /** Number of network blocks scanned, or -1 when no network was found here. */
    public int getNodes() {
        return nodes;
    }

    public List<NetCheck.Entry> getEntries() {
        return Collections.unmodifiableList(entries);
    }
}
