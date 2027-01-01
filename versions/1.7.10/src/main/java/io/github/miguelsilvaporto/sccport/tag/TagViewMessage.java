package io.github.miguelsilvaporto.sccport.tag;

import java.io.IOException;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/** Server-to-client snapshot of a controller's network tags. Travels in {@link TagParts}. */
public final class TagViewMessage implements IMessage {

    private int x;
    private int y;
    private int z;
    private boolean refused;
    private NetworkTags tags = new NetworkTags();
    private boolean valid = true;

    public TagViewMessage() {}

    public TagViewMessage(int x, int y, int z, NetworkTags tags) {
        this(x, y, z, tags, false);
    }

    /** @param refused the change was not taken over, because somebody else was faster or may do it alone */
    public TagViewMessage(int x, int y, int z, NetworkTags tags, boolean refused) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.tags = tags == null ? new NetworkTags() : tags;
        this.refused = refused;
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

    public NetworkTags tags() {
        return tags;
    }

    public boolean refused() {
        return refused;
    }

    public boolean isValid() {
        return valid;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            refused = buf.readBoolean();
            tags = NetworkTags.readFrom(buf);
        } catch (IOException | RuntimeException e) {
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeBoolean(refused);
        tags.writeTo(buf);
    }
}
