/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server answer of the Machine Overview window, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/MachineStatusPayload.java and network/MachineOverview.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.network;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.github.miguelsilvaporto.sccport.NetworkMessageGuard;
import io.github.miguelsilvaporto.sccport.terminal.MachineOverview;
import io.github.miguelsilvaporto.sccport.terminal.TerminalTool;
import io.netty.buffer.ByteBuf;

/** Server to client: the processing calculators of the open terminal's network. */
public final class MachineOverviewReplyMessage implements IMessage {

    private static final int MAX_NAME = 160;
    private static final int MAX_KEY = 96;

    private int x;
    private int y;
    private int z;
    private boolean online;
    private boolean truncated;
    private List<MachineOverview.Row> rows = Collections.emptyList();
    private boolean valid = true;

    public MachineOverviewReplyMessage() {}

    private MachineOverviewReplyMessage(int x, int y, int z, boolean online, boolean truncated,
        List<MachineOverview.Row> rows) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.online = online;
        this.truncated = truncated;
        this.rows = rows;
    }

    /**
     * Makes an answer that fits the 1.7.10 packet limit; rows beyond it are dropped and the list
     * is marked truncated.
     */
    public static MachineOverviewReplyMessage of(int x, int y, int z, boolean online, boolean truncated,
        List<MachineOverview.Row> all) {
        List<MachineOverview.Row> kept = new ArrayList<MachineOverview.Row>();
        if (all != null) {
            for (MachineOverview.Row row : all) {
                if (row != null && kept.size() < MachineOverview.MAX_ROWS) {
                    kept.add(row);
                }
            }
        }
        boolean cut = truncated || kept.size() < (all == null ? 0 : all.size());
        MachineOverviewReplyMessage message = new MachineOverviewReplyMessage(x, y, z, online, cut, kept);
        if (NetworkMessageGuard.fits(message)) {
            return message;
        }
        int low = 0;
        int high = kept.size();
        while (low < high) {
            int mid = (low + high + 1) / 2;
            MachineOverviewReplyMessage probe = new MachineOverviewReplyMessage(
                x,
                y,
                z,
                online,
                true,
                new ArrayList<MachineOverview.Row>(kept.subList(0, mid)));
            if (NetworkMessageGuard.fits(probe)) {
                low = mid;
            } else {
                high = mid - 1;
            }
        }
        return new MachineOverviewReplyMessage(
            x,
            y,
            z,
            online,
            true,
            new ArrayList<MachineOverview.Row>(kept.subList(0, low)));
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf == null || buf.readableBytes() > NetworkMessageGuard.MAX_BYTES || buf.readableBytes() < 16) {
                valid = false;
                return;
            }
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            online = buf.readBoolean();
            truncated = buf.readBoolean();
            int count = buf.readUnsignedShort();
            if (count > MachineOverview.MAX_ROWS) {
                valid = false;
                return;
            }
            List<MachineOverview.Row> read = new ArrayList<MachineOverview.Row>(count);
            for (int i = 0; i < count; i++) {
                int state = buf.readByte();
                String icon = text(buf, TerminalTool.MAX_ICON);
                String name = text(buf, MAX_NAME);
                int px = buf.readInt();
                int py = buf.readInt();
                int pz = buf.readInt();
                String statusKey = text(buf, MAX_KEY);
                String statusArg = text(buf, MAX_NAME);
                String orderName = text(buf, MAX_NAME);
                long done = buf.readLong();
                long planned = buf.readLong();
                if (state < 0 || state > MachineOverview.UNLOADED || done < 0L || planned < 0L) {
                    valid = false;
                    return;
                }
                read.add(
                    new MachineOverview.Row(
                        state,
                        icon,
                        name,
                        px,
                        py,
                        pz,
                        statusKey,
                        statusArg,
                        orderName,
                        done,
                        planned));
            }
            if (buf.readableBytes() != 0) {
                valid = false;
                return;
            }
            rows = read;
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
        buf.writeBoolean(online);
        buf.writeBoolean(truncated);
        buf.writeShort(rows.size());
        for (MachineOverview.Row row : rows) {
            buf.writeByte(row.state);
            writeText(buf, row.icon, TerminalTool.MAX_ICON);
            writeText(buf, row.name, MAX_NAME);
            buf.writeInt(row.x);
            buf.writeInt(row.y);
            buf.writeInt(row.z);
            writeText(buf, row.statusKey, MAX_KEY);
            writeText(buf, row.statusArg, MAX_NAME);
            writeText(buf, row.orderName, MAX_NAME);
            buf.writeLong(row.runsDone);
            buf.writeLong(row.runsPlanned);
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

    public boolean isOnline() {
        return online;
    }

    public boolean isTruncated() {
        return truncated;
    }

    public List<MachineOverview.Row> getRows() {
        return Collections.unmodifiableList(rows);
    }
}
