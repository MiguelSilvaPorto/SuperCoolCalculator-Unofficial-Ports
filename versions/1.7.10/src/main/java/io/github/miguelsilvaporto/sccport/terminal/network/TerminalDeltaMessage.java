package io.github.miguelsilvaporto.sccport.terminal.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/** Server to client delta of the terminal item list. */
public final class TerminalDeltaMessage implements IMessage {

    public static final int MAX_DATA_BYTES = 30000;

    private int x;
    private int y;
    private int z;
    private int baseVersion;
    private int version;
    private boolean hasNetwork;
    private boolean limitReached;
    private byte[] data = new byte[0];
    private boolean valid = true;

    public TerminalDeltaMessage() {}

    public TerminalDeltaMessage(int x, int y, int z, int baseVersion, int version, boolean hasNetwork,
        boolean limitReached, byte[] data) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.baseVersion = baseVersion;
        this.version = version;
        this.hasNetwork = hasNetwork;
        this.limitReached = limitReached;
        this.data = data == null ? new byte[0] : data;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            baseVersion = buf.readInt();
            version = buf.readInt();
            hasNetwork = buf.readBoolean();
            limitReached = buf.readBoolean();
            int length = buf.readInt();
            if (length < 0 || length > MAX_DATA_BYTES || buf.readableBytes() < length) {
                valid = false;
                return;
            }
            data = new byte[length];
            buf.readBytes(data);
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
        buf.writeInt(baseVersion);
        buf.writeInt(version);
        buf.writeBoolean(hasNetwork);
        buf.writeBoolean(limitReached);
        buf.writeInt(data.length);
        buf.writeBytes(data);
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

    public int getBaseVersion() {
        return baseVersion;
    }

    public int getVersion() {
        return version;
    }

    public boolean hasNetwork() {
        return hasNetwork;
    }

    public boolean isLimitReached() {
        return limitReached;
    }

    public byte[] getData() {
        return data;
    }
}
