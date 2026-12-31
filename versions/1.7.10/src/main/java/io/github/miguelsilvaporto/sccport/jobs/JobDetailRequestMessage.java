/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client to server: ask for the job overview/detail or act on one job.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.jobs;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/** One bounded request of the job list: overview, detail, cancel, pause, queue or stop all. */
public final class JobDetailRequestMessage implements IMessage {

    public static final byte VIA_TERMINAL = 0;
    public static final byte VIA_MONITOR = 1;
    public static final byte VIA_TOAST = 2;

    public static final byte OP_ASK = 0;
    public static final byte OP_CANCEL = 1;
    public static final byte OP_PAUSE = 2;
    public static final byte OP_UP = 3;
    public static final byte OP_DOWN = 4;
    public static final byte OP_EXPLAIN = 5;
    public static final byte OP_STOP_ALL = 8;

    public static final int SIZE = 4 * 3 + 1 + 8 + 1 + 1 + 4;

    private int x;
    private int y;
    private int z;
    private byte via;
    private long job;
    private byte source;
    private byte op;
    private int hash;
    private boolean valid = true;

    public JobDetailRequestMessage() {}

    public JobDetailRequestMessage(int x, int y, int z, byte via, long job, JobSource source, byte op, int hash) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.via = via;
        this.job = job;
        this.source = source == null ? -1 : (byte) source.code();
        this.op = op;
        this.hash = hash;
        validate();
    }

    private void validate() {
        if (via != VIA_TERMINAL && via != VIA_TOAST) {
            valid = false;
        }
        if (op != OP_ASK && op != OP_CANCEL
            && op != OP_PAUSE
            && op != OP_UP
            && op != OP_DOWN
            && op != OP_EXPLAIN
            && op != OP_STOP_ALL) {
            valid = false;
        }
        if (job < 0L) {
            valid = false;
        }
        if (op == OP_CANCEL || op == OP_PAUSE || op == OP_UP || op == OP_DOWN) {
            if (job <= 0L || JobSource.byCode(source) == null) {
                valid = false;
            }
        }
        if (op == OP_ASK && job > 0L && JobSource.byCode(source) == null) {
            valid = false;
        }
        if (op == OP_STOP_ALL || op == OP_EXPLAIN) {
            if (job != 0L) {
                valid = false;
            }
        }
        if (via == VIA_TOAST && op != OP_ASK) {
            valid = false;
        }
        if (via != VIA_TERMINAL && (op == OP_STOP_ALL || op == OP_EXPLAIN)) {
            valid = false;
        }
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf == null || buf.readableBytes() != SIZE) {
                valid = false;
                return;
            }
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            via = buf.readByte();
            job = buf.readLong();
            source = buf.readByte();
            op = buf.readByte();
            hash = buf.readInt();
            if (buf.readableBytes() != 0) {
                valid = false;
                return;
            }
            validate();
        } catch (RuntimeException e) {
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeByte(via);
        buf.writeLong(job);
        buf.writeByte(source);
        buf.writeByte(op);
        buf.writeInt(hash);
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

    public byte getVia() {
        return via;
    }

    public long getJob() {
        return job;
    }

    public JobSource getSource() {
        return JobSource.byCode(source);
    }

    public byte getOp() {
        return op;
    }

    public int getHash() {
        return hash;
    }
}
