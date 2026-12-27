/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client -> server scanner refresh request.
 */
package io.github.miguelsilvaporto.sccport.tools;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/** Scanner refresh request (block position, scanned side and clicked face). */
public final class ScannerRefreshMessage implements IMessage {

    private int x;
    private int y;
    private int z;
    private int side;
    private int face;
    private boolean valid;

    public ScannerRefreshMessage() {}

    public ScannerRefreshMessage(int x, int y, int z, int side, int face) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.side = side;
        this.face = face;
        this.valid = validSide(side) && validSide(face);
    }

    public static boolean validSide(int value) {
        return value >= -1 && value <= 5;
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

    public boolean isValid() {
        return valid && validSide(side) && validSide(face);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        if (buf == null || buf.readableBytes() < 20) {
            valid = false;
            return;
        }
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
        side = buf.readInt();
        face = buf.readInt();
        valid = validSide(side) && validSide(face);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeInt(side);
        buf.writeInt(face);
    }
}
