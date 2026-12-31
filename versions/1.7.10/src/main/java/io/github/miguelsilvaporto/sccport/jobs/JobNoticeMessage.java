/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server to client: chat/popup job message, filtered by the player's notice setting.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.jobs;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.github.miguelsilvaporto.sccport.order.OrderWire;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.netty.buffer.ByteBuf;

/** A finished or failed order notice; the item name is translated on the client. */
public final class JobNoticeMessage implements IMessage {

    public static final byte KIND_DONE = 0;
    public static final byte KIND_FAILED = 1;
    public static final int MAX_BYTES = 8192;
    private static final int MAX_REASON = 240;

    private byte kind;
    private ItemKey item;
    private long count;
    private String reason = "";
    private int x;
    private int y;
    private int z;
    private boolean valid = true;

    public JobNoticeMessage() {}

    public JobNoticeMessage(byte kind, ItemKey item, long count, String reason, int x, int y, int z) {
        this.kind = kind;
        this.item = item;
        this.count = Math.max(0L, count);
        this.reason = clip(reason);
        this.x = x;
        this.y = y;
        this.z = z;
        if ((kind != KIND_DONE && kind != KIND_FAILED) || item == null || item.getItem() == null) {
            valid = false;
        }
    }

    private static String clip(String value) {
        if (value == null) {
            return "";
        }
        String text = value.replace('\n', ' ')
            .replace('\r', ' ');
        return text.length() > MAX_REASON ? text.substring(0, MAX_REASON) : text;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf == null || buf.readableBytes() < 1 + 8 + 1 + 12 || buf.readableBytes() > MAX_BYTES) {
                valid = false;
                return;
            }
            kind = buf.readByte();
            item = OrderWire.readKeyBuf(buf, OrderWire.REGISTRY);
            count = buf.readLong();
            reason = ByteBufUtils.readUTF8String(buf);
            if (reason == null || reason.length() > MAX_REASON) {
                valid = false;
                return;
            }
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            if (buf.readableBytes() != 0 || (kind != KIND_DONE && kind != KIND_FAILED)) {
                valid = false;
            }
        } catch (Throwable e) {
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(kind);
        try {
            OrderWire.writeKeyBuf(buf, item, OrderWire.REGISTRY);
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
        buf.writeLong(count);
        ByteBufUtils.writeUTF8String(buf, reason);
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
    }

    public boolean isValid() {
        return valid;
    }

    public byte getKind() {
        return kind;
    }

    public ItemKey getItem() {
        return item;
    }

    public long getCount() {
        return count;
    }

    public String getReason() {
        return reason == null ? "" : reason;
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
