/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server to client: one order ended, for the toast and the last-order key.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.jobs;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.github.miguelsilvaporto.sccport.order.OrderWire;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.netty.buffer.ByteBuf;

/** Small finished-job notification; the client filters it with the Sound/Toast/Notices settings. */
public final class JobToastMessage implements IMessage {

    public static final int MAX_BYTES = 8192;
    private static final int MAX_STATUS = 64;

    private long job;
    private byte source;
    private ItemKey item;
    private long count;
    private int steps;
    private long millis;
    private boolean failed;
    private String status = "";
    private int x;
    private int y;
    private int z;
    private boolean valid = true;

    public JobToastMessage() {}

    public JobToastMessage(long job, JobSource source, ItemKey item, long count, int steps, long millis, boolean failed,
        String status, int x, int y, int z) {
        this.job = job;
        this.source = source == null ? 0 : (byte) source.code();
        this.item = item;
        this.count = Math.max(0L, count);
        this.steps = Math.max(0, steps);
        this.millis = Math.max(0L, millis);
        this.failed = failed;
        this.status = clip(status);
        this.x = x;
        this.y = y;
        this.z = z;
        if (item == null || item.getItem() == null) {
            valid = false;
        }
    }

    private static String clip(String value) {
        if (value == null) {
            return "";
        }
        String text = value.replace('|', '/')
            .replace('\n', ' ')
            .replace('\r', ' ');
        return text.length() > MAX_STATUS ? text.substring(0, MAX_STATUS) : text;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf == null || buf.readableBytes() < 8 + 1 + 8 + 4 + 8 + 1 + 1 + 12
                || buf.readableBytes() > MAX_BYTES) {
                valid = false;
                return;
            }
            int start = buf.readerIndex();
            job = buf.readLong();
            source = buf.readByte();
            item = OrderWire.readKeyBuf(buf, OrderWire.REGISTRY);
            count = buf.readLong();
            steps = buf.readInt();
            millis = buf.readLong();
            failed = buf.readBoolean();
            status = ByteBufUtils.readUTF8String(buf);
            if (status == null || status.length() > MAX_STATUS) {
                valid = false;
                return;
            }
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            if (buf.readableBytes() != 0 || buf.readerIndex() - start > MAX_BYTES || JobSource.byCode(source) == null) {
                valid = false;
            }
        } catch (Throwable e) {
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeLong(job);
        buf.writeByte(source);
        try {
            OrderWire.writeKeyBuf(buf, item, OrderWire.REGISTRY);
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
        buf.writeLong(count);
        buf.writeInt(steps);
        buf.writeLong(millis);
        buf.writeBoolean(failed);
        ByteBufUtils.writeUTF8String(buf, status);
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
    }

    public boolean isValid() {
        return valid;
    }

    public long getJob() {
        return job;
    }

    public JobSource getSource() {
        return JobSource.byCode(source);
    }

    public ItemKey getItem() {
        return item;
    }

    public long getCount() {
        return count;
    }

    public int getSteps() {
        return steps;
    }

    public long getMillis() {
        return millis;
    }

    public boolean isFailed() {
        return failed;
    }

    public String getStatus() {
        return status == null ? "" : status;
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
}
