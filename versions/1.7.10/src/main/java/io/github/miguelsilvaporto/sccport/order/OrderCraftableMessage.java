package io.github.miguelsilvaporto.sccport.order;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/** Server to client: one chunk of the compressed craftable item set. */
public final class OrderCraftableMessage implements IMessage {

    public static final int MAX_CHUNK_BYTES = 8192;
    public static final int MAX_CHUNKS = 512;

    private int version;
    private int chunkIndex;
    private int chunkCount;
    private byte[] data = new byte[0];
    private boolean valid = true;

    public OrderCraftableMessage() {}

    public OrderCraftableMessage(int version, int chunkIndex, int chunkCount, byte[] data) {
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

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf.readableBytes() < 16) {
                valid = false;
                return;
            }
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
        buf.writeInt(version);
        buf.writeInt(chunkIndex);
        buf.writeInt(chunkCount);
        buf.writeInt(data.length);
        buf.writeBytes(data);
    }

    public boolean isValid() {
        return valid;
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
