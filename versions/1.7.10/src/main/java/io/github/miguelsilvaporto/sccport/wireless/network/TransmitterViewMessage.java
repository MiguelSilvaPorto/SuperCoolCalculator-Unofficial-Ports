/*
 * Part of Super Cool Calculator (Unofficial Port).
 * State of a Wireless Transmitter window: range, default state, receivers and the last relink result.
 */
package io.github.miguelsilvaporto.sccport.wireless.network;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.terminal.TerminalCommonProxy;
import io.github.miguelsilvaporto.sccport.terminal.TerminalMod;
import io.netty.buffer.ByteBuf;

/** Server-to-client view of one Wireless Transmitter. */
public final class TransmitterViewMessage implements IMessage {

    public static final int MAX_ROWS = 512;
    public static final int MAX_CODES = 15;

    public static final class Row {

        private final int dim;
        private final long pos;
        private final int code;
        private final boolean mine;

        public Row(int dim, long pos, int code, boolean mine) {
            this.dim = dim;
            this.pos = pos;
            this.code = code;
            this.mine = mine;
        }

        public int dim() {
            return dim;
        }

        public long pos() {
            return pos;
        }

        public int code() {
            return code;
        }

        public boolean mine() {
            return mine;
        }
    }

    private int x;
    private int y;
    private int z;
    private int dim;
    private int range;
    private boolean infinite;
    private boolean dimensional;
    private boolean isDefault;
    private boolean mayBuild;
    private List<Row> rows = Collections.<Row>emptyList();
    private int movable;
    private int unknown;
    private List<Row> result = Collections.<Row>emptyList();
    private boolean hasResult;
    private boolean valid;

    public TransmitterViewMessage() {}

    public TransmitterViewMessage(int x, int y, int z, int dim, int range, boolean infinite, boolean dimensional,
        boolean isDefault, boolean mayBuild, List<Row> rows, int movable, int unknown, List<Row> result,
        boolean hasResult) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.dim = dim;
        this.range = range;
        this.infinite = infinite;
        this.dimensional = dimensional;
        this.isDefault = isDefault;
        this.mayBuild = mayBuild;
        this.rows = rows == null ? Collections.<Row>emptyList()
            : Collections.unmodifiableList(new ArrayList<Row>(rows));
        this.movable = movable;
        this.unknown = unknown;
        this.result = result == null ? Collections.<Row>emptyList()
            : Collections.unmodifiableList(new ArrayList<Row>(result));
        this.hasResult = hasResult;
        this.valid = check();
    }

    public int x() {
        return x;
    }

    public int y() {
        return y;
    }

    public int z() {
        return z;
    }

    public int dim() {
        return dim;
    }

    public int range() {
        return range;
    }

    public boolean infinite() {
        return infinite;
    }

    public boolean dimensional() {
        return dimensional;
    }

    public boolean isDefault() {
        return isDefault;
    }

    public boolean mayBuild() {
        return mayBuild;
    }

    public List<Row> rows() {
        return rows;
    }

    public int movable() {
        return movable;
    }

    public int unknown() {
        return unknown;
    }

    public List<Row> result() {
        return result;
    }

    public boolean hasResult() {
        return hasResult;
    }

    public boolean isValid() {
        return valid && check();
    }

    private boolean check() {
        if (Math.abs(x) > 30000000 || Math.abs(z) > 30000000 || y < 0 || y > 512) {
            return false;
        }
        if (range < 0 || range > 4096 || movable < 0 || movable > 1000000 || unknown < 0 || unknown > 1000000) {
            return false;
        }
        if (rows == null || result == null || rows.size() > MAX_ROWS || result.size() > MAX_ROWS) {
            return false;
        }
        for (Row row : rows) {
            if (!validRow(row)) {
                return false;
            }
        }
        for (Row row : result) {
            if (!validRow(row)) {
                return false;
            }
        }
        return true;
    }

    private static boolean validRow(Row row) {
        return row != null && row.code() >= 0 && row.code() <= MAX_CODES;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        valid = false;
        try {
            if (buf == null || buf.readableBytes() < 41) {
                return;
            }
            int px = buf.readInt();
            int py = buf.readInt();
            int pz = buf.readInt();
            int pdim = buf.readInt();
            int prange = buf.readInt();
            boolean pinfinite = buf.readBoolean();
            boolean pdimensional = buf.readBoolean();
            boolean pdefault = buf.readBoolean();
            boolean pbuild = buf.readBoolean();
            List<Row> prows = readRows(buf);
            if (prows == null || buf.readableBytes() < 9) {
                return;
            }
            int pmovable = buf.readInt();
            int punknown = buf.readInt();
            List<Row> presult = readRows(buf);
            if (presult == null || buf.readableBytes() != 1) {
                return;
            }
            boolean phas = buf.readBoolean();
            if (buf.readableBytes() != 0) {
                return;
            }
            this.x = px;
            this.y = py;
            this.z = pz;
            this.dim = pdim;
            this.range = prange;
            this.infinite = pinfinite;
            this.dimensional = pdimensional;
            this.isDefault = pdefault;
            this.mayBuild = pbuild;
            this.rows = Collections.unmodifiableList(prows);
            this.movable = pmovable;
            this.unknown = punknown;
            this.result = Collections.unmodifiableList(presult);
            this.hasResult = phas;
            this.valid = check();
        } catch (RuntimeException error) {
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeInt(dim);
        buf.writeInt(range);
        buf.writeBoolean(infinite);
        buf.writeBoolean(dimensional);
        buf.writeBoolean(isDefault);
        buf.writeBoolean(mayBuild);
        writeRows(buf, rows);
        buf.writeInt(movable);
        buf.writeInt(unknown);
        writeRows(buf, result);
        buf.writeBoolean(hasResult);
    }

    private static void writeRows(ByteBuf buf, List<Row> rows) {
        int count = Math.min(MAX_ROWS, rows == null ? 0 : rows.size());
        buf.writeInt(count);
        for (int i = 0; i < count; i++) {
            Row row = rows.get(i);
            buf.writeInt(row.dim());
            buf.writeLong(row.pos());
            buf.writeInt(row.code());
            buf.writeBoolean(row.mine());
        }
    }

    private static List<Row> readRows(ByteBuf buf) {
        if (buf.readableBytes() < 4) {
            return null;
        }
        int count = buf.readInt();
        if (count < 0 || count > MAX_ROWS) {
            return null;
        }
        if (buf.readableBytes() < count * 17) {
            return null;
        }
        ArrayList<Row> rows = new ArrayList<Row>(count);
        for (int i = 0; i < count; i++) {
            int dim = buf.readInt();
            long pos = buf.readLong();
            int code = buf.readInt();
            boolean mine = buf.readBoolean();
            if (code < 0 || code > MAX_CODES) {
                return null;
            }
            rows.add(new Row(dim, pos, code, mine));
        }
        return rows;
    }

    public static final class Handler implements IMessageHandler<TransmitterViewMessage, IMessage> {

        @Override
        public IMessage onMessage(TransmitterViewMessage message, MessageContext ctx) {
            if (message == null || !message.isValid() || ctx == null || ctx.side != Side.CLIENT) {
                return null;
            }
            TerminalCommonProxy proxy = TerminalMod.proxy;
            if (proxy != null) {
                proxy.handleTransmitterView(message);
            }
            return null;
        }
    }
}
