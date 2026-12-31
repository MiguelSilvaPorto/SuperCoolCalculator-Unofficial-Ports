/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server answer of the black hole dialog, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/HoleInfoPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.network;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.github.miguelsilvaporto.sccport.NetworkMessageGuard;
import io.github.miguelsilvaporto.sccport.terminal.TerminalTool;
import io.netty.buffer.ByteBuf;

/** Server to client: what the network's black hole can take of one item. */
public final class HoleInfoMessage implements IMessage {

    private static final int MAX_WHERE = 64;

    private String key = "";
    private boolean carried;
    private boolean hole;
    private boolean allowed;
    private long free;
    private long reserved;
    private int perItem;
    private long thrown;
    private long fe;
    private String where = "";
    private boolean cleared;
    private boolean valid = true;

    public HoleInfoMessage() {}

    public HoleInfoMessage(String key, boolean carried, boolean hole, boolean allowed, long free, long reserved,
        int perItem, long thrown, long fe, String where, boolean cleared) {
        this.key = key == null ? "" : key;
        this.carried = carried;
        this.hole = hole;
        this.allowed = allowed;
        this.free = free;
        this.reserved = reserved;
        this.perItem = perItem;
        this.thrown = thrown;
        this.fe = fe;
        this.where = where == null ? "" : where;
        this.cleared = cleared;
        if (this.key.length() > TerminalTool.MAX_TEXT || this.where.length() > MAX_WHERE
            || free < 0L
            || reserved < 0L
            || perItem < 0
            || thrown < 0L
            || fe < 0L) {
            this.valid = false;
        }
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf == null || buf.readableBytes() > NetworkMessageGuard.MAX_BYTES || buf.readableBytes() < 8) {
                valid = false;
                return;
            }
            key = ByteBufUtils.readUTF8String(buf);
            if (key == null) {
                key = "";
            }
            carried = buf.readBoolean();
            hole = buf.readBoolean();
            allowed = buf.readBoolean();
            free = buf.readLong();
            reserved = buf.readLong();
            perItem = buf.readInt();
            thrown = buf.readLong();
            fe = buf.readLong();
            where = ByteBufUtils.readUTF8String(buf);
            if (where == null) {
                where = "";
            }
            cleared = buf.readBoolean();
            if (key.length() > TerminalTool.MAX_TEXT || where.length() > MAX_WHERE
                || free < 0L
                || reserved < 0L
                || perItem < 0
                || thrown < 0L
                || fe < 0L
                || buf.readableBytes() != 0) {
                valid = false;
            }
        } catch (RuntimeException e) {
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        String safeKey = key == null ? "" : key.substring(0, Math.min(key.length(), TerminalTool.MAX_TEXT));
        String safeWhere = where == null ? "" : where.substring(0, Math.min(where.length(), MAX_WHERE));
        ByteBufUtils.writeUTF8String(buf, safeKey);
        buf.writeBoolean(carried);
        buf.writeBoolean(hole);
        buf.writeBoolean(allowed);
        buf.writeLong(Math.max(0L, free));
        buf.writeLong(Math.max(0L, reserved));
        buf.writeInt(Math.max(0, perItem));
        buf.writeLong(Math.max(0L, thrown));
        buf.writeLong(Math.max(0L, fe));
        ByteBufUtils.writeUTF8String(buf, safeWhere);
        buf.writeBoolean(cleared);
    }

    public boolean isValid() {
        return valid;
    }

    public String getKey() {
        return key == null ? "" : key;
    }

    public boolean isCarried() {
        return carried;
    }

    public boolean isHole() {
        return hole;
    }

    public boolean isAllowed() {
        return allowed;
    }

    public long getFree() {
        return free;
    }

    public long getReserved() {
        return reserved;
    }

    public int getPerItem() {
        return perItem;
    }

    public long getThrown() {
        return thrown;
    }

    public long getFe() {
        return fe;
    }

    public String getWhere() {
        return where == null ? "" : where;
    }

    public boolean isCleared() {
        return cleared;
    }
}
