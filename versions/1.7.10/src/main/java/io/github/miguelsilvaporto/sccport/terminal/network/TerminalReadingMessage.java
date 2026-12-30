package io.github.miguelsilvaporto.sccport.terminal.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/** Server to client progress while the network's storages are first being read. */
public final class TerminalReadingMessage implements IMessage {

    private int x;
    private int y;
    private int z;
    private boolean reading;
    private int percent;
    private boolean valid = true;

    public TerminalReadingMessage() {}

    public TerminalReadingMessage(int x, int y, int z, boolean reading, int percent) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.reading = reading;
        this.percent = Math.max(0, Math.min(100, percent));
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            reading = buf.readBoolean();
            percent = buf.readInt();
            if (percent < 0 || percent > 100 || buf.readableBytes() != 0) {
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
        buf.writeBoolean(reading);
        buf.writeInt(percent);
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

    public boolean isReading() {
        return reading;
    }

    public int getPercent() {
        return percent;
    }
}
