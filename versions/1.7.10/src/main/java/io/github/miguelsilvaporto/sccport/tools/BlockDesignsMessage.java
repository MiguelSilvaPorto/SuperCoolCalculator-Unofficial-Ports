package io.github.miguelsilvaporto.sccport.tools;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** All painted blocks of one chunk; names are sent once and used by number. */
public final class BlockDesignsMessage implements IMessage {

    public int dimension;
    public int chunkX;
    public int chunkZ;
    public final Map<Integer, BlockDesigns.Mark> marks = new HashMap<Integer, BlockDesigns.Mark>();

    public BlockDesignsMessage() {}

    public BlockDesignsMessage(int dimension, int chunkX, int chunkZ, Map<Integer, BlockDesigns.Mark> marks) {
        this.dimension = dimension;
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.marks.putAll(marks);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(dimension);
        buf.writeInt(chunkX);
        buf.writeInt(chunkZ);
        List<String> names = new ArrayList<String>();
        for (BlockDesigns.Mark mark : marks.values()) {
            for (String name : new String[] { mark.design, mark.block }) {
                if (!names.contains(name)) {
                    names.add(name);
                }
            }
        }
        buf.writeShort(names.size());
        for (String name : names) {
            ByteBufUtils.writeUTF8String(buf, name);
        }
        buf.writeInt(marks.size());
        for (Map.Entry<Integer, BlockDesigns.Mark> mark : marks.entrySet()) {
            buf.writeInt(mark.getKey());
            buf.writeShort(names.indexOf(mark.getValue().design));
            buf.writeShort(names.indexOf(mark.getValue().block));
        }
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        dimension = buf.readInt();
        chunkX = buf.readInt();
        chunkZ = buf.readInt();
        String[] names = new String[buf.readUnsignedShort()];
        for (int i = 0; i < names.length; i++) {
            names[i] = ByteBufUtils.readUTF8String(buf);
        }
        int count = buf.readInt();
        for (int i = 0; i < count; i++) {
            marks.put(
                buf.readInt(),
                new BlockDesigns.Mark(names[buf.readUnsignedShort()], names[buf.readUnsignedShort()]));
        }
    }

    public static final class Handler implements IMessageHandler<BlockDesignsMessage, IMessage> {

        @Override
        public IMessage onMessage(BlockDesignsMessage message, MessageContext ctx) {
            if (ToolsMod.proxy != null) {
                ToolsMod.proxy.handleBlockDesigns(message);
            }
            return null;
        }
    }
}
