package io.github.miguelsilvaporto.sccport.terminal.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/** Client request to resize the terminal window (columns and rows). */
public final class TerminalLayoutMessage implements IMessage {

    private int x;
    private int y;
    private int z;
    private int columns;
    private int rows;
    private boolean valid = true;

    public TerminalLayoutMessage() {}

    public TerminalLayoutMessage(int x, int y, int z, int columns, int rows) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.columns = columns;
        this.rows = rows;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            columns = buf.readInt();
            rows = buf.readInt();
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
        buf.writeInt(columns);
        buf.writeInt(rows);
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

    public int getColumns() {
        return columns;
    }

    public int getRows() {
        return rows;
    }
}
