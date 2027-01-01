package io.github.miguelsilvaporto.sccport.tier;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.netty.buffer.ByteBuf;

/** The tiers that the block of the open window can reach. */
public final class MachineTierInfo implements IMessage {

    public static final class Stone {

        public final ItemStack stack;
        public final int need;
        public final long have;

        Stone(ItemStack stack, int need, long have) {
            this.stack = stack;
            this.need = need;
            this.have = have;
        }
    }

    public static final class Row {

        public final SccTier tier;
        public final MachineTiers.State state;
        public final List<Stone> stones = new ArrayList<Stone>();

        Row(SccTier tier, MachineTiers.State state, Map<ItemKey, Integer> needs, Map<ItemKey, Long> have) {
            this.tier = tier;
            this.state = state;
            for (Map.Entry<ItemKey, Integer> need : needs.entrySet()) {
                Long there = have.get(need.getKey());
                stones.add(
                    new Stone(
                        need.getKey()
                            .toStack(1),
                        need.getValue(),
                        there == null ? 0L : there));
            }
        }
    }

    public int window;
    public SccTier now = SccTier.BASIC;
    public boolean lens;
    public List<Row> rows = new ArrayList<Row>();

    public MachineTierInfo() {}

    MachineTierInfo(int window, SccTier now, boolean lens, List<Row> rows) {
        this.window = window;
        this.now = now;
        this.lens = lens;
        this.rows = rows;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        window = buf.readInt();
        now = SccTier.values()[buf.readByte()];
        lens = buf.readBoolean();
        int count = buf.readByte();
        for (int i = 0; i < count; i++) {
            Row row = new Row(
                SccTier.values()[buf.readByte()],
                MachineTiers.State.values()[buf.readByte()],
                new LinkedHashMap<ItemKey, Integer>(),
                new LinkedHashMap<ItemKey, Long>());
            int stones = buf.readByte();
            for (int k = 0; k < stones; k++) {
                row.stones.add(new Stone(ByteBufUtils.readItemStack(buf), buf.readInt(), buf.readLong()));
            }
            rows.add(row);
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(window);
        buf.writeByte(now.ordinal());
        buf.writeBoolean(lens);
        buf.writeByte(rows.size());
        for (Row row : rows) {
            buf.writeByte(row.tier.ordinal());
            buf.writeByte(row.state.ordinal());
            buf.writeByte(row.stones.size());
            for (Stone stone : row.stones) {
                ByteBufUtils.writeItemStack(buf, stone.stack);
                buf.writeInt(stone.need);
                buf.writeLong(stone.have);
            }
        }
    }

    public static final class Handler implements IMessageHandler<MachineTierInfo, IMessage> {

        @Override
        public IMessage onMessage(MachineTierInfo message, MessageContext ctx) {
            io.github.miguelsilvaporto.sccport.SccPort.proxy.handleMachineTiers(message);
            return null;
        }
    }
}
