package io.github.miguelsilvaporto.sccport.order;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/** Server to client: one chunk of the available-set full/delta payload of a terminal. */
public final class OrderAvailableMessage implements IMessage {

    public static final int MAX_CHUNK_BYTES = 8192;
    public static final int MAX_CHUNKS = 512;

    private int x;
    private int y;
    private int z;
    private int version;
    private int chunkIndex;
    private int chunkCount;
    private byte[] data = new byte[0];
    private boolean machines;
    private boolean valid = true;

    public OrderAvailableMessage() {}

    public OrderAvailableMessage(int x, int y, int z, int version, int chunkIndex, int chunkCount, byte[] data) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.version = version;
        this.chunkIndex = chunkIndex;
        this.chunkCount = chunkCount;
        if (chunkCount <= 0 || chunkCount > MAX_CHUNKS
            || chunkIndex < 0
            || chunkIndex >= chunkCount
            || data == null
            || data.length > MAX_CHUNK_BYTES) {
            this.valid = false;
        } else {
            this.data = data;
        }
    }

    /** Marks the list of all that the machines of the network have a recipe for, with or without ingredients. */
    public OrderAvailableMessage ofMachines() {
        machines = true;
        return this;
    }

    public boolean isOfMachines() {
        return machines;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf.readableBytes() < 29) {
                valid = false;
                return;
            }
            machines = buf.readBoolean();
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            version = buf.readInt();
            chunkIndex = buf.readInt();
            chunkCount = buf.readInt();
            if (chunkCount <= 0 || chunkCount > MAX_CHUNKS || chunkIndex < 0 || chunkIndex >= chunkCount) {
                valid = false;
                return;
            }
            int length = buf.readInt();
            if (length < 0 || length > MAX_CHUNK_BYTES || buf.readableBytes() != length) {
                valid = false;
                return;
            }
            data = new byte[length];
            buf.readBytes(data);
        } catch (RuntimeException e) {
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeBoolean(machines);
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeInt(version);
        buf.writeInt(chunkIndex);
        buf.writeInt(chunkCount);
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

    public int getVersion() {
        return version;
    }

    public int getChunkIndex() {
        return chunkIndex;
    }

    public int getChunkCount() {
        return chunkCount;
    }

    public byte[] getData() {
        return data;
    }
}
