package io.github.miguelsilvaporto.sccport.tag;

import net.minecraft.nbt.NBTTagCompound;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.netty.buffer.ByteBuf;

/** Server-to-client snapshot of a controller's network tags. */
public final class TagViewMessage implements IMessage {

    public static final int MAX_BYTES = 262144;

    private int x;
    private int y;
    private int z;
    private NetworkTags tags = new NetworkTags();
    private boolean valid = true;

    public TagViewMessage() {}

    public TagViewMessage(int x, int y, int z, NetworkTags tags) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.tags = tags == null ? new NetworkTags() : tags;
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

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf == null || buf.readableBytes() < 12 || buf.readableBytes() > MAX_BYTES) {
                valid = false;
                return;
            }
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            NBTTagCompound payload = ByteBufUtils.readTag(buf);
            if (buf.readableBytes() != 0) {
                valid = false;
                return;
            }
            NetworkTags read = NetworkTags.read(payload);
            sanitize(read);
            this.tags = read;
        } catch (RuntimeException e) {
            valid = false;
        }
    }

    private static void sanitize(NetworkTags tags) {
        if (tags == null) {
            return;
        }
        java.util.List<NetworkTag> src = new java.util.ArrayList<NetworkTag>(tags.getTags());
        java.util.List<NetworkTag> cleaned = new java.util.ArrayList<NetworkTag>(
            Math.min(src.size(), NetworkTags.MAX_TAGS));
        for (int i = 0; i < src.size() && cleaned.size() < NetworkTags.MAX_TAGS; i++) {
            NetworkTag t = src.get(i);
            if (t == null) continue;
            String name = t.getName() == null ? ""
                : t.getName()
                    .trim();
            if (name.length() > 64) name = name.substring(0, 64);
            NetworkTag copy = new NetworkTag(name, t.getIcon(), t.getColor(), t.getRule());
            java.util.List<TagEntry> entries = t.getEntries();
            for (int j = 0; j < entries.size() && copy.getEntries()
                .size() < NetworkTags.MAX_ENTRIES_PER_TAG; j++) {
                TagEntry e = entries.get(j);
                if (e == null) continue;
                String value = e.getValue();
                if (value != null && value.length() > 256) value = value.substring(0, 256);
                TagEntry safe = null;
                switch (e.getType()) {
                    case ITEM:
                        safe = e.getItem() == null ? null : TagEntry.item(e.isInclude(), e.getItem());
                        break;
                    case MOD:
                        safe = TagEntry.mod(e.isInclude(), value);
                        break;
                    case OREDICT:
                        safe = TagEntry.oreDict(e.isInclude(), value);
                        break;
                    case SEARCH:
                        safe = TagEntry.search(e.isInclude(), value);
                        break;
                    default:
                        break;
                }
                if (safe != null) copy.addEntry(safe);
            }
            cleaned.add(copy);
        }
        tags.setAll(cleaned);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        ByteBufUtils.writeTag(buf, tags == null ? new NetworkTags().write() : tags.write());
    }

    public static final class Handler implements IMessageHandler<TagViewMessage, IMessage> {

        @Override
        public IMessage onMessage(TagViewMessage message, MessageContext ctx) {
            if (message == null || !message.valid || ctx == null || ctx.side != Side.CLIENT) {
                return null;
            }
            SccPort.proxy.handleTagView(message);
            return null;
        }
    }
}
