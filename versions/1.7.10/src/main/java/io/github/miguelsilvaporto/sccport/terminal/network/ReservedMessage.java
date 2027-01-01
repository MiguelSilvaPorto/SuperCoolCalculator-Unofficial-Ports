package io.github.miguelsilvaporto.sccport.terminal.network;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/** Server to client: what running orders keep back in the network of an open terminal. */
public final class ReservedMessage implements IMessage {

    private static final int MAX_BYTES = 30000;

    private int x;
    private int y;
    private int z;
    private final Map<ItemKey, Long> amounts = new LinkedHashMap<ItemKey, Long>();

    public ReservedMessage() {}

    public ReservedMessage(int x, int y, int z, Map<ItemKey, Long> amounts) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.amounts.putAll(amounts);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        // One at a time, so that a long list ends early and never makes a packet that is too large.
        for (Map.Entry<ItemKey, Long> entry : amounts.entrySet()) {
            ByteBuf one = Unpooled.buffer();
            ByteBufUtils.writeItemStack(
                one,
                entry.getKey()
                    .toStack(1));
            one.writeLong(
                entry.getValue()
                    .longValue());
            if (buf.writerIndex() + one.readableBytes() > MAX_BYTES) {
                break;
            }
            buf.writeBytes(one);
        }
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
        while (buf.isReadable()) {
            ItemStack stack = ByteBufUtils.readItemStack(buf);
            long amount = buf.readLong();
            ItemKey key = ItemKey.of(stack);
            if (key != null && amount > 0L) {
                amounts.put(key, Long.valueOf(amount));
            }
        }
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

    public Map<ItemKey, Long> getAmounts() {
        return amounts;
    }
}
