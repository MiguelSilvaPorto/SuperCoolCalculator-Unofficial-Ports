/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server to client: bounded, compressed job overview and detail text.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.jobs;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/** Answer of one job detail request. Two GZIP streams, both length-checked and bounded. */
public final class JobDetailResponseMessage implements IMessage {

    public static final int MAX_OVERVIEW_COMPRESSED = 15000;
    public static final int MAX_DETAIL_COMPRESSED = 14500;

    private int x;
    private int y;
    private int z;
    private byte via;
    private long job;
    private byte source;
    private int hash;
    private byte[] overview = new byte[0];
    private byte[] detail = new byte[0];
    private boolean valid = true;

    public JobDetailResponseMessage() {}

    public JobDetailResponseMessage(int x, int y, int z, byte via, long job, JobSource source, int hash,
        String overview, String detail) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.via = via;
        this.job = job;
        this.source = source == null ? -1 : (byte) source.code();
        this.hash = hash;
        try {
            this.overview = JobTextCodec.compress(overview, JobTextCodec.MAX_OVERVIEW_BYTES);
            this.detail = JobTextCodec.compress(detail, JobTextCodec.MAX_DETAIL_BYTES);
        } catch (RuntimeException e) {
            valid = false;
            return;
        }
        if (this.overview.length > MAX_OVERVIEW_COMPRESSED || this.detail.length > MAX_DETAIL_COMPRESSED) {
            valid = false;
        }
        if (via != JobDetailRequestMessage.VIA_TERMINAL && via != JobDetailRequestMessage.VIA_TOAST) {
            valid = false;
        }
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf == null || buf.readableBytes() < 30) {
                valid = false;
                return;
            }
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            via = buf.readByte();
            if (via != JobDetailRequestMessage.VIA_TERMINAL && via != JobDetailRequestMessage.VIA_TOAST) {
                valid = false;
                return;
            }
            job = buf.readLong();
            source = buf.readByte();
            hash = buf.readInt();
            int overviewLength = buf.readInt();
            if (overviewLength < 0 || overviewLength > MAX_OVERVIEW_COMPRESSED) {
                valid = false;
                return;
            }
            if (buf.readableBytes() < overviewLength + 4) {
                valid = false;
                return;
            }
            overview = new byte[overviewLength];
            buf.readBytes(overview);
            int detailLength = buf.readInt();
            if (detailLength < 0 || detailLength > MAX_DETAIL_COMPRESSED || buf.readableBytes() != detailLength) {
                valid = false;
                return;
            }
            detail = new byte[detailLength];
            buf.readBytes(detail);
            if (buf.readableBytes() != 0) {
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
        buf.writeByte(via);
        buf.writeLong(job);
        buf.writeByte(source);
        buf.writeInt(hash);
        buf.writeInt(overview.length);
        buf.writeBytes(overview);
        buf.writeInt(detail.length);
        buf.writeBytes(detail);
    }

    public boolean isValid() {
        return valid;
    }

    public boolean fitsPacketLimit() {
        return encodedSize() <= io.github.miguelsilvaporto.sccport.NetworkMessageGuard.MAX_BYTES;
    }

    public int encodedSize() {
        return 4 * 3 + 1 + 8 + 1 + 4 + 4 + overview.length + 4 + detail.length;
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

    public int getHash() {
        return hash;
    }

    public String decodeOverview() {
        return JobTextCodec.decompress(overview, JobTextCodec.MAX_OVERVIEW_BYTES);
    }

    public String decodeDetail() {
        return JobTextCodec.decompress(detail, JobTextCodec.MAX_DETAIL_BYTES);
    }

    @Override
    public String toString() {
        return "JobDetailResponse[" + x
            + ","
            + y
            + ","
            + z
            + " via="
            + via
            + " job="
            + job
            + " bytes="
            + encodedSize()
            + "]";
    }
}
