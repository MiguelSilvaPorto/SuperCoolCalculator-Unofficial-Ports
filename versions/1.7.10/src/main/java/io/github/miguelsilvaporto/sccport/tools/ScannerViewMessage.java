/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server -> client scanner snapshot (position, title, encoded items and fluids).
 */
package io.github.miguelsilvaporto.sccport.tools;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/** One scanner snapshot; item and fluid entries use the terminal codecs. */
public final class ScannerViewMessage implements IMessage {

    public static final int MAX_PAYLOAD = ScannerServer.DATA_LIMIT;
    public static final int MAX_TITLE = 256;

    private int x;
    private int y;
    private int z;
    private int side;
    private int face;
    private boolean open;
    private String title = "";
    private byte[] items = new byte[0];
    private byte[] fluids = new byte[0];
    private boolean valid;

    public ScannerViewMessage() {}

    public ScannerViewMessage(int x, int y, int z, int side, int face, boolean open, String title, byte[] items,
        byte[] fluids) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.side = side;
        this.face = face;
        this.open = open;
        this.title = title == null ? "" : title;
        if (this.title.length() > MAX_TITLE) {
            this.title = this.title.substring(0, MAX_TITLE);
        }
        this.items = items == null ? new byte[0] : items.clone();
        this.fluids = fluids == null ? new byte[0] : fluids.clone();
        this.valid = ScannerRefreshMessage.validSide(side) && ScannerRefreshMessage.validSide(face);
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

    public int side() {
        return side;
    }

    public int face() {
        return face;
    }

    public boolean isOpen() {
        return open;
    }

    public String title() {
        return title;
    }

    public byte[] items() {
        return items.clone();
    }

    public byte[] fluids() {
        return fluids.clone();
    }

    public boolean isValid() {
        return valid && ScannerRefreshMessage.validSide(side) && ScannerRefreshMessage.validSide(face);
    }

    public int encodedSize() {
        return items.length + fluids.length;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        if (buf == null || buf.readableBytes() < 26) {
            valid = false;
            return;
        }
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
        side = buf.readInt();
        face = buf.readInt();
        open = buf.readBoolean();
        title = ByteBufUtils.readUTF8String(buf);
        if (title == null || title.length() > MAX_TITLE) {
            title = title == null ? "" : title.substring(0, MAX_TITLE);
        }
        int itemLength = buf.readInt();
        int fluidLength = buf.readInt();
        if (itemLength < 0 || fluidLength < 0
            || itemLength > MAX_PAYLOAD
            || fluidLength > MAX_PAYLOAD
            || itemLength + fluidLength > MAX_PAYLOAD
            || buf.readableBytes() < itemLength + fluidLength) {
            valid = false;
            return;
        }
        items = new byte[itemLength];
        fluids = new byte[fluidLength];
        buf.readBytes(items);
        buf.readBytes(fluids);
        valid = ScannerRefreshMessage.validSide(side) && ScannerRefreshMessage.validSide(face);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeInt(side);
        buf.writeInt(face);
        buf.writeBoolean(open);
        ByteBufUtils.writeUTF8String(buf, title == null ? "" : title);
        buf.writeInt(items.length);
        buf.writeInt(fluids.length);
        buf.writeBytes(items);
        buf.writeBytes(fluids);
    }
}
